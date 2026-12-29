package app.superalarmy.super_alarmy

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker.PoseLandmarkerOptions
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Squats vérifiés par la posture du corps.
 *
 * C'est la seule mission qui observe la personne et non le téléphone. Un accéléromètre tenu à la
 * main ne distingue pas une flexion des jambes d'un mouvement des bras : les deux produisent le
 * même signal. L'angle du genou, lui, ne se simule pas au poignet.
 *
 * En contrepartie, le téléphone doit être posé et vous voir en entier. Tout se passe sur
 * l'appareil : aucune image ne sort, aucune n'est conservée.
 */
class SquatActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var counterText: TextView
    private lateinit var guidanceText: TextView
    private lateinit var dotsRow: LinearLayout
    private lateinit var skyButton: Button
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var alarmId: String

    private val handler = Handler(Looper.getMainLooper())
    private var landmarker: PoseLandmarker? = null
    private var engine: SquatPoseEngine? = null
    private var cameraProvider: ProcessCameraProvider? = null

    private var target = 10
    private var current = 0
    private var finished = false
    private var processing = false
    private var lastAnalysisAt = 0L
    private var lastTraceAt = 0L

    private val ticker = object : Runnable {
        override fun run() {
            if (finished) return
            if (AlarmSession.alarmId != alarmId) {
                finish()
                return
            }
            refreshSkyButton()
            handler.postDelayed(this, 1_000L)
        }
    }

    /**
     * Ouvre le secours du ciel lorsque le délai réglé est écoulé.
     *
     * Les squats peuvent devenir impossibles — blessure, jambes couvertes, pièce trop sombre pour
     * la caméra, modèle de posture absent. Sans cette porte, la sonnerie ne s'arrête plus jamais
     * et il ne reste que la sortie d'urgence, qui inscrit un échec.
     */
    private fun refreshSkyButton() {
        if (!::skyButton.isInitialized) return
        skyButton.visibility = if (AlarmSession.isSkyFallbackAvailable()) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: run { finish(); return }
        val mission = AlarmSession.currentMission(this)
        target = mission.target.coerceAtLeast(1)
        engine = SquatPoseEngine(SquatEffort.forDifficulty(mission.difficulty))

        showAlarmWhenLocked()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        blockBackWhileRinging()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            buildMessage(
                "Autorisation caméra requise",
                "Les squats se vérifient à la caméra : accordez l'accès depuis le centre de protection, puis relancez la mission.",
            )
            return
        }

        buildUi(mission.difficulty)
        if (!setupLandmarker()) return
        cameraExecutor = Executors.newSingleThreadExecutor()
        startCamera()
        handler.post(ticker)
        AlarmSession.registerMissionAttempt()
    }

    override fun onStart() {
        super.onStart()
        AlarmSession.uiVisible()
    }

    override fun onStop() {
        AlarmSession.uiHidden()
        super.onStop()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (finished || !AlarmSession.isActive) return
        runCatching { startActivity(MissionRouter.intent(this, alarmId)) }
    }

    private fun blockBackWhileRinging() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (AlarmSession.isActive) return
                    finish()
                }
            },
        )
    }

    private fun setupLandmarker(): Boolean = runCatching {
        val options = PoseLandmarkerOptions.builder()
            .setBaseOptions(
                BaseOptions.builder().setModelAssetPath(MODEL_ASSET_PATH).build(),
            )
            .setRunningMode(RunningMode.IMAGE)
            .setNumPoses(1)
            .setMinPoseDetectionConfidence(0.6f)
            .setMinPosePresenceConfidence(0.6f)
            .setMinTrackingConfidence(0.6f)
            .build()
        landmarker = PoseLandmarker.createFromOptions(this, options)
    }.fold(
        onSuccess = { true },
        onFailure = { error ->
            Log.e(TAG, "Modèle de pose indisponible", error)
            buildMessage(
                "Modèle de pose absent",
                "Le contrôle des squats a besoin du modèle embarqué. Utilisez une autre mission ou la sortie d'urgence.",
            )
            false
        },
    )

    private fun buildUi(difficulty: Int) {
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
        // L'écran sert de lumière d'appoint : à un ou deux mètres, un cadre clair suffit à
        // faire ressortir des jambes vêtues dans une chambre encore sombre.
        val root = FrameLayout(this).apply { setBackgroundColor(FILL_LIGHT) }
        root.addView(
            previewView,
            FrameLayout.LayoutParams(-1, -1).apply {
                val inset = dp(30)
                setMargins(inset, inset, inset, inset)
            },
        )
        runCatching {
            window.attributes = window.attributes.apply { screenBrightness = 1f }
        }

        val topPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(20))
        }
        ViewCompat.setOnApplyWindowInsetsListener(topPanel) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(24), dp(20) + bars.top, dp(24), dp(20))
            insets
        }
        topPanel.addView(
            TextView(this).apply {
                text = "SQUATS"
                setTextColor(COBALT)
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.09f
            },
        )
        counterText = TextView(this).apply {
            text = "0 / $target"
            setTextColor(CHALK)
            textSize = 44f
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(dp(12).toFloat(), 0f, dp(2).toFloat(), SHADOW)
        }
        topPanel.addView(counterText)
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

        guidanceText = TextView(this).apply {
            text = when (difficulty) {
                1 -> "Posez le téléphone et reculez : on doit voir vos jambes"
                2 -> "Posez le téléphone, reculez, puis fléchissez franchement"
                else -> "Posez le téléphone, reculez : cuisses à l'horizontale, tenues"
            }
            setTextColor(CHALK)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setShadowLayer(dp(14).toFloat(), 0f, dp(2).toFloat(), SHADOW)
        }
        dotsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(14))
        }
        repeat(target.coerceAtMost(MAX_DOTS)) { index ->
            dotsRow.addView(
                View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(DIVIDER)
                    }
                },
                LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                    marginStart = if (index == 0) 0 else dp(8)
                },
            )
        }

        bottomPanel.addView(guidanceText, LinearLayout.LayoutParams(-1, -2))
        bottomPanel.addView(dotsRow, LinearLayout.LayoutParams(-2, -2))
        buildSnoozeButton()?.let { snooze ->
            bottomPanel.addView(
                snooze,
                LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) },
            )
        }
        skyButton = Button(this).apply {
            text = "Preuve du ciel"
            setTextColor(NIGHT)
            setBackgroundColor(AMBER)
            visibility = View.GONE
            setOnClickListener {
                startActivity(MissionActivity.skyIntent(this@SquatActivity, alarmId))
                finish()
            }
        }
        bottomPanel.addView(
            skyButton,
            LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) },
        )
        refreshSkyButton()
        bottomPanel.addView(
            Button(this).apply {
                text = "Urgence"
                setTextColor(STEEL)
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener {
                    startActivity(
                        MainActivity.launchIntent(this@SquatActivity, alarmId, MainActivity.ROUTE_EMERGENCY),
                    )
                }
            },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(4) },
        )
        root.addView(bottomPanel, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        setContentView(root)
        ViewCompat.requestApplyInsets(root)
    }

    private fun buildSnoozeButton(): View? {
        val remaining = SnoozePolicy.remaining(this, alarmId)
        if (remaining <= 0) return null
        val minutes = SnoozePolicy.minutes(this, alarmId)
        return Button(this).apply {
            text = "Répéter $minutes min · $remaining restant" + (if (remaining > 1) "s" else "")
            setTextColor(CHALK)
            setBackgroundColor(DIVIDER)
            setOnClickListener {
                isEnabled = false
                SnoozePolicy.request(this@SquatActivity, alarmId)
                finish()
            }
        }
    }

    private fun buildMessage(title: String, body: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
            setBackgroundColor(NIGHT)
        }
        root.addView(
            TextView(this).apply {
                text = title
                setTextColor(CHALK)
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            },
        )
        root.addView(
            TextView(this).apply {
                text = body
                setTextColor(STEEL)
                textSize = 16f
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, dp(24))
            },
        )
        root.addView(
            Button(this).apply {
                text = "Retour"
                setOnClickListener { finish() }
            },
            LinearLayout.LayoutParams(-1, dp(52)),
        )
        setContentView(root)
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
                // Caméra avant : le téléphone est posé face à la personne, qui doit se voir.
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            }.onFailure { error ->
                Log.e(TAG, "Ouverture de la caméra impossible", error)
                guidanceText.text = "Caméra indisponible"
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
        try {
            bitmap = image.toBitmapRgba()
            val result = landmarker?.detect(BitmapImageBuilder(bitmap).build())
            // La géométrie se lit sur les repères métriques : en vue de face, la cuisse pivote
            // vers la caméra et une projection à plat ne verrait presque rien bouger.
            val world = result?.worldLandmarks()?.firstOrNull()
            val onImage = result?.landmarks()?.firstOrNull()
            if (world == null || onImage == null ||
                world.size <= RIGHT_ANKLE || onImage.size <= RIGHT_ANKLE
            ) {
                runOnUiThread { guidanceText.text = "Reculez : on ne vous voit pas" }
                return
            }
            fun joint(index: Int) = PosePoint(
                x = world[index].x(),
                y = world[index].y(),
                z = world[index].z(),
                visibility = onImage[index].visibility().orElse(1f),
            )
            val frame = PoseFrame(
                leftHip = joint(LEFT_HIP),
                rightHip = joint(RIGHT_HIP),
                leftKnee = joint(LEFT_KNEE),
                rightKnee = joint(RIGHT_KNEE),
                leftAnkle = joint(LEFT_ANKLE),
                rightAnkle = joint(RIGHT_ANKLE),
            )
            traceVisibility(frame, now)
            val outcome = engine?.onPose(frame, now) ?: SquatOutcome.None
            runOnUiThread { apply(outcome) }
        } catch (error: Throwable) {
            Log.w(TAG, "Analyse de pose interrompue", error)
        } finally {
            bitmap?.recycle()
            processing = false
            image.close()
        }
    }

    /**
     * Trace périodique de ce que le modèle voit.
     *
     * `adb logcat -s SuperAlarmySquat` suffit alors à distinguer un problème de visibilité
     * d'un problème de géométrie, au lieu d'ajuster des seuils à l'aveugle.
     */
    private fun traceVisibility(frame: PoseFrame, nowMs: Long) {
        if (nowMs - lastTraceAt < TRACE_INTERVAL_MS) return
        lastTraceAt = nowMs
        Log.d(
            TAG,
            String.format(
                "visibilité hanches %.2f/%.2f genoux %.2f/%.2f chevilles %.2f/%.2f · angle %d°",
                frame.leftHip.visibility,
                frame.rightHip.visibility,
                frame.leftKnee.visibility,
                frame.rightKnee.visibility,
                frame.leftAnkle.visibility,
                frame.rightAnkle.visibility,
                engine?.lastAngle ?: 0,
            ),
        )
    }

    private fun apply(outcome: SquatOutcome) {
        when (outcome) {
            is SquatOutcome.Repetition -> {
                current++
                counterText.text = "$current / $target"
                guidanceText.text = "Flexion à ${outcome.depthDegrees}° · continuez"
                guidanceText.setTextColor(CHALK)
                refreshDots()
                if (current >= target) completeMission()
            }
            is SquatOutcome.Guidance -> {
                guidanceText.text = outcome.message
                guidanceText.setTextColor(AMBER)
            }
            SquatOutcome.None -> Unit
        }
    }

    private fun refreshDots() {
        for (index in 0 until dotsRow.childCount) {
            (dotsRow.getChildAt(index).background as GradientDrawable)
                .setColor(if (index < current) COBALT else DIVIDER)
        }
    }

    private fun completeMission() {
        if (finished || isFinishing || isDestroyed || AlarmSession.alarmId != alarmId) return
        finished = true
        handler.removeCallbacks(ticker)
        runCatching { cameraProvider?.unbindAll() }
        val chainCompleted = AlarmSession.advanceMission(this)
        if (chainCompleted) {
            startService(
                Intent(this, AlarmService::class.java).apply {
                    action = AlarmService.ACTION_STOP
                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                },
            )
        }
        guidanceText.text = if (chainCompleted) "Accompli" else "Jalon accompli"
        // La suite de la chaîne est prise en charge par le routeur de missions.
        window.decorView.postDelayed({
            if (!chainCompleted) startActivity(MissionRouter.intent(this, alarmId))
            finish()
        }, 700L)
    }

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
        if (::cameraExecutor.isInitialized) cameraExecutor.shutdownNow()
        landmarker?.close()
        landmarker = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "SuperAlarmySquat"
        const val MODEL_ASSET_PATH = "flutter_assets/assets/models/pose_landmarker_full.task"
        private const val ANALYSIS_INTERVAL_MS = 110L
        private const val TRACE_INTERVAL_MS = 2_000L
        private const val MAX_DOTS = 12

        private const val LEFT_HIP = 23
        private const val RIGHT_HIP = 24
        private const val LEFT_KNEE = 25
        private const val RIGHT_KNEE = 26
        private const val LEFT_ANKLE = 27
        private const val RIGHT_ANKLE = 28

        private val NIGHT = Color.rgb(14, 23, 38)
        private val FILL_LIGHT = Color.rgb(255, 244, 226)
        private val CHALK = Color.rgb(244, 247, 245)
        private val STEEL = Color.rgb(133, 147, 162)
        private val COBALT = Color.rgb(47, 92, 255)
        private val AMBER = Color.rgb(255, 181, 71)
        private val DIVIDER = Color.rgb(44, 58, 77)
        private val SHADOW = Color.argb(190, 0, 0, 0)

        fun alarmIntent(context: Context, alarmId: String): Intent =
            Intent(context, SquatActivity::class.java).apply {
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            }
    }
}
