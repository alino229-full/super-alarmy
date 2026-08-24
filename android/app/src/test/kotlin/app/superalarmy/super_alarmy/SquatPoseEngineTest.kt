package app.superalarmy.super_alarmy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Le squat vérifié par la pose du corps.
 *
 * Le retour de terrain à l'origine de ces cas : « il ne faut pas porter de pantalon, les jambes
 * doivent être nues ». Les scénarios ci-dessous reproduisent une jambe vêtue — chevilles perdues,
 * un côté bruité — et exigent que la flexion compte quand même.
 */
class SquatPoseEngineTest {

    /**
     * Une jambe en repères métriques, genou à l'origine.
     *
     * Dans un squat, c'est la **cuisse** qui pivote : le pied reste posé, le tibia reste à peu
     * près vertical, et la hanche descend de la verticale vers l'horizontale. Modéliser l'inverse
     * décrirait une extension assise, pas une flexion.
     */
    private fun leg(
        kneeDegrees: Float,
        jointVisibility: Float = 0.9f,
        ankleVisibility: Float = 0.9f,
        segment: Float = 0.42f,
    ): Triple<PosePoint, PosePoint, PosePoint> {
        val knee = PosePoint(0f, 0f, 0f, jointVisibility)
        // Repères métriques : l'axe y descend, la cheville est donc sous le genou.
        val ankle = PosePoint(0f, segment, 0f, ankleVisibility)
        val bend = Math.toRadians((180f - kneeDegrees).toDouble())
        val hip = PosePoint(
            0f,
            (-cos(bend) * segment).toFloat(),
            (-sin(bend) * segment).toFloat(),
            jointVisibility,
        )
        return Triple(hip, knee, ankle)
    }

    private fun frame(
        kneeDegrees: Float,
        jointVisibility: Float = 0.9f,
        ankleVisibility: Float = 0.9f,
        rightKneeDegrees: Float = kneeDegrees,
        rightVisibility: Float = jointVisibility,
    ): PoseFrame {
        val (hipL, kneeL, ankleL) = leg(kneeDegrees, jointVisibility, ankleVisibility)
        val (hipR, kneeR, ankleR) = leg(rightKneeDegrees, rightVisibility, ankleVisibility)
        return PoseFrame(hipL, hipR, kneeL, kneeR, ankleL, ankleR)
    }

    /** Une flexion complète : debout, descente, position basse tenue, remontée. */
    private fun cycle(bottom: Float, holdFrames: Int = 6): List<Float> = buildList {
        addAll(listOf(175f, 172f, 168f))
        var angle = 165f
        while (angle > bottom) {
            add(angle)
            angle -= 12f
        }
        repeat(holdFrames) { add(bottom) }
        var back = bottom
        while (back < 170f) {
            back += 12f
            add(back)
        }
        add(175f)
    }

    private fun run(
        engine: SquatPoseEngine,
        angles: List<Float>,
        jointVisibility: Float = 0.9f,
        ankleVisibility: Float = 0.9f,
        rightOffset: Float = 0f,
        rightVisibility: Float = jointVisibility,
        stepMs: Long = 100L,
    ): Pair<Int, MutableList<String>> {
        var reps = 0
        val messages = mutableListOf<String>()
        var timeMs = 1_000L
        for (angle in angles) {
            val outcome = engine.onPose(
                frame(
                    kneeDegrees = angle,
                    jointVisibility = jointVisibility,
                    ankleVisibility = ankleVisibility,
                    rightKneeDegrees = (angle + rightOffset).coerceIn(0f, 180f),
                    rightVisibility = rightVisibility,
                ),
                timeMs,
            )
            when (outcome) {
                is SquatOutcome.Repetition -> reps++
                is SquatOutcome.Guidance -> messages += outcome.message
                SquatOutcome.None -> Unit
            }
            timeMs += stepMs
        }
        return reps to messages
    }

    @Test
    fun `compte des flexions completes`() {
        val engine = SquatPoseEngine(SquatEffort.forDifficulty(1))
        val angles = cycle(bottom = 100f) + cycle(bottom = 100f) + cycle(bottom = 100f)
        assertEquals(3, run(engine, angles).first)
    }

    @Test
    fun `compte en pantalon quand les chevilles sont perdues`() {
        // Le cas signalé : bas de pantalon sombre, chevilles invisibles. L'inclinaison de la
        // cuisse suffit alors à mesurer la flexion.
        val engine = SquatPoseEngine(SquatEffort.forDifficulty(1))
        val (reps, _) = run(engine, cycle(bottom = 95f), ankleVisibility = 0.1f)
        assertEquals(1, reps)
    }

    @Test
    fun `compte avec une seule jambe nettement visible`() {
        // Un côté bruité par le tissu ne doit plus bloquer la mesure.
        val engine = SquatPoseEngine(SquatEffort.forDifficulty(1))
        val (reps, _) = run(
            engine,
            cycle(bottom = 100f),
            rightOffset = 60f,
            rightVisibility = 0.2f,
        )
        assertEquals(1, reps)
    }

    @Test
    fun `refuse deux jambes franchement desynchronisees`() {
        val engine = SquatPoseEngine(SquatEffort.forDifficulty(1))
        val (reps, messages) = run(engine, cycle(bottom = 100f), rightOffset = 70f)
        assertEquals(0, reps)
        assertTrue(messages.any { it.contains("ensemble") })
    }

    @Test
    fun `ne compte rien sans hanches ni genoux visibles`() {
        val engine = SquatPoseEngine(SquatEffort.forDifficulty(1))
        val (reps, messages) = run(engine, cycle(bottom = 95f), jointVisibility = 0.2f, rightVisibility = 0.2f)
        assertEquals(0, reps)
        assertTrue(messages.any { it.contains("Reculez") })
    }

    @Test
    fun `ne compte rien quand la descente est trop haute`() {
        val engine = SquatPoseEngine(SquatEffort.forDifficulty(3))
        val (reps, messages) = run(engine, cycle(bottom = 120f))
        assertEquals(0, reps)
        assertTrue(messages.any { it.contains("plus bas") })
    }

    @Test
    fun `une position basse relachee trop tot ne compte pas`() {
        val engine = SquatPoseEngine(SquatEffort.forDifficulty(3))
        val angles = listOf(175f, 150f, 120f, 100f, 88f, 88f, 120f, 150f, 175f)
        assertEquals(0, run(engine, angles, stepMs = 100L).first)
    }

    @Test
    fun `la difficulte fixe la profondeur et la tenue`() {
        assertEquals(125f, SquatEffort.forDifficulty(1).depthDegrees, 0.1f)
        assertEquals(105f, SquatEffort.forDifficulty(2).depthDegrees, 0.1f)
        assertEquals(92f, SquatEffort.forDifficulty(3).depthDegrees, 0.1f)
        assertEquals(0L, SquatEffort.forDifficulty(1).holdMs)
        assertEquals(450L, SquatEffort.forDifficulty(3).holdMs)
    }

    @Test
    fun `le cadrage est signale a l interface`() {
        val engine = SquatPoseEngine(SquatEffort.forDifficulty(1))
        engine.onPose(frame(175f, jointVisibility = 0.1f, rightVisibility = 0.1f), 1_000L)
        assertTrue(!engine.framed)
        engine.onPose(frame(175f), 1_100L)
        assertTrue(engine.framed)
    }
}
