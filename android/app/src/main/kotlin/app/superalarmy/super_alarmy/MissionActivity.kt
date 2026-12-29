package app.superalarmy.super_alarmy

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.superalarmy.super_alarmy.bridge.NativeMissionMode
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder.ImageEmbedderOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Écran de réveil.
 *
 * La caméra est l'écran d'alarme lui-même : aucune navigation, aucun bouton à chercher. Elle
 * démarre dès le déclenchement et l'utilisateur n'a qu'à montrer son repère.
 */
class MissionActivity : ComponentActivity(), SensorEventListener {
    private lateinit var previewView: PreviewView
    private lateinit var timeText: TextView
    private lateinit var reasonText: TextView
    private lateinit var statusText: TextView
    private lateinit var dotsRow: LinearLayout
    private lateinit var skyButton: Button
    private lateinit var captureButton: Button
    private var referencePreviewCard: View? = null
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var sensorManager: SensorManager
    private val handler = Handler(Looper.getMainLooper())
    private var imageEmbedder: ImageEmbedder? = null
    private var imageLabeler: ImageLabeler? = null
    private var objectDetector: ObjectDetector? = null
    private val referenceStore by lazy { MissionReferenceStore.get(this) }

    private lateinit var alarmId: String
    private val isDraft get() = alarmId == MissionReferenceStore.DRAFT_ID
    private val isPreview get() = isDraft && mode == NativeMissionMode.PRECISE_PLACE
    @Volatile private var mode: NativeMissionMode = NativeMissionMode.PRECISE_PLACE
    private var referenceLabel: String = ""
    private var alarmReason: String = ""
    private var alarmHour: Int = 0
    private var alarmMinute: Int = 0
    private var cameraProvider: ProcessCameraProvider? = null
    private var hasReference = false
    private var reference = MissionReferenceStore.Reference()
    private var latestEmbedding: FloatArray? = null
    private var latestBitmap: Bitmap? = null

    /**
     * Meilleure similarité de la dernière frame analysée en mission repère.
     *
     * Alimente seul la consigne du matin : sans défi gyroscopique, c'est ce score qui dit à
     * l'écran si l'objet est aperçu ou encore cherché.
     */
    private var lastScoreTraceAt = 0L
    private var lastVerifyScore = -1.0
    private var challenge: MotionChallenge = MOTION_CHALLENGES.random()
    private var lastMotionAtMs = 0L
    private var upwardOrientation = false
    private var consecutiveMatches = 0
    private var enrollmentCount = 0
    private val skyFrames = ArrayDeque<Boolean>()
    private var lastAnalysisAt = 0L
    @Volatile private var processing = false
    @Volatile private var finished = false

    /**
     * Rotation cumulée depuis la dernière capture d'enrôlement, en radians.
     *
     * Cinq empreintes prises sans bouger ne décrivent qu'une seule vue : imposer un changement
     * d'angle entre deux captures rend la référence réellement plurielle.
     */
    private var rotationAccumulatorRad = 0f
    private var lastGyroTimestampNs = 0L
    @Volatile private var capturingEnrollment = false

