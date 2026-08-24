package app.superalarmy.super_alarmy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Vérification des détecteurs sur signaux synthétiques.
 *
 * Deux plaintes sont à l'origine de ces tests : « je marche et cela ne compte pas », puis
 * « je reste assis, je remue le téléphone, et cela compte ». Les scénarios ci-dessous couvrent
 * les deux faces, et les cas négatifs sont traités comme des exigences au même titre que les
 * cas positifs.
 */
class MotionDetectorsTest {
    private val sampleMs = 20L
    private val noise = Random(11)

    /** Accéléromètre d'un téléphone tenu droit : la gravité porte sur l'axe Y. */
    private fun sample(vertical: Float, lateral: Float = 0f, jitter: Float = 0.1f) = floatArrayOf(
        lateral + (noise.nextFloat() - 0.5f) * jitter,
        9.81f + vertical + (noise.nextFloat() - 0.5f) * jitter,
        (noise.nextFloat() - 0.5f) * jitter,
    )

    private fun gyro(magnitude: Float) = floatArrayOf(
        magnitude * 0.6f,
        magnitude * 0.5f,
        magnitude * 0.6f,
    )

    /**
     * Rejoue une scène complète.
     *
     * @param rotation énergie de rotation du poignet, en rad/s
     * @param tiltDegrees basculement progressif du téléphone
     */
    private fun play(
        seconds: Double,
        cadenceHz: Double,
        amplitude: Float,
        rotation: Float,
        tiltDegrees: Float = 0f,
        lateralShare: Float = 0.2f,
        hardware: Boolean = false,
        hardwareStepsPerSecond: Double = 0.0,
        difficulty: Int = 1,
        target: Int = 30,
    ): Int {
        val engine = StepEngine(hardware, StepEffort.forDifficulty(difficulty, target))
        var counted = 0
        var timeMs = 1_000L
        var nextHardwareStepMs = if (hardwareStepsPerSecond > 0) 1_000L else Long.MAX_VALUE
        val hardwarePeriodMs = if (hardwareStepsPerSecond > 0) {
            (1000.0 / hardwareStepsPerSecond).toLong()
        } else {
            Long.MAX_VALUE
        }
        val samples = (seconds * 1000 / sampleMs).toInt()
        repeat(samples) { index ->
            val t = index * sampleMs / 1000.0
            val phase = 2 * PI * cadenceHz * t
            val vertical = amplitude * sin(phase).toFloat()
            val lateral = amplitude * lateralShare * cos(phase).toFloat()
            // Un basculement lent fait dériver la verticale du repère téléphone.
            val tilt = (tiltDegrees * sin(2 * PI * 0.25 * t)).toFloat()
            val tiltRad = Math.toRadians(tilt.toDouble())
            val values = sample(vertical, lateral)
            val rotated = floatArrayOf(
                (values[0] * cos(tiltRad) - values[1] * sin(tiltRad)).toFloat(),
                (values[0] * sin(tiltRad) + values[1] * cos(tiltRad)).toFloat(),
                values[2],
            )
            engine.onGyroscope(gyro(rotation))
            when (val outcome = engine.onAccelerometer(rotated, timeMs)) {
                is StepOutcome.Steps -> counted += outcome.count
                else -> Unit
            }
            if (timeMs >= nextHardwareStepMs) {
                when (val outcome = engine.onHardwareStep(timeMs)) {
                    is StepOutcome.Steps -> counted += outcome.count
                    else -> Unit
                }
                nextHardwareStepMs += hardwarePeriodMs
            }
            timeMs += sampleMs
        }
        return counted
    }

    // ------------------------------------------------------------------ cas positifs

    @Test
    fun `compte une marche calme sans capteur materiel`() {
        val counted = play(seconds = 10.0, cadenceHz = 1.8, amplitude = 1.4f, rotation = 0.7f)
        assertTrue("pas comptés : $counted", counted in 12..20)
    }

    @Test
    fun `compte une marche tres douce sans capteur materiel`() {
        val counted = play(seconds = 12.0, cadenceHz = 1.6, amplitude = 0.9f, rotation = 0.6f)
        assertTrue("pas comptés : $counted", counted >= 12)
    }

    @Test
    fun `avec capteur materiel le comptage suit le capteur`() {
        val counted = play(
            seconds = 10.0,
            cadenceHz = 1.8,
            amplitude = 1.4f,
            rotation = 0.7f,
            hardware = true,
            hardwareStepsPerSecond = 1.8,
        )
        assertTrue("pas comptés : $counted", counted in 15..19)
    }

    // ------------------------------------------------------------------ cas negatifs

    @Test
    fun `assis en remuant le telephone ne compte aucun pas`() {
        // Le geste qui validait la mission : cadence plausible, mais poignet qui tourne.
        val counted = play(seconds = 15.0, cadenceHz = 2.0, amplitude = 3.5f, rotation = 4.5f)
        assertEquals(0, counted)
    }

