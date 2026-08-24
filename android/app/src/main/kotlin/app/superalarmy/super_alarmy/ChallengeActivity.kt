package app.superalarmy.super_alarmy

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Missions sans caméra exécutées entièrement en Kotlin pendant la sonnerie. */
class ChallengeActivity : ComponentActivity(), SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private val motivationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var sensorManager: SensorManager
    private lateinit var mission: WakeMissionSpec
    private lateinit var alarmId: String
    private lateinit var counterText: TextView
    private lateinit var instructionText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var actionButton: Button
    private var alarmReason = ""
    private var alarmHour = 0
    private var alarmMinute = 0
    private var current = 0
    private var finished = false
    private var sensorRegistered = false
    private var expectedAnswer = 0
    private val stepEngine by lazy {
        StepEngine(
            hardwareAvailable = hasHardwareStepDetector(),
            effort = StepEffort.forDifficulty(mission.difficulty, mission.target),
        )
    }
    private val shakeEngine by lazy { ShakeEngine() }

    private val displayTypeface by lazy {
        runCatching {
            Typeface.createFromAsset(assets, "flutter_assets/assets/fonts/Saira-Variable.ttf")
        }.getOrDefault(Typeface.DEFAULT_BOLD)
    }
    private val bodyTypeface by lazy {
        runCatching {
            Typeface.createFromAsset(
                assets,
                "flutter_assets/assets/fonts/AtkinsonHyperlegible-Variable.ttf",
            )
        }.getOrDefault(Typeface.DEFAULT)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlarmSession.restore(this)
        alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID)
            ?: AlarmSession.alarmId
            ?: run {
                finish()
                return
            }
        if (!AlarmSession.isActive) {
            finish()
            return
        }
        val record = AlarmStore(this).get(alarmId)
        alarmReason = record?.reason.orEmpty()
        alarmHour = (record?.hour ?: 0L).toInt()
        alarmMinute = (record?.minute ?: 0L).toInt()
        mission = AlarmSession.currentMission(this)
        if (mission.type == WakeMissionType.PLACE_PHOTO) {
            startActivity(MissionActivity.alarmIntent(this, alarmId))
            finish()
            return
        }

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
        )
        configureSystemBars()
        blockBackWhileRinging()
        buildUi()
        AlarmSession.registerMissionAttempt()
        sensorManager = getSystemService(SensorManager::class.java)

        if (mission.type == WakeMissionType.MATH) {
            showNextEquation()
        } else {
            startMotionMission()
        }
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

    private fun configureSystemBars() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun blockBackWhileRinging() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = Unit
            },
        )
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(22))
            setBackgroundColor(NIGHT)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(22), dp(18) + bars.top, dp(22), dp(22) + bars.bottom)
            insets
        }

        root.addView(buildSealProgress(), LinearLayout.LayoutParams(-1, -2))
        root.addView(
            TextView(this).apply {
                text = missionTitle(mission.type)
                setTextColor(CHALK)
                textSize = 36f
                typeface = displayTypeface
                setPadding(0, dp(24), 0, dp(8))
            },
        )
        instructionText = TextView(this).apply {
            text = missionInstruction(mission.type)
            setTextColor(STEEL)
            textSize = 17f
            typeface = bodyTypeface
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        root.addView(instructionText)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(buildMissionBody(), FrameLayout.LayoutParams(-1, -1))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val emergency = Button(this).apply {
            text = "Urgence réelle"
            setTextColor(STEEL)
            setBackgroundColor(Color.TRANSPARENT)
            typeface = bodyTypeface
            setOnClickListener {
                startActivity(
                    MainActivity.launchIntent(
                        this@ChallengeActivity,
                        alarmId,
                        MainActivity.ROUTE_EMERGENCY,
                    ),
                )
            }
        }
        buildSnoozeButton()?.let { snooze ->
            root.addView(snooze, LinearLayout.LayoutParams(-1, dp(50)))
        }
        root.addView(emergency, LinearLayout.LayoutParams(-1, dp(48)))
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
    }

    /**
     * Bouton de report, affiché seulement tant que le quota du réveil le permet.
     */
    private fun buildSnoozeButton(): View? {
        val remaining = SnoozePolicy.remaining(this, alarmId)
        if (remaining <= 0) return null
        val minutes = SnoozePolicy.minutes(this, alarmId)
        return Button(this).apply {
            text = "Répéter $minutes min · $remaining restant" +
                (if (remaining > 1) "s" else "")
            setTextColor(CHALK)
            setBackgroundColor(DIVIDER)
            typeface = bodyTypeface
            setOnClickListener {
                isEnabled = false
                SnoozePolicy.request(this@ChallengeActivity, alarmId)
                finish()
            }
        }
    }

    private fun buildSealProgress(): View {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedSurface(COBALT, 18, 1)
        }
        wrapper.addView(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    TextView(this@ChallengeActivity).apply {
                        text = "CHAÎNE SCELLÉE"
                        setTextColor(COBALT_LIGHT)
                        textSize = 12f
                        typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
                        letterSpacing = 0.08f
                    },
                    LinearLayout.LayoutParams(0, -2, 1f),
                )
                addView(
                    TextView(this@ChallengeActivity).apply {
                        text = "${AlarmSession.missionIndex + 1}/${AlarmSession.missionCount(this@ChallengeActivity)}"
                        setTextColor(CHALK)
                        textSize = 15f
                        typeface = displayTypeface
                    },
                )
            },
        )
        val segments = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(11), 0, 0)
        }
        val count = AlarmSession.missionCount(this)
        repeat(count) { index ->
            segments.addView(
                View(this).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(5).toFloat()
                        setColor(if (index <= AlarmSession.missionIndex) COBALT else DIVIDER)
                    }
                },
                LinearLayout.LayoutParams(0, dp(6), 1f).apply {
                    marginEnd = if (index == count - 1) 0 else dp(7)
                },
            )
        }
        wrapper.addView(segments, LinearLayout.LayoutParams(-1, -2))
        return wrapper
    }

    private fun buildMissionBody(): View {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(24))
        }
        val counterCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(28), dp(20), dp(28))
            background = roundedSurface(DIVIDER, 24, 1)
        }
        counterText = TextView(this).apply {
            setTextColor(CHALK)
            textSize = if (mission.type == WakeMissionType.MATH) 48f else 70f
            typeface = displayTypeface
            gravity = Gravity.CENTER
        }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = mission.target
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(COBALT)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(DIVIDER)
        }
        counterCard.addView(counterText, LinearLayout.LayoutParams(-1, -2))
        counterCard.addView(
            progressBar,
            LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(18) },
        )
        body.addView(counterCard, LinearLayout.LayoutParams(-1, -2))

        if (mission.type == WakeMissionType.MATH) {
            val answer = EditText(this).apply {
                hint = "Votre réponse"
                setHintTextColor(STEEL)
                setTextColor(CHALK)
                textSize = 22f
                typeface = bodyTypeface
                gravity = Gravity.CENTER
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
                background = roundedSurface(DIVIDER, 16, 1)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setSingleLine(true)
                imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            }
            body.addView(
                answer,
                LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(18) },
            )
            actionButton = Button(this).apply {
                text = "Valider le calcul"
                setTextColor(Color.WHITE)
                setBackgroundColor(COBALT)
                typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
                setOnClickListener { validateAnswer(answer) }
            }
            answer.setOnEditorActionListener { _, _, _ ->
                validateAnswer(answer)
                true
            }
            body.addView(
                actionButton,
                LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(12) },
            )
        } else {
            actionButton = Button(this).apply {
                text = "Mission en cours"
                isEnabled = false
                setTextColor(CHALK)
                typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
            }
            body.addView(
                actionButton,
                LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(18) },
            )
        }
        refreshCounter()
        return body
    }

    private fun showNextEquation() {
        val difficulty = mission.difficulty
        val operator = when (difficulty) {
            1 -> listOf('+', '-').random()
            2 -> listOf('+', '-', '×').random()
            else -> listOf('-', '×', '÷').random()
        }
        val (left, right, answer) = when (operator) {
            '+' -> {
                val max = if (difficulty == 1) 20 else 80
                val a = Random.nextInt(2, max)
                val b = Random.nextInt(2, max)
                Triple(a, b, a + b)
            }
            '-' -> {
                val max = if (difficulty == 1) 25 else 120
                val a = Random.nextInt(8, max)
                val b = Random.nextInt(2, a)
                Triple(a, b, a - b)
            }
            '×' -> {
                val max = if (difficulty == 2) 10 else 14
                val a = Random.nextInt(2, max)
                val b = Random.nextInt(2, max)
                Triple(a, b, a * b)
            }
            else -> {
                val b = Random.nextInt(2, 12)
                val answerValue = Random.nextInt(2, 13)
                Triple(b * answerValue, b, answerValue)
            }
        }
        expectedAnswer = answer
        counterText.text = "$left $operator $right"
        instructionText.text = "Calcul ${current + 1} sur ${mission.target} · sans calculatrice"
    }

    private fun validateAnswer(answerField: EditText) {
        if (finished) return
        val answer = answerField.text.toString().trim().toIntOrNull()
        if (answer == expectedAnswer) {
            current++
            progressBar.progress = current
            answerField.text.clear()
            if (current >= mission.target) {
                completeMission()
            } else {
                instructionText.setTextColor(GREEN)
                instructionText.text = "Correct. Continuez."
                handler.postDelayed({
                    instructionText.setTextColor(STEEL)
                    showNextEquation()
                }, 420L)
            }
        } else {
            instructionText.setTextColor(CORAL)
            instructionText.text = "Réponse incorrecte. Recalculez avant de continuer."
            answerField.selectAll()
        }
    }

    private fun startMotionMission() {
        if (mission.type == WakeMissionType.STEPS &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), REQUEST_ACTIVITY)
        }
        // L'accelerometre suffit a compter les pas : l'autorisation n'ajoute que le detecteur
        // materiel. La refuser ne doit jamais rendre la mission impossible.
        registerMotionSensor()
    }

    /**
     * L'accelerometre est toujours la source principale.
     *
     * Le detecteur materiel de pas demarre avec plusieurs foulees de retard sur beaucoup
     * d'appareils et reste muet sur quelques pas dans une chambre : s'y fier seul expliquait les
     * marches non comptees. Les deux sources alimentent le meme compteur, qui deduplique.
     */
    private fun registerMotionSensor() {
        if (sensorRegistered) return
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer == null) {
            instructionText.setTextColor(CORAL)
            instructionText.text = "Ce téléphone ne possède pas le capteur nécessaire. Utilisez Urgence réelle."
            return
        }
        sensorRegistered =
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        if (mission.type == WakeMissionType.STEPS) {
            registerHardwareStepDetector()
            // Le gyroscope n'alimentait aucune mission physique : c'est pourtant lui qui
            // distingue une marche d'un poignet que l'on remue.
            sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { gyroscope ->
                sensorManager.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME)
            }
        }
        instructionText.setTextColor(STEEL)
        instructionText.text = missionInstruction(mission.type)
    }

    /**
     * Le capteur matériel applique un modèle de démarche entraîné par le constructeur. Quand il
     * existe, son verdict devient obligatoire : l'accéléromètre ne compte plus seul.
     */
    private fun hasHardwareStepDetector(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null
    }

    private fun registerHardwareStepDetector() {
        if (mission.type != WakeMissionType.STEPS) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)?.let { detector ->
            sensorManager.registerListener(this, detector, SensorManager.SENSOR_DELAY_FASTEST)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_ACTIVITY) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            registerHardwareStepDetector()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (finished) return
        val now = SystemClock.elapsedRealtime()
        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            stepEngine.onGyroscope(event.values)
            return
        }
        if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) {
            handleStep(stepEngine.onHardwareStep(now))
            return
        }
        when (mission.type) {
            WakeMissionType.STEPS -> handleStep(stepEngine.onAccelerometer(event.values, now))
            WakeMissionType.SHAKE ->
                if (shakeEngine.onAccelerometer(event.values, now)) registerMovement()
            else -> Unit
        }
    }

    private fun handleStep(outcome: StepOutcome) {
        when (outcome) {
            is StepOutcome.Steps -> {
                instructionText.setTextColor(STEEL)
                instructionText.text = missionInstruction(mission.type)
                registerMovement(outcome.count)
            }
            is StepOutcome.Rejected -> {
                instructionText.setTextColor(CORAL)
                instructionText.text = "${outcome.reason} · marchez réellement"
            }
            StepOutcome.None -> Unit
        }
    }

    private fun registerMovement(count: Int = 1) {
        current += count
        refreshCounter()
        if (current < mission.target) return
        // Le total ne suffit pas en mode soutenu ou difficile : une série continue est exigée.
        if (mission.type == WakeMissionType.STEPS && !stepEngine.streakSatisfied) {
            instructionText.setTextColor(AMBER)
            instructionText.text = streakInstruction()
            return
        }
        completeMission()
    }

    private fun streakInstruction(): String {
        val required = StepEffort.forDifficulty(mission.difficulty, mission.target).continuousStreak
        val done = stepEngine.longestStreak
        return "Encore une série de $required pas sans pause · meilleure série : $done"
    }

    private fun refreshCounter() {
        if (mission.type == WakeMissionType.MATH) return
        counterText.text = "$current / ${mission.target}"
        progressBar.progress = current
        actionButton.text = when (mission.type) {
            WakeMissionType.STEPS -> "Marchez, téléphone en main"
            WakeMissionType.SHAKE -> "Mouvements amples, sans choc"
            else -> "Mission en cours"
        }
    }

    private fun completeMission() {
        if (finished) return
        finished = true
        sensorManager.unregisterListener(this)
        val seconds = AlarmSession.elapsedSeconds()
        val chainCompleted = AlarmSession.advanceMission(this)
        if (chainCompleted) {
            startService(
                Intent(this, AlarmService::class.java).apply {
                    action = AlarmService.ACTION_STOP
                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                },
            )
            showMotivationCompletion(seconds)
        } else {
            showCompletion(
                "Jalon accompli",
                "Mission ${AlarmSession.missionIndex + 1} prête.",
                continueChain = true,
            )
        }
    }

    /**
     * Dernier écran de la chaîne : le texte préparé par l'IA est préféré, mais l'arrêt de
     * l'alarme ne dépend jamais du réseau. Le générateur local répond immédiatement et varie en
     * fonction de la raison choisie dans l'assistant.
     */
    private fun showMotivationCompletion(seconds: Long) {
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
        val messageView = showCompletion(
            title = "Chaîne accomplie",
            body = message,
            reason = alarmReason,
        )

        // Si le message distant préparé pendant la sonnerie n'était pas encore arrivé, une
        // dernière tentative peut remplacer le secours local sans bloquer l'interface.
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
    }

    private fun showCompletion(
        title: String,
        body: String,
        continueChain: Boolean = false,
        reason: String = "",
    ): TextView {
        hideKeyboard()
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
                text = "✓"
                setTextColor(GREEN)
                textSize = 58f
                gravity = Gravity.CENTER
                typeface = displayTypeface
            },
        )
        root.addView(
            TextView(this).apply {
                text = title
                setTextColor(CHALK)
                textSize = 32f
                gravity = Gravity.CENTER
                typeface = displayTypeface
                setPadding(0, dp(18), 0, dp(10))
            },
        )
        if (reason.isNotBlank()) {
            root.addView(
                TextView(this).apply {
                    text = reason
                    setTextColor(STEEL)
                    textSize = 15f
                    gravity = Gravity.CENTER
                    typeface = bodyTypeface
                    setPadding(0, dp(8), 0, dp(10))
                },
            )
        }
        val bodyView = TextView(this).apply {
            text = body
            setTextColor(if (continueChain) STEEL else CHALK)
            textSize = if (continueChain) 17f else 25f
            gravity = Gravity.CENTER
            typeface = if (continueChain) bodyTypeface else {
                Typeface.create(bodyTypeface, Typeface.BOLD)
            }
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        root.addView(bodyView)
        if (continueChain) {
            root.addView(
                Button(this).apply {
                    text = "Continuer la chaîne"
                    setTextColor(Color.WHITE)
                    setBackgroundColor(COBALT)
                    typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
                    setOnClickListener {
                        startActivity(MissionRouter.intent(this@ChallengeActivity, alarmId))
                        finish()
                    }
                },
                LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(32) },
            )
        } else {
            root.addView(
                Button(this).apply {
                    text = "Commencer la journée"
                    setTextColor(Color.WHITE)
                    setBackgroundColor(COBALT)
                    typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
                    setOnClickListener { finish() }
                },
                LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(32) },
            )
        }
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        WindowInsetsControllerCompat(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        return bodyView
    }

    private fun hideKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    private fun magnitude(values: FloatArray): Float =
        sqrt(values.take(3).sumOf { (it * it).toDouble() }).toFloat()

    private fun roundedSurface(strokeColor: Int, radius: Int, strokeWidth: Int) =
        GradientDrawable().apply {
            cornerRadius = dp(radius).toFloat()
            setColor(SURFACE)
            setStroke(dp(strokeWidth), ColorUtils.setAlphaComponent(strokeColor, 150))
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        motivationScope.cancel()
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        super.onDestroy()
    }

    private fun missionTitle(type: WakeMissionType): String = when (type) {
        WakeMissionType.MATH -> "Réveillez votre cerveau"
        WakeMissionType.STEPS -> "Mettez-vous en marche"
        WakeMissionType.SQUATS -> "Activez votre corps"
        WakeMissionType.SHAKE -> "Brisez l’inertie"
        WakeMissionType.PLACE_PHOTO -> "Montrez votre repère"
    }

    private fun missionInstruction(type: WakeMissionType): String = when (type) {
        WakeMissionType.MATH -> "Résolvez chaque calcul pour ouvrir le prochain jalon."
        WakeMissionType.STEPS -> if (mission.difficulty >= 3) {
            "Marchez à cadence régulière : les secousses violentes sont écartées."
        } else {
            "Marchez, téléphone en main. Les pas trop rapprochés sont ignorés."
        }
        WakeMissionType.SQUATS -> "Les squats se vérifient à la caméra."
        WakeMissionType.SHAKE -> "Secouez le téléphone avec des gestes amples, sans le frapper."
        WakeMissionType.PLACE_PHOTO -> "Cadrez l’objet ou le lieu enregistré."
    }

    companion object {
        private const val EXTRA_MISSION_TYPE = "wake_mission_type"
        private const val REQUEST_ACTIVITY = 4201

        fun alarmIntent(context: Context, alarmId: String, type: WakeMissionType) =
            Intent(context, ChallengeActivity::class.java).apply {
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_MISSION_TYPE, type.wireName)
            }

        private val NIGHT = Color.rgb(14, 23, 38)
        private val SURFACE = Color.rgb(22, 35, 55)
        private val CHALK = Color.rgb(244, 247, 245)
        private val STEEL = Color.rgb(133, 147, 162)
        private val DIVIDER = Color.rgb(44, 58, 77)
        private val COBALT = Color.rgb(47, 92, 255)
        private val COBALT_LIGHT = Color.rgb(126, 154, 255)
        private val GREEN = Color.rgb(85, 215, 157)
        private val CORAL = Color.rgb(255, 79, 61)
        private val AMBER = Color.rgb(255, 181, 71)
    }
}