    private val ticker = object : Runnable {
        override fun run() {
            if (finished) return
            // La sonnerie peut être arrêtée ailleurs (dérogation) : l'écran doit se retirer seul.
            val sessionChanged = if (isDraft) AlarmSession.isActive else AlarmSession.alarmId != alarmId
            if (sessionChanged) {
                finish()
                return
            }
            if (!isDraft && mode == NativeMissionMode.PRECISE_PLACE && !hasReference &&
                AlarmSession.isSkyFallbackAvailable()
            ) {
                switchToSky()
            }
            refreshChrome()
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: run { finish(); return }
        mode = NativeMissionMode.ofRaw(intent.getIntExtra(EXTRA_MODE, 0)) ?: NativeMissionMode.PRECISE_PLACE

        if (!isDraft) {
            AlarmSession.restore(this)
            if (AlarmSession.alarmId != alarmId) {
                finish()
                return
            }
            showAlarmWhenLocked()
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        blockBackWhileRinging()

        val record = AlarmStore(this).get(alarmId)
        referenceLabel = record?.referenceLabel?.takeIf { it.isNotBlank() } ?: "votre repère"
        alarmReason = record?.reason.orEmpty()
        alarmHour = (record?.hour ?: 0L).toInt()
        alarmMinute = (record?.minute ?: 0L).toInt()
        if (mode == NativeMissionMode.ENROLLMENT) {
            enrollmentCount = referenceStore.count(MissionReferenceStore.DRAFT_ID)
        } else if (mode == NativeMissionMode.PRECISE_PLACE) {
            reference = referenceStore.read(alarmId)
            hasReference = reference.embeddings.isNotEmpty()
        }

        if (!isDraft && mode != NativeMissionMode.ENROLLMENT) {
            if (AlarmSession.isActive) AlarmSession.registerMissionAttempt()
            // Sans repère enregistré, seule la preuve du ciel reste possible.
            if (!hasReference && AlarmSession.isSkyFallbackAvailable()) {
                mode = NativeMissionMode.SKY_FALLBACK
            }
        }

        buildUi(record?.hour, record?.minute, record?.reason)
        setupSensors()
        if (mode != NativeMissionMode.SKY_FALLBACK && !setupEmbedder()) return
        if (mode == NativeMissionMode.SKY_FALLBACK) createLabeler() else createObjectDetector()
        cameraExecutor = Executors.newSingleThreadExecutor()
        startCamera()
        handler.post(ticker)
    }

    // onStart/onStop plutôt que onResume/onPause : pendant une transition d'activité, le compteur
    // ne doit jamais retomber à zéro, sinon le chien de garde du service relance l'écran de
    // sonnerie et détruit la caméra qui vient de s'ouvrir.
    override fun onStart() {
        super.onStart()
        if (::alarmId.isInitialized && !isDraft) AlarmSession.uiVisible()
    }

    override fun onStop() {
        if (::alarmId.isInitialized && !isDraft) AlarmSession.uiHidden()
        super.onStop()
    }

    /**
     * Ramène l'écran de réveil quand l'utilisateur tente de sortir par l'accueil ou les
     * applications récentes.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (finished || isDraft || AlarmSession.alarmId != alarmId) return
        runCatching { startActivity(MissionRouter.intent(this, alarmId)) }
    }

    private fun blockBackWhileRinging() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!isDraft && AlarmSession.alarmId == alarmId) return
                    finish()
                }
            },
        )
    }

    private fun buildUi(hour: Long?, minute: Long?, reason: String?) {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        val root = FrameLayout(this).apply { setBackgroundColor(NIGHT) }
        root.addView(previewView, FrameLayout.LayoutParams(-1, -1))

        // Viseur central : la preuve se fait là où l'utilisateur regarde déjà.
        val reticle = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setStroke(dp(3), COBALT)
                setColor(Color.TRANSPARENT)
            }
        }
        root.addView(
            reticle,
            FrameLayout.LayoutParams(dp(250), dp(250), Gravity.CENTER),
        )

        val topPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(20))
        }
        ViewCompat.setOnApplyWindowInsetsListener(topPanel) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(24), dp(20) + bars.top, dp(24), dp(20))
            insets
        }
        timeText = TextView(this).apply {
            text = if (hour != null && minute != null) {
                String.format("%02d:%02d", hour, minute)
            } else {
                ""
            }
            setTextColor(CHALK)
            textSize = 40f
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(dp(12).toFloat(), 0f, dp(2).toFloat(), SHADOW)
        }
        reasonText = TextView(this).apply {
            text = if (isPreview) "Essai sans sonnerie" else reason.orEmpty()
            setTextColor(CHALK)
            textSize = 16f
            maxLines = 1
            isSingleLine = true
            setShadowLayer(dp(10).toFloat(), 0f, dp(2).toFloat(), SHADOW)
        }
        val infoColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(timeText)
            addView(reasonText)
        }
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            addView(
                infoColumn,
                LinearLayout.LayoutParams(0, -2, 1f),
            )
        }
        buildReferencePreview()?.let { preview ->
            referencePreviewCard = preview
            headerRow.addView(
                preview,
                LinearLayout.LayoutParams(dp(104), dp(124)).apply {
                    marginStart = dp(14)
                },
            )
        }
        topPanel.addView(headerRow, LinearLayout.LayoutParams(-1, -2))
        root.addView(topPanel, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        val bottomPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(18), dp(24), dp(24))
        }
        ViewCompat.setOnApplyWindowInsetsListener(bottomPanel) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(24), dp(18), dp(24), dp(24) + bars.bottom)
            insets
        }

        statusText = TextView(this).apply {
            setTextColor(CHALK)
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setShadowLayer(dp(14).toFloat(), 0f, dp(2).toFloat(), SHADOW)
        }
        dotsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(14))
        }
        // Autant de pastilles que l'étape la plus exigeante : le mode peut changer en pleine
        // mission (repli vers le ciel), et refreshChrome n'affiche que celles du mode en cours.
        repeat(maxOf(MIN_ENROLLMENT_CAPTURES, SKY_REQUIRED, REQUIRED_MATCHES)) { index ->
            dotsRow.addView(
                View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(DIVIDER)
                    }
                },
                LinearLayout.LayoutParams(dp(12), dp(12)).apply {
                    marginStart = if (index == 0) 0 else dp(10)
                },
            )
        }

        captureButton = Button(this).apply {
            visibility = if (mode == NativeMissionMode.ENROLLMENT) View.VISIBLE else View.GONE
            isEnabled = false
            setTextColor(Color.WHITE)
            setBackgroundColor(COBALT)
            setOnClickListener { captureEnrollment() }
        }
        skyButton = Button(this).apply {
            visibility = View.GONE
            setTextColor(NIGHT)
            setBackgroundColor(AMBER)
            setOnClickListener { switchToSky() }
        }
        val emergencyButton = Button(this).apply {
            text = if (isPreview) "Quitter l’essai" else "Urgence"
            setTextColor(STEEL)
            setBackgroundColor(Color.TRANSPARENT)
            visibility = if (mode == NativeMissionMode.ENROLLMENT) View.GONE else View.VISIBLE
            setOnClickListener { if (isPreview) finish() else openEmergency() }
        }

        bottomPanel.addView(statusText, LinearLayout.LayoutParams(-1, -2))
        bottomPanel.addView(dotsRow, LinearLayout.LayoutParams(-2, -2))
        bottomPanel.addView(captureButton, LinearLayout.LayoutParams(-1, dp(54)))
        bottomPanel.addView(
            skyButton,
            LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) },
        )
        buildSnoozeButton()?.let { snooze ->
            bottomPanel.addView(
                snooze,
                LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) },
            )
        }
        bottomPanel.addView(
            emergencyButton,
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(4) },
        )
        root.addView(bottomPanel, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        refreshChrome()
    }

    /** Petit rappel visuel du repère, déchiffré uniquement le temps de cette activité. */
    private fun buildReferencePreview(): View? {
        val jpeg = referenceStore.getThumbnailJpeg(alarmId) ?: return null
        val bitmap = runCatching {
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        }.getOrNull()
        jpeg.fill(0)
        if (bitmap == null) return null

        val image = ImageView(this).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Photo du repère enregistré : $referenceLabel"
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setStroke(dp(2), COBALT)
                setColor(NIGHT)
            }
            clipToOutline = true
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = "Repère enregistré : $referenceLabel"
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(NIGHT)
                setStroke(dp(1), COBALT)
            }
            setPadding(dp(6), dp(6), dp(6), dp(5))
            addView(image, LinearLayout.LayoutParams(-1, dp(88)))
            addView(
                TextView(this@MissionActivity).apply {
                    text = "REPÈRE"
                    setTextColor(CHALK)
                    textSize = 11f
                    gravity = Gravity.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                },
                LinearLayout.LayoutParams(-1, dp(25)),
            )
            visibility = if (
                ReferencePreviewPolicy.shouldShow(mode, hasReference, true)
            ) View.VISIBLE else View.GONE
        }
    }

    /** Bouton de report, affiché seulement tant que le quota du réveil le permet. */
    private fun buildSnoozeButton(): View? {
        if (isDraft || mode == NativeMissionMode.ENROLLMENT) return null
        val remaining = SnoozePolicy.remaining(this, alarmId)
        if (remaining <= 0) return null
        val minutes = SnoozePolicy.minutes(this, alarmId)
        return Button(this).apply {
            text = "Répéter $minutes min · $remaining restant" +
                (if (remaining > 1) "s" else "")
            setTextColor(CHALK)
            setBackgroundColor(DIVIDER)
            setOnClickListener {
                isEnabled = false
                SnoozePolicy.request(this@MissionActivity, alarmId)
                finish()
            }
        }
    }

    /** Une seule ligne à l'écran : ce qu'il faut faire maintenant. */
    private fun refreshChrome() {
        if (!::statusText.isInitialized) return
        referencePreviewCard?.visibility = if (
            ReferencePreviewPolicy.shouldShow(mode, hasReference, true)
        ) View.VISIBLE else View.GONE
        val moving = motionSatisfied()
        statusText.text = when {
            finished -> "Accompli"
            mode == NativeMissionMode.ENROLLMENT -> when {
                capturingEnrollment -> "Enregistrement en cours…"
                !moving -> challenge.label
                enrollmentCount > 0 && !angleVariationSatisfied() -> "Changez d'angle"
                else -> "Cadrez $referenceLabel dans le viseur"
            }
            mode == NativeMissionMode.SKY_FALLBACK -> when {
                !upwardOrientation -> "Visez le ciel"
                !moving -> challenge.label
                else -> "${skyFrames.count { it }} / $SKY_REQUIRED"
            }
            isPreview && !hasReference -> "Reprenez les photos du repère"
            !hasReference -> "Repère absent · ciel dans ${countdown()}"
            else -> PlaceMatchPolicy.prompt(
                referenceLabel = referenceLabel,
                consecutive = consecutiveMatches,
                lastScore = lastVerifyScore,
                threshold = reference.threshold,
                required = REQUIRED_MATCHES,
            )
        }

        val matches = when (mode) {
            NativeMissionMode.ENROLLMENT -> enrollmentCount
            NativeMissionMode.SKY_FALLBACK -> skyFrames.count { it }
            else -> consecutiveMatches
        }
        val steps = when (mode) {
            NativeMissionMode.ENROLLMENT -> MIN_ENROLLMENT_CAPTURES
            NativeMissionMode.SKY_FALLBACK -> SKY_REQUIRED
            else -> REQUIRED_MATCHES
        }
        // Une étape unique n'a pas de progression à montrer : la rangée disparaît plutôt que
        // d'allumer une pastille à l'instant précis où l'écran bascule sur l'accompli.
        dotsRow.visibility = if (steps > 1) View.VISIBLE else View.GONE
        for (index in 0 until dotsRow.childCount) {
            val dot = dotsRow.getChildAt(index)
            dot.visibility = if (index < steps) View.VISIBLE else View.GONE
            (dot.background as GradientDrawable)
                .setColor(if (index < matches) COBALT else DIVIDER)
        }

        if (mode == NativeMissionMode.ENROLLMENT) {
            captureButton.text = if (enrollmentCount >= MIN_ENROLLMENT_CAPTURES) {
                "Ajouter la vue ${(enrollmentCount + 1).coerceAtMost(MAX_ENROLLMENT_CAPTURES)}/$MAX_ENROLLMENT_CAPTURES"
            } else {
                "Enregistrer ${enrollmentCount + 1}/$MIN_ENROLLMENT_CAPTURES"
            }
            return
        }

        val skyReady = !isDraft && AlarmSession.isSkyFallbackAvailable()
        skyButton.visibility = if (mode != NativeMissionMode.SKY_FALLBACK && skyReady) {
            View.VISIBLE
        } else {
            View.GONE
        }
        skyButton.text = "Preuve du ciel"
    }

    private fun countdown(): String {
        val remaining = AlarmSession.skyFallbackDelayMinutes * 60 - AlarmSession.elapsedSeconds()
        if (remaining <= 0) return "0:00"
        return String.format("%d:%02d", remaining / 60, remaining % 60)
    }

    private fun switchToSky() {
        if (mode == NativeMissionMode.SKY_FALLBACK || finished) return
        mode = NativeMissionMode.SKY_FALLBACK
        skyFrames.clear()
        consecutiveMatches = 0
        lastVerifyScore = -1.0
        rerollChallenge()
        createLabeler()
        refreshChrome()
    }

    private fun createLabeler() {
        if (imageLabeler != null) return
        imageLabeler = ImageLabeling.getClient(
            ImageLabelerOptions.Builder().setConfidenceThreshold(0.60f).build(),
        )
    }

    /**
     * Détecteur d'objets embarqué : modèle de base inclus dans ML Kit, aucun téléchargement.
     *
     * Il ne nomme pas l'objet — il le localise. C'est sa boîte qui délimite le recadrage avant
     * comparaison d'empreintes ; sans détection, le carré central du viseur prend le relais.
     */
    private fun createObjectDetector() {
        if (objectDetector != null) return
        objectDetector = ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
                .enableMultipleObjects()
                .build(),
        )
    }

    private fun openEmergency() {
        startActivity(MainActivity.launchIntent(this, alarmId, MainActivity.ROUTE_EMERGENCY))
    }

    private fun setupEmbedder(): Boolean {
        return runCatching {
            val options = ImageEmbedderOptions.builder()
                .setBaseOptions(
                    BaseOptions.builder()
                        .setModelAssetPath(AlarmNativeApiImpl.MODEL_ASSET_PATH)
                        .build(),
                )
                .build()
            imageEmbedder = ImageEmbedder.createFromOptions(this, options)
        }.fold(
            onSuccess = { true },
            onFailure = { error ->
                Log.e(TAG, "Modèle MediaPipe indisponible", error)
                if (isDraft || mode == NativeMissionMode.ENROLLMENT) {
                    statusText.text = "Modèle indisponible"
                    return@fold false
                }
                // Le réveil reste actif. Le secours devient disponible au délai choisi.
                hasReference = false
                true
            },
        )
    }

    private fun setupSensors() {
        sensorManager = getSystemService(SensorManager::class.java)
        sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            if (isDestroyed || isFinishing || finished) return@addListener
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                val preview = Preview.Builder().build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                    .also { it.setAnalyzer(cameraExecutor, ::analyzeFrame) }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }.onFailure { error ->
                Log.e(TAG, "Ouverture de la caméra impossible", error)
                statusText.text = "Caméra indisponible"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyzeFrame(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (finished || processing || now - lastAnalysisAt < ANALYSIS_INTERVAL_MS) {
            image.close()
            return
        }
        processing = true
        lastAnalysisAt = now
        var bitmap: Bitmap? = null
        var bitmapRetained = false
        var asyncPending = false
        try {
            bitmap = image.toBitmapRgba()
            when (mode) {
                NativeMissionMode.SKY_FALLBACK -> {
                    // ML Kit garde l'image pendant tout le traitement : elle ne peut être recyclée
                    // que dans le rappel.
                    val submitted = validateSky(bitmap)
                    bitmapRetained = submitted
                    asyncPending = submitted
                }
                NativeMissionMode.ENROLLMENT -> {
                    latestEmbedding = embedCenterSquare(bitmap)
                    swapEnrollmentBitmap(bitmap)
                    bitmapRetained = true
                    runOnUiThread {
                        captureButton.isEnabled = !capturingEnrollment && latestEmbedding != null
                        refreshChrome()
                    }
                }
                else -> {
                    if (!hasReference) return
                    // La comparaison attend la localisation de l'objet : la frame reste retenue
                    // jusqu'à ce que scorePlace ait fini, comme pour la labellisation ciel.
                    locateThenScore(bitmap)
                    bitmapRetained = true
                    asyncPending = true
                }
            }
        } catch (error: Throwable) {
            Log.w(TAG, "Analyse interrompue", error)
        } finally {
            if (!bitmapRetained) bitmap?.recycle()
            if (!asyncPending) processing = false
            image.close()
        }
    }

    private fun embed(bitmap: Bitmap): FloatArray {
        val embedder = imageEmbedder ?: throw IllegalStateException("modèle indisponible")
        return embedder.embed(BitmapImageBuilder(bitmap).build())
            .embeddingResult()
            .embeddings()
            .first()
            .floatEmbedding()
    }

    /**
     * Empreinte du carré central du viseur.
     *
     * Elle n'arme que le bouton d'enrôlement : la vue réellement mémorisée est recalculée au
     * moment de la capture, sur le meilleur recadrage disponible.
     */
    private fun embedCenterSquare(bitmap: Bitmap): FloatArray? {
        val region = CropMath.centerSquare(bitmap.width, bitmap.height, CENTER_CROP_COVERAGE)
            ?: return null
        return runCatching {
            val crop = Bitmap.createBitmap(bitmap, region.left, region.top, region.width, region.height)
            try {
                embed(crop)
            } finally {
                if (crop !== bitmap) crop.recycle()
            }
        }.getOrNull()
    }

    /**
     * Localise l'objet avec le détecteur embarqué, puis ne compare que lui.
     *
     * C'est la correction centrale : une empreinte de scène complète compare aussi la table, le
     * mur et la lumière — dès que l'objet bouge, elle s'effondre. Ici, chaque frame produit
     * plusieurs recadrages candidats (objets détectés, puis carré central du viseur en dernier
     * recours) et le meilleur score gagne : la comparaison cherche l'objet là où il se trouve
     * maintenant, au lieu de juger un décor qui a changé.
     */
    private fun locateThenScore(bitmap: Bitmap) {
        val detector = objectDetector
        if (detector == null) {
            scorePlace(bitmap, emptyList())
            return
        }
        detector.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { objects ->
                runOnAnalyzer(bitmap) { scorePlace(bitmap, objects.map { it.boundingBox }) }
            }
            .addOnFailureListener { error ->
                Log.w(TAG, "Localisation impossible : cadrage central seul", error)
                runOnAnalyzer(bitmap) { scorePlace(bitmap, emptyList()) }
            }
    }

    /**
     * Exécute sur le fil de l'analyseur, même si l'écran se ferme entre-temps.
     *
     * Un rappel ML Kit qui survitrait à l'activité ne doit ni planter sur un exécuteur éteint,
     * ni laisser une frame retenue : chaque sortie passe par [finishAnalysisFrame].
     */
    private fun runOnAnalyzer(bitmap: Bitmap, block: () -> Unit) {
        if (finished || isFinishing || isDestroyed) {
            finishAnalysisFrame(bitmap)
            return
        }
        runCatching { cameraExecutor.execute(block) }
            .onFailure { error ->
                Log.w(TAG, "Analyse arrêtée", error)
                finishAnalysisFrame(bitmap)
            }
    }

    /**
     * Compare les recadrages de la frame aux références, puis fait avancer la série de preuves.
     *
     * La validation du matin ne réclame aucun mouvement : elle cherche l'objet parmi **toutes**
     * les vues enrôlées (chaque recadrage candidat est confronté à chaque empreinte et le meilleur
     * score gagne). Un objet vu de face, de biais ou déplacé reste reconnu par la vue qui lui
     * correspond. La même règle s'applique à l'essai et au réveil.
     */
    private fun scorePlace(bitmap: Bitmap, boxes: List<Rect>) {
        try {
            val references = reference.embeddings
            if (references.isEmpty()) {
                hasReference = false
                return
            }
            val threshold = reference.threshold
            val regions = CropMath.candidateRegions(
                imageWidth = bitmap.width,
                imageHeight = bitmap.height,
                boxes = boxes.map { CropMath.Box(it.left, it.top, it.right, it.bottom) },
                maxBoxes = MAX_CROP_CANDIDATES,
                centerCoverage = CENTER_CROP_COVERAGE,
                boxPaddingFraction = DETECTION_PADDING_FRACTION,
            )
            var bestScore = -1.0
            for (region in regions) {
                val crop = runCatching {
                    Bitmap.createBitmap(bitmap, region.left, region.top, region.width, region.height)
                }.getOrNull() ?: continue
                val embedding = runCatching { embed(crop) }.getOrNull()
                if (crop !== bitmap) crop.recycle()
                if (embedding == null) continue
                val score = references.maxOf { EmbeddingMath.cosine(embedding, it) }
                if (score > bestScore) bestScore = score
            }
            if (bestScore < 0) return
            lastVerifyScore = bestScore
            // De quoi calibrer sur le terrain plutôt qu'à l'aveugle :
            // `adb logcat -s SuperAlarmyMission`.
            if (SystemClock.elapsedRealtime() - lastScoreTraceAt > SCORE_TRACE_INTERVAL_MS) {
                lastScoreTraceAt = SystemClock.elapsedRealtime()
                Log.d(
                    TAG,
                    String.format(
                        "score %.3f · seuil %.3f · %d recadrage(s) · %d référence(s) · série %d",
                        bestScore,
                        threshold,
                        regions.size,
                        references.size,
                        consecutiveMatches,
                    ),
                )
            }
            val previous = consecutiveMatches
            consecutiveMatches = PlaceMatchPolicy.nextConsecutive(previous, bestScore, threshold)
            runOnUiThread {
                if (finished || isDestroyed || isFinishing || mode != NativeMissionMode.PRECISE_PLACE) return@runOnUiThread
                refreshChrome()
                if (consecutiveMatches >= REQUIRED_MATCHES) completeMission()
            }
        } catch (error: Throwable) {
            Log.w(TAG, "Validation interrompue", error)
        } finally {
            finishAnalysisFrame(bitmap)
        }
    }

    /** Libère la frame analysée et rouvre l'analyseur, quel que soit le chemin de sortie. */
    private fun finishAnalysisFrame(bitmap: Bitmap) {
        if (!bitmap.isRecycled) bitmap.recycle()
        runOnUiThread { processing = false }
    }

    private fun swapEnrollmentBitmap(bitmap: Bitmap) {
        val previous = latestBitmap
        latestBitmap = bitmap
        if (previous !== bitmap) previous?.recycle()
    }

    /** Retourne `true` lorsque ML Kit a pris la charge du bitmap et le libérera lui-même. */
    private fun validateSky(bitmap: Bitmap): Boolean {
        val labeler = imageLabeler ?: return false
        val task = labeler.process(InputImage.fromBitmap(bitmap, 0))
        task
            .addOnSuccessListener { labels ->
                if (finished || isDestroyed || isFinishing || mode != NativeMissionMode.SKY_FALLBACK) return@addOnSuccessListener
                val sky = labels.any { it.text.equals("Sky", ignoreCase = true) }
                if (skyFrames.size == SKY_WINDOW) skyFrames.removeFirst()
                skyFrames.addLast(sky)
                val matches = skyFrames.count { it }
                refreshChrome()
                if (skyFrames.size == SKY_WINDOW && matches >= SKY_REQUIRED &&
                    upwardOrientation && motionSatisfied()
                ) {
                    completeMission()
                }
            }
            .addOnFailureListener { error -> Log.w(TAG, "Labellisation ciel impossible", error) }
            .addOnCompleteListener {
                bitmap.recycle()
                processing = false
            }
        return true
    }

    private fun captureEnrollment() {
        if (enrollmentCount >= MAX_ENROLLMENT_CAPTURES) {
            finish()
            return
        }
        if (capturingEnrollment || latestEmbedding == null) return
        if (!motionSatisfied()) {
            statusText.text = challenge.label
            return
        }
        if (enrollmentCount > 0 && !angleVariationSatisfied()) {
            statusText.text = "Changez d'angle"
            return
        }
        // Copie défensive : l'analyseur recycle latestBitmap en continu pendant la capture.
        val source = latestBitmap?.takeIf { !it.isRecycled }
            ?.let { runCatching { it.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() }
            ?: return
        capturingEnrollment = true
        captureButton.isEnabled = false
        locateThenEnroll(source)
    }

    /**
     * Même localisation que pour la mission : on enrôle l'objet seul, jamais le décor derrière
     * lui. Une référence d'objet recadré reste reconnaissable quand l'objet change de table,
     * de lumière ou d'angle — ce qu'une référence de scène complète ne permettait pas.
     */
    private fun locateThenEnroll(source: Bitmap) {
        val detector = objectDetector
        if (detector == null) {
            storeEnrollment(source, emptyList())
            return
        }
        detector.process(InputImage.fromBitmap(source, 0))
            .addOnSuccessListener { objects ->
                runOnAnalyzer(source) { storeEnrollment(source, objects.map { it.boundingBox }) }
            }
            .addOnFailureListener { error ->
                Log.w(TAG, "Localisation impossible : cadrage central", error)
                runOnAnalyzer(source) { storeEnrollment(source, emptyList()) }
            }
    }

    /**
     * Mémorise **tous** les recadrages candidats de la frame, pas seulement le meilleur.
     *
     * Le détecteur d'objets ne se comporte pas de la même façon le soir et au réveil : un petit
     * objet repéré en pleine lumière peut passer inaperçu à sept heures. Si le soir n'a retenu
     * que la boîte de l'objet et que le matin ne produit que le carré central, la comparaison
     * oppose un objet détouré à une scène entière et s'effondre, quel que soit le seuil.
     *
     * En conservant les deux familles — objet détouré et carré central — le matin trouve
     * toujours une référence de même nature à laquelle se comparer.
     */
    private fun storeEnrollment(source: Bitmap, boxes: List<Rect>) {
        try {
            val regions = CropMath.candidateRegions(
                imageWidth = source.width,
                imageHeight = source.height,
                boxes = boxes.map { CropMath.Box(it.left, it.top, it.right, it.bottom) },
                maxBoxes = 1,
                centerCoverage = CENTER_CROP_COVERAGE,
                boxPaddingFraction = DETECTION_PADDING_FRACTION,
            )
            if (regions.isEmpty()) return
            val region = regions.first()
            val crop = Bitmap.createBitmap(
                source,
                region.left,
                region.top,
                region.width,
                region.height,
            )
            val embedding = runCatching { embed(crop) }.getOrNull()
            val thumbnail = ByteArrayOutputStream().use { stream ->
                crop.compress(Bitmap.CompressFormat.JPEG, 68, stream)
                stream.toByteArray()
            }
            if (crop !== source) crop.recycle()
            if (embedding == null) return
            val vectors = mutableListOf(embedding)
            // Les recadrages suivants enrichissent la référence sans changer la vignette.
            for (extra in regions.drop(1)) {
                val extraCrop = runCatching {
                    Bitmap.createBitmap(source, extra.left, extra.top, extra.width, extra.height)
                }.getOrNull() ?: continue
                val extraEmbedding = runCatching { embed(extraCrop) }.getOrNull()
                if (extraCrop !== source) extraCrop.recycle()
                if (extraEmbedding != null) vectors.add(extraEmbedding)
            }
            if (isFinishing || isDestroyed) return
            val count = referenceStore.appendCapture(MissionReferenceStore.DRAFT_ID, vectors, thumbnail)
            runOnUiThread {
                enrollmentCount = count
                rotationAccumulatorRad = 0f
                rerollChallenge()
                if (count >= MIN_ENROLLMENT_CAPTURES) finish()
            }
        } catch (error: Throwable) {
            Log.w(TAG, "Capture impossible", error)
        } finally {
            source.recycle()
            runOnUiThread {
                capturingEnrollment = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                captureButton.isEnabled = !finished
                refreshChrome()
            }
        }
    }

    /** Rotation cumulée suffisante depuis la dernière vue enrôlée. */
    private fun angleVariationSatisfied(): Boolean =
        rotationAccumulatorRad >= MIN_CAPTURE_ROTATION_RAD

    private fun completeMission() {
        if (finished || isFinishing || isDestroyed) return
        if (isPreview) {
            finished = true
            handler.removeCallbacks(ticker)
            android.widget.Toast.makeText(this, "Repère reconnu", android.widget.Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (isDraft || AlarmSession.alarmId != alarmId) return
        finished = true
        handler.removeCallbacks(ticker)

        if (MissionCompletionPolicy.actionFor(mode) ==
            MissionCompletionAction.CONFIRM_SKY_OVERRIDE
        ) {
            runCatching { cameraProvider?.unbindAll() }
            startActivity(
                MainActivity.launchIntent(this, alarmId, MainActivity.ROUTE_SKY_OVERRIDE),
            )
            finish()
            return
        }

        val seconds = AlarmSession.elapsedSeconds()
        val chainCompleted = AlarmSession.advanceMission(this)
        if (chainCompleted) {
            // Le service émet l'événement final avec la durée réelle : l'émettre ici aussi
            // dupliquerait la ligne d'historique.
            startService(
                Intent(this, AlarmService::class.java).apply {
                    action = AlarmService.ACTION_STOP
                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                },
            )
            runOnUiThread { showMotivation(seconds) }
        } else {
            runOnUiThread { showNextMission() }
        }
    }

    private fun showNextMission() {
        runCatching { cameraProvider?.unbindAll() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
            setBackgroundColor(NIGHT)
        }
        root.addView(
            TextView(this).apply {
                text = "✓"
                setTextColor(GREEN)
                textSize = 54f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
            },
        )
        root.addView(
            TextView(this).apply {
                text = "Jalon accompli"
                setTextColor(CHALK)
                textSize = 30f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(18), 0, dp(10))
            },
        )
        root.addView(
            TextView(this).apply {
                text = "Mission ${AlarmSession.missionIndex + 1} sur ${AlarmSession.missionCount(this@MissionActivity)} prête."
                setTextColor(STEEL)
                textSize = 17f
                gravity = Gravity.CENTER
            },
        )
        root.addView(
            Button(this).apply {
                text = "Continuer la chaîne"
                setTextColor(Color.WHITE)
                setBackgroundColor(COBALT)
                setOnClickListener {
                    startActivity(MissionRouter.intent(this@MissionActivity, alarmId))
                    finish()
                }
            },
            LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(32) },
        )
        setContentView(root)
        WindowInsetsControllerCompat(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
    }

    /**
     * Écran de fin.
     *
     * Une parole d'auteur, tirée de la base embarquée : rien n'est calculé ni téléchargé pendant
     * que la personne attend, et la rotation écarte cette parole des trente réveils suivants.
     */
    private fun showMotivation(seconds: Long) {
        runCatching { cameraProvider?.unbindAll() }
        val quote = QuoteStore(this).takeNext()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
            setBackgroundColor(NIGHT)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(28), dp(28) + bars.top, dp(28), dp(28) + bars.bottom)
            insets
        }

        root.addView(
            TextView(this).apply {
                text = "\u2713"
                setTextColor(GREEN)
                textSize = 46f
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(3), GREEN)
                    setColor(Color.TRANSPARENT)
                }
            },
            LinearLayout.LayoutParams(dp(96), dp(96)),
        )

        if (alarmReason.isNotBlank()) {
            root.addView(
                TextView(this).apply {
                    text = alarmReason
                    setTextColor(STEEL)
                    textSize = 15f
                    gravity = Gravity.CENTER
                    setPadding(0, dp(26), 0, 0)
                },
            )
        }

        val messageView = TextView(this).apply {
            text = "« ${quote.text} »"
            setTextColor(CHALK)
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, dp(18), 0, dp(18))
        }
        root.addView(messageView)

        root.addView(
            TextView(this).apply {
                text = "— ${quote.author}"
                setTextColor(STEEL)
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(6))
            },
        )

        root.addView(
            TextView(this).apply {
                text = if (seconds in 1..600) "Debout en $seconds s" else "Réveil accompli"
                setTextColor(STEEL)
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(28))
            },
        )

        root.addView(
            Button(this).apply {
                text = "Commencer la journée"
                setTextColor(Color.WHITE)
                setBackgroundColor(COBALT)
                setOnClickListener { finish() }
            },
            LinearLayout.LayoutParams(-1, dp(54)),
        )

        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        WindowInsetsControllerCompat(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)


        // Garde-fou : l'écran ne doit pas rester indéfiniment allumé si personne ne le referme.
        handler.postDelayed({ if (!isFinishing) finish() }, AUTO_CLOSE_MS)
    }

    /**
     * Le mouvement doit être **récent** : un verrou à sens unique permettrait de secouer une fois
     * le téléphone puis de filmer une photo.
     */
    private fun motionSatisfied(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        lastMotionAtMs > 0L && nowMs - lastMotionAtMs <= MOTION_WINDOW_MS

    private fun rerollChallenge() {
        challenge = MOTION_CHALLENGES.filterNot { it == challenge }.random()
        lastMotionAtMs = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                // Intégration de la vitesse angulaire : mesure combien le téléphone a tourné
                // depuis la dernière capture, plafonnée aux valeurs physiquement plausibles.
                val nowNs = event.timestamp
                val magnitude = sqrt(event.values.sumOf { (it * it).toDouble() })
                if (magnitude < MAX_PLAUSIBLE_RATE && lastGyroTimestampNs > 0L) {
                    val deltaSeconds =
                        ((nowNs - lastGyroTimestampNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    rotationAccumulatorRad += (magnitude * deltaSeconds).toFloat()
                }
                lastGyroTimestampNs = nowNs
                val onAxis = abs(event.values[challenge.axis])
                if (onAxis > challenge.minRate && magnitude < MAX_PLAUSIBLE_RATE) {
                    lastMotionAtMs = SystemClock.elapsedRealtime()
                }
            }
            // La caméra arrière vise le ciel quand l'écran regarde le sol : une valeur absolue
            // accepterait aussi un téléphone pointé vers le bas.
            Sensor.TYPE_ACCELEROMETER -> upwardOrientation = event.values[2] < -UPWARD_THRESHOLD
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun ImageProxy.toBitmapRgba(): Bitmap {
        val plane = planes[0]
        val buffer = plane.buffer
        buffer.rewind()
        val paddedWidth = plane.rowStride / 4
        val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(buffer)
        if (paddedWidth == width) return padded
        return Bitmap.createBitmap(padded, 0, 0, width, height).also { padded.recycle() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        finished = true
        // Attendre les inférences déjà lancées avant de fermer le modèle natif.
        if (::cameraExecutor.isInitialized) {
            cameraExecutor.execute {
                imageEmbedder?.close()
                latestBitmap?.recycle()
            }
            cameraExecutor.shutdown()
        } else {
            imageEmbedder?.close()
        }
        imageLabeler?.close()
        imageLabeler = null
        objectDetector?.close()
        objectDetector = null
        super.onDestroy()
    }

    private data class MotionChallenge(val label: String, val axis: Int, val minRate: Float)

    companion object {
        private const val TAG = "SuperAlarmyMission"
        const val EXTRA_MODE = "mission_mode"

        /**
         * Intention de l'écran de réveil : la caméra est lancée directement, sans passer par
         * l'interface Flutter ni par une page intermédiaire.
         */
        fun alarmIntent(context: Context, alarmId: String): Intent =
            Intent(context, MissionActivity::class.java).apply {
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_MODE, NativeMissionMode.PRECISE_PLACE.raw)
            }

        /**
         * Écran de secours « preuve du ciel », ouvert depuis une mission devenue impossible.
         *
         * Une mission insoluble est pire qu'une mission absente : sans porte de sortie, la
         * sonnerie ne s'arrête plus du tout.
         */
        fun skyIntent(context: Context, alarmId: String): Intent =
            alarmIntent(context, alarmId).apply {
                putExtra(EXTRA_MODE, NativeMissionMode.SKY_FALLBACK.raw)
            }
        private const val ANALYSIS_INTERVAL_MS = 450L
        private const val MOTION_WINDOW_MS = 2_500L
        private const val MAX_PLAUSIBLE_RATE = 12.0
        private const val UPWARD_THRESHOLD = 7.2f
        private const val SCORE_TRACE_INTERVAL_MS = 1_500L
        /**
         * Frames concordantes exigées pour arrêter le réveil : une seule.
         *
         * Le viseur analyse en continu et rend la main dès que l'objet est reconnu : aucun bouton
         * à toucher, aucune pose à tenir. Toute la rigueur repose donc sur le seuil de
         * ressemblance — c'est lui, et non un compteur de frames, qu'il faut relever si une vue
         * quelconque venait à valider par accident.
         */
        private const val REQUIRED_MATCHES = 1

        /** ~20° de rotation entre deux captures : chaque vue enrôlée est une vraie autre vue. */
        private const val MIN_CAPTURE_ROTATION_RAD = 0.35f

        /** Recadrages d'objets retenus par frame au maximum ; le carré central s'y ajoute. */
        private const val MAX_CROP_CANDIDATES = 3

        /** Part du petit côté couverte par le carré central du viseur. */
        private const val CENTER_CROP_COVERAGE = 0.9f

        /** Contexte conservé autour d'un objet détecté, en fraction de son grand côté. */
        private const val DETECTION_PADDING_FRACTION = 0.25f
        private const val SKY_WINDOW = 5
        private const val SKY_REQUIRED = 3
        private const val AUTO_CLOSE_MS = 120_000L
        private const val MIN_ENROLLMENT_CAPTURES = 3
        private const val MAX_ENROLLMENT_CAPTURES = MissionReferenceStore.MAX_CAPTURES

        /** Consignes tirées au sort : une capture statique ne peut pas les satisfaire. */
        private val MOTION_CHALLENGES = listOf(
            MotionChallenge("Penchez le téléphone", 0, 1.1f),
            MotionChallenge("Inclinez le téléphone", 1, 1.1f),
            MotionChallenge("Pivotez le téléphone", 2, 1.1f),
        )

        private val NIGHT = Color.rgb(14, 23, 38)
        private val CHALK = Color.rgb(244, 247, 245)
        private val STEEL = Color.rgb(133, 147, 162)
        private val COBALT = Color.rgb(47, 92, 255)
        private val AMBER = Color.rgb(255, 181, 71)
        private val DIVIDER = Color.rgb(44, 58, 77)
        private val GREEN = Color.rgb(85, 215, 157)
        private val SHADOW = Color.argb(190, 0, 0, 0)
    }
}
