package app.superalarmy.super_alarmy

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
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
import app.superalarmy.super_alarmy.bridge.NativeAlarmEvent
import app.superalarmy.super_alarmy.bridge.NativeAlarmState
import app.superalarmy.super_alarmy.bridge.NativeMissionMode
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder.ImageEmbedderOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
    private val motivationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var imageEmbedder: ImageEmbedder? = null
    private var imageLabeler: ImageLabeler? = null
    private val referenceStore by lazy { MissionReferenceStore(applicationContext) }

    private lateinit var alarmId: String
    private var mode: NativeMissionMode = NativeMissionMode.PRECISE_PLACE
    private var referenceLabel: String = ""
    private var alarmReason: String = ""
    private var alarmHour: Int = 0
    private var alarmMinute: Int = 0
    private var cameraProvider: ProcessCameraProvider? = null
    private var hasReference = false
    private var latestEmbedding: FloatArray? = null
    private var latestBitmap: Bitmap? = null
    private var challenge: MotionChallenge = MOTION_CHALLENGES.random()
    private var lastMotionAtMs = 0L
    private var upwardOrientation = false
    private var consecutiveMatches = 0
    private var enrollmentCount = 0
    private val skyFrames = ArrayDeque<Boolean>()
    private var lastAnalysisAt = 0L
    private var processing = false
    private var finished = false

    private val ticker = object : Runnable {
        override fun run() {
            if (finished) return
            // La sonnerie peut être arrêtée ailleurs (dérogation) : l'écran doit se retirer seul.
            if (mode != NativeMissionMode.ENROLLMENT && !AlarmSession.isActive) {
                finish()
                return
            }
            if (mode == NativeMissionMode.PRECISE_PLACE && !hasReference &&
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

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        blockBackWhileRinging()

        val record = AlarmStore(this).get(alarmId)
        referenceLabel = record?.referenceLabel?.takeIf { it.isNotBlank() } ?: "votre repère"
        alarmReason = record?.reason.orEmpty()
        alarmHour = (record?.hour ?: 0L).toInt()
        alarmMinute = (record?.minute ?: 0L).toInt()
        hasReference = referenceStore.count(alarmId) > 0
        enrollmentCount = referenceStore.count(MissionReferenceStore.DRAFT_ID)

        if (mode != NativeMissionMode.ENROLLMENT) {
            if (AlarmSession.isActive) AlarmSession.registerMissionAttempt()
            // Sans repère enregistré, seule la preuve du ciel reste possible.
            if (!hasReference && AlarmSession.isSkyFallbackAvailable()) {
                mode = NativeMissionMode.SKY_FALLBACK
            }
        }

        buildUi(record?.hour, record?.minute, record?.reason)
        setupSensors()
        if (mode != NativeMissionMode.SKY_FALLBACK && !setupEmbedder()) return
        if (mode == NativeMissionMode.SKY_FALLBACK) createLabeler()
        cameraExecutor = Executors.newSingleThreadExecutor()
        startCamera()
        handler.post(ticker)
    }

    // onStart/onStop plutôt que onResume/onPause : pendant une transition d'activité, le compteur
    // ne doit jamais retomber à zéro, sinon le chien de garde du service relance l'écran de
    // sonnerie et détruit la caméra qui vient de s'ouvrir.
    override fun onStart() {
        super.onStart()
        AlarmSession.uiVisible()
    }

    override fun onStop() {
        AlarmSession.uiHidden()
        super.onStop()
    }

    /**
     * Ramène l'écran de réveil quand l'utilisateur tente de sortir par l'accueil ou les
     * applications récentes.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (finished || mode == NativeMissionMode.ENROLLMENT || !AlarmSession.isActive) return
        runCatching { startActivity(MissionRouter.intent(this, alarmId)) }
    }

    private fun blockBackWhileRinging() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (AlarmSession.isActive && mode != NativeMissionMode.ENROLLMENT) return
                    finish()
                }
            },
        )
    }

    private fun buildUi(hour: Long?, minute: Long?, reason: String?) {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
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
            text = reason.orEmpty()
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
        repeat(REQUIRED_MATCHES) { index ->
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
            text = "Urgence"
            setTextColor(STEEL)
            setBackgroundColor(Color.TRANSPARENT)
            visibility = if (mode == NativeMissionMode.ENROLLMENT) View.GONE else View.VISIBLE
            setOnClickListener { openEmergency() }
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
        if (mode == NativeMissionMode.ENROLLMENT) return null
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
                enrollmentCount >= MIN_ENROLLMENT_CAPTURES -> "$enrollmentCount vues · prêt"
                !moving -> challenge.label
                else -> "Cadrez, puis enregistrez"
            }
            mode == NativeMissionMode.SKY_FALLBACK -> when {
                !upwardOrientation -> "Visez le ciel"
                !moving -> challenge.label
                else -> "${skyFrames.count { it }} / $SKY_REQUIRED"
            }
            !hasReference -> "Repère absent · ciel dans ${countdown()}"
            consecutiveMatches > 0 -> "$consecutiveMatches / $REQUIRED_MATCHES"
            !moving -> challenge.label
            else -> "Montrez $referenceLabel"
        }

        val matches = when (mode) {
            NativeMissionMode.ENROLLMENT -> enrollmentCount
            NativeMissionMode.SKY_FALLBACK -> skyFrames.count { it }
            else -> consecutiveMatches
        }
        for (index in 0 until dotsRow.childCount) {
            val filled = index < matches
            (dotsRow.getChildAt(index).background as GradientDrawable)
                .setColor(if (filled) COBALT else DIVIDER)
        }

        if (mode == NativeMissionMode.ENROLLMENT) {
            captureButton.text = if (enrollmentCount >= MIN_ENROLLMENT_CAPTURES) {
                "Terminer"
            } else {
                "Enregistrer ${enrollmentCount + 1}/$MIN_ENROLLMENT_CAPTURES"
            }
            return
        }

        val skyReady = AlarmSession.isSkyFallbackAvailable()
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
                if (mode == NativeMissionMode.ENROLLMENT) {
                    statusText.text = "Modèle indisponible"
                    return@fold false
                }
                AlarmEventBridge.send(
                    NativeAlarmEvent(
                        alarmId = alarmId,
                        state = NativeAlarmState.FAILED,
                        occurredAtEpochMs = System.currentTimeMillis(),
                        scheduledAtEpochMs = AlarmSession.scheduledAtMs,
                        startedAtEpochMs = AlarmSession.startedAtMs,
                        durationSeconds = AlarmSession.elapsedSeconds(),
                        attempts = AlarmSession.attempts.toLong(),
                        message = "Modèle local indisponible : ${error.javaClass.simpleName}",
                    ),
                )
                // Le réveil ne doit pas devenir insoluble : la preuve du ciel prend le relais.
                switchToSky()
                cameraExecutor = Executors.newSingleThreadExecutor()
                startCamera()
                handler.post(ticker)
                false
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
                    latestEmbedding = embed(bitmap)
                    swapEnrollmentBitmap(bitmap)
                    bitmapRetained = true
                    runOnUiThread {
                        captureButton.isEnabled = true
                        refreshChrome()
                    }
                }
                else -> validatePlace(embed(bitmap))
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

    private fun swapEnrollmentBitmap(bitmap: Bitmap) {
        val previous = latestBitmap
        latestBitmap = bitmap
        if (previous !== bitmap) previous?.recycle()
    }

    private fun validatePlace(embedding: FloatArray) {
        val references = referenceStore.getEmbeddings(alarmId)
        if (references.isEmpty()) {
            hasReference = false
            runOnUiThread { refreshChrome() }
            return
        }
        val score = references.maxOf { EmbeddingMath.cosine(embedding, it) }
        val threshold = referenceStore.getThreshold(alarmId)
        val moving = motionSatisfied()
        val previous = consecutiveMatches
        consecutiveMatches = if (moving && score >= threshold) consecutiveMatches + 1 else 0
        if (previous > 0 && consecutiveMatches == 0) rerollChallenge()
        runOnUiThread { refreshChrome() }
        if (consecutiveMatches >= REQUIRED_MATCHES) completeMission()
    }

    /** Retourne `true` lorsque ML Kit a pris la charge du bitmap et le libérera lui-même. */
    private fun validateSky(bitmap: Bitmap): Boolean {
        val labeler = imageLabeler ?: return false
        val task = labeler.process(InputImage.fromBitmap(bitmap, 0))
        task
            .addOnSuccessListener { labels ->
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
        if (enrollmentCount >= MIN_ENROLLMENT_CAPTURES) {
            finish()
            return
        }
        val embedding = latestEmbedding ?: return
        if (!motionSatisfied()) {
            statusText.text = challenge.label
            return
        }
        val thumbnail = latestBitmap?.takeIf { !it.isRecycled }?.let { bitmap ->
            ByteArrayOutputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 68, stream)
                stream.toByteArray()
            }
        }
        referenceStore.appendEmbedding(MissionReferenceStore.DRAFT_ID, embedding, thumbnail)
        enrollmentCount = referenceStore.count(MissionReferenceStore.DRAFT_ID)
        rerollChallenge()
        refreshChrome()
        if (enrollmentCount >= MAX_ENROLLMENT_CAPTURES) finish()
    }

    private fun completeMission() {
        if (finished) return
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
     * Le texte est déjà prêt : soit celui préparé pendant la sonnerie par le générateur distant,
     * soit celui composé localement. Rien n'est calculé pendant que la personne attend.
     */
    private fun showMotivation(seconds: Long) {
        runCatching { cameraProvider?.unbindAll() }
        val store = MotivationStore(this)
        val prepared = store.takePrepared(alarmId)
        val previous = store.lastDelivered()
        val message = prepared
            ?.takeUnless { MotivationEngine.sameMessage(it, previous) }
            ?: MotivationEngine.composeDistinct(
                alarmReason,
                alarmHour,
                alarmMinute,
                seconds,
                previous,
            )
        store.rememberDelivered(message)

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
            text = message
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

        // Le message n'était pas prêt à temps : une dernière tentative peut encore le remplacer,
        // sans jamais retarder l'affichage.
        if (prepared == null && store.remoteEnabled) {
            motivationScope.launch {
                val late = RemoteMotivation.generate(
                    context = applicationContext,
                    reason = alarmReason,
                    hour = alarmHour,
                    minute = alarmMinute,
                    secondsToProve = seconds,
                )
                if (late != null && !MotivationEngine.sameMessage(late, message)) {
                    store.rememberDelivered(late)
                    runOnUiThread { messageView.text = late }
                }
            }
        }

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
                val onAxis = abs(event.values[challenge.axis])
                val magnitude = sqrt(event.values.sumOf { (it * it).toDouble() })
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
        motivationScope.cancel()
        handler.removeCallbacksAndMessages(null)
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        if (::cameraExecutor.isInitialized) cameraExecutor.shutdownNow()
        imageEmbedder?.close()
        imageEmbedder = null
        imageLabeler?.close()
        imageLabeler = null
        latestBitmap?.takeIf { !it.isRecycled }?.recycle()
        latestBitmap = null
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
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_MODE, NativeMissionMode.PRECISE_PLACE.raw)
            }
        private const val ANALYSIS_INTERVAL_MS = 450L
        private const val MOTION_WINDOW_MS = 2_500L
        private const val MAX_PLAUSIBLE_RATE = 12.0
        private const val UPWARD_THRESHOLD = 7.2f
        private const val REQUIRED_MATCHES = 3
        private const val SKY_WINDOW = 5
        private const val SKY_REQUIRED = 3
        private const val AUTO_CLOSE_MS = 120_000L
        private const val MIN_ENROLLMENT_CAPTURES = 3
        private const val MAX_ENROLLMENT_CAPTURES = 5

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