    @Test
    fun `assis en remuant ne compte pas non plus avec le capteur materiel`() {
        val counted = play(
            seconds = 15.0,
            cadenceHz = 2.0,
            amplitude = 3.5f,
            rotation = 4.5f,
            hardware = true,
            hardwareStepsPerSecond = 2.0,
        )
        assertEquals(0, counted)
    }

    @Test
    fun `une rotation du poignet seule ne compte aucun pas`() {
        val counted = play(seconds = 12.0, cadenceHz = 1.7, amplitude = 2.0f, rotation = 3.2f)
        assertEquals(0, counted)
    }

    @Test
    fun `un telephone qui bascule sans cesse ne compte aucun pas`() {
        val counted = play(
            seconds = 12.0,
            cadenceHz = 1.8,
            amplitude = 2.0f,
            rotation = 0.8f,
            tiltDegrees = 45f,
        )
        assertEquals(0, counted)
    }

    @Test
    fun `un telephone pose ne compte aucun pas`() {
        val counted = play(seconds = 12.0, cadenceHz = 0.0, amplitude = 0f, rotation = 0.05f)
        assertEquals(0, counted)
    }

    @Test
    fun `des secousses hors cadence humaine ne comptent aucun pas`() {
        val counted = play(seconds = 8.0, cadenceHz = 7.0, amplitude = 9f, rotation = 6f)
        assertEquals(0, counted)
    }

    @Test
    fun `un mouvement lateral domine ne compte aucun pas`() {
        val counted = play(
            seconds = 12.0,
            cadenceHz = 1.8,
            amplitude = 1.6f,
            rotation = 0.6f,
            lateralShare = 3.5f,
        )
        assertEquals(0, counted)
    }

    // ------------------------------------------------------------------ effort

    @Test
    fun `la difficulte fixe la serie continue exigee sans toucher aux seuils`() {
        assertEquals(0, StepEffort.forDifficulty(1, 30).continuousStreak)
        assertEquals(10, StepEffort.forDifficulty(2, 30).continuousStreak)
        assertEquals(15, StepEffort.forDifficulty(3, 30).continuousStreak)
    }

    /** Rejoue une marche réelle : l'accéléromètre tourne en continu sous le capteur matériel. */
    private fun walkWithHardware(
        engine: StepEngine,
        steps: Int,
        gapMs: Long,
    ): Int {
        var counted = 0
        var timeMs = 1_000L
        repeat(steps) { index ->
            val samples = (gapMs / sampleMs).toInt().coerceAtLeast(1)
            repeat(samples) { tick ->
                val t = (index * samples + tick) * sampleMs / 1000.0
                val vertical = 1.5f * sin(2 * PI * 1.8 * t).toFloat()
                engine.onGyroscope(gyro(0.6f))
                // Les pas mis en attente à froid sont libérés par l'accéléromètre : cette voie
                // compte autant que le capteur matériel.
                when (val flushed = engine.onAccelerometer(sample(vertical), timeMs)) {
                    is StepOutcome.Steps -> counted += flushed.count
                    else -> Unit
                }
                timeMs += sampleMs
            }
            when (val outcome = engine.onHardwareStep(timeMs)) {
                is StepOutcome.Steps -> counted += outcome.count
                else -> Unit
            }
        }
        return counted
    }

    @Test
    fun `une marche continue satisfait la serie exigee`() {
        val engine = StepEngine(hardwareAvailable = true, effort = StepEffort.forDifficulty(3, 30))
        val counted = walkWithHardware(engine, steps = 20, gapMs = 560L)
        assertEquals(20, counted)
        assertTrue("série : ${engine.longestStreak}", engine.streakSatisfied)
    }

    @Test
    fun `des pas espaces comptent sans former de serie continue`() {
        val engine = StepEngine(hardwareAvailable = true, effort = StepEffort.forDifficulty(3, 30))
        // Un pas toutes les quatre secondes : le total progresse, la série non. Le progrès
        // acquis n'est jamais repris — seule l'exigence supplémentaire reste à satisfaire.
        val counted = walkWithHardware(engine, steps = 20, gapMs = 4_000L)
        assertEquals(20, counted)
        assertTrue("série : ${engine.longestStreak}", !engine.streakSatisfied)
    }

    @Test
    fun `les secousses gardent une fenetre refractaire`() {
        val engine = ShakeEngine()
        assertTrue(engine.onAccelerometer(floatArrayOf(0f, 25f, 0f), 1_000L))
        assertTrue(!engine.onAccelerometer(floatArrayOf(0f, 25f, 0f), 1_100L))
        assertTrue(engine.onAccelerometer(floatArrayOf(0f, 25f, 0f), 1_400L))
    }
}
