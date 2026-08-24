package app.superalarmy.super_alarmy

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Un point de squelette.
 *
 * Les coordonnées viennent des repères **métriques** du modèle : un espace 3D en mètres centré
 * sur le bassin, indépendant du cadrage. La visibilité, elle, vient des repères image, qui seuls
 * expriment la confiance du modèle sur ce point précis.
 */
data class PosePoint(
    val x: Float,
    val y: Float,
    val z: Float,
    val visibility: Float,
)

/** Les six articulations utiles à une flexion. */
data class PoseFrame(
    val leftHip: PosePoint,
    val rightHip: PosePoint,
    val leftKnee: PosePoint,
    val rightKnee: PosePoint,
    val leftAnkle: PosePoint,
    val rightAnkle: PosePoint,
)

/** Ce que la difficulté change pour les squats : la profondeur et la tenue, pas la détection. */
data class SquatEffort(
    /** Angle du genou à atteindre, en degrés. Plus petit, plus bas. */
    val depthDegrees: Float,
    /** Durée minimale en position basse, en millisecondes. */
    val holdMs: Long,
) {
    companion object {
        fun forDifficulty(difficulty: Int): SquatEffort = when (difficulty.coerceIn(1, 3)) {
            1 -> SquatEffort(depthDegrees = 125f, holdMs = 0L)
            2 -> SquatEffort(depthDegrees = 105f, holdMs = 200L)
            else -> SquatEffort(depthDegrees = 92f, holdMs = 450L)
        }
    }
}

sealed interface SquatOutcome {
    data object None : SquatOutcome

    /** Une flexion complète, avec la profondeur réellement atteinte. */
    data class Repetition(val depthDegrees: Int) : SquatOutcome

    /** Ce qu'il manque pour que la flexion compte. */
    data class Guidance(val message: String) : SquatOutcome
}

/**
 * Comptage des squats à partir du squelette rendu par le modèle de pose.
 *
 * C'est le seul détecteur de l'application qui observe **le corps** et non le téléphone.
 *
 * Trois choix rendent la mesure utilisable habillé, alors qu'une première version exigeait en
 * pratique des jambes nues :
 *
 * 1. **La géométrie se lit en 3D métrique.** En vue de face, la cuisse pivote surtout vers la
 *    caméra : projetée à plat, elle semble à peine bouger. Les repères métriques du modèle voient
 *    cette profondeur.
 * 2. **Une seule jambe suffit.** Exiger les deux, puis refuser au moindre désaccord, bloquait
 *    tout dès qu'un pantalon rendait un côté bruité. La jambe la mieux vue décide ; la symétrie
 *    n'est vérifiée que si les deux sont franchement visibles.
 * 3. **La cheville est facultative.** C'est le point le plus fragile — bas de pantalon, pieds
 *    hors cadre. Sans elle, l'inclinaison de la cuisse donne la même information.
 */
class SquatPoseEngine(private val effort: SquatEffort) {

    private enum class Phase { STANDING, DESCENDING, BOTTOM, RISING }

    private var phase = Phase.STANDING
    private var bottomReachedMs = 0L
    private var deepestAngle = 180f
    private var lastGuidance = ""

    /** Vrai lorsque hanche et genou sont vus assez nettement pour mesurer. */
    var framed: Boolean = false
        private set

    /** Dernier angle de genou mesuré, pour l'affichage et le diagnostic. */
    var lastAngle: Int = 180
        private set

    fun onPose(frame: PoseFrame, nowMs: Long): SquatOutcome {
        val left = legAngle(frame.leftHip, frame.leftKnee, frame.leftAnkle)
        val right = legAngle(frame.rightHip, frame.rightKnee, frame.rightAnkle)
        val best = listOfNotNull(left, right).maxByOrNull { it.confidence }

        if (best == null) {
            framed = false
            phase = Phase.STANDING
            return guidance("Reculez : on doit voir vos hanches et vos genoux")
        }
        framed = true
        lastAngle = best.degrees.toInt()

        // La symétrie n'est un indice fiable que si les deux jambes sont franchement visibles.
        if (left != null && right != null &&
            left.confidence >= CONFIDENT && right.confidence >= CONFIDENT &&
            abs(left.degrees - right.degrees) > MAX_ASYMMETRY_DEGREES
        ) {
            return guidance("Fléchissez les deux jambes ensemble")
        }

        return advance(best.degrees, nowMs)
    }

    private fun advance(angle: Float, nowMs: Long): SquatOutcome = when (phase) {
        Phase.STANDING -> {
            if (angle < STANDING_DEGREES) {
                phase = Phase.DESCENDING
                deepestAngle = angle
            }
            SquatOutcome.None
        }

        Phase.DESCENDING -> {
            deepestAngle = minOf(deepestAngle, angle)
            when {
                angle <= effort.depthDegrees -> {
                    phase = Phase.BOTTOM
                    bottomReachedMs = nowMs
                    SquatOutcome.None
                }
                angle >= STANDING_DEGREES -> {
                    // Remontée sans être descendu assez bas : la flexion ne compte pas.
                    phase = Phase.STANDING
                    guidance("Descendez plus bas")
                }
                else -> SquatOutcome.None
            }
        }

        Phase.BOTTOM -> {
            deepestAngle = minOf(deepestAngle, angle)
            if (angle > effort.depthDegrees) {
                if (nowMs - bottomReachedMs < effort.holdMs) {
                    phase = Phase.DESCENDING
                    return guidance("Tenez la position basse")
                }
                phase = Phase.RISING
            }
            SquatOutcome.None
        }

        Phase.RISING -> {
            when {
                angle >= STANDING_DEGREES -> {
                    phase = Phase.STANDING
                    val depth = deepestAngle.toInt()
                    deepestAngle = 180f
                    lastGuidance = ""
                    SquatOutcome.Repetition(depth)
                }
                angle <= effort.depthDegrees -> {
                    // Redescente avant d'être remonté : on reste sur la même répétition.
                    phase = Phase.BOTTOM
                    bottomReachedMs = nowMs
                    SquatOutcome.None
                }
                else -> SquatOutcome.None
            }
        }
    }

    private data class LegAngle(val degrees: Float, val confidence: Float)

    /**
     * Angle du genou lorsque la cheville est visible, inclinaison de la cuisse sinon.
     *
     * Les deux mesures sont ramenées à la même échelle : 180° debout, 90° cuisse à l'horizontale.
     */
    private fun legAngle(hip: PosePoint, knee: PosePoint, ankle: PosePoint): LegAngle? {
        if (hip.visibility < MIN_VISIBILITY || knee.visibility < MIN_VISIBILITY) return null
        val confidence = minOf(hip.visibility, knee.visibility)
        if (ankle.visibility >= MIN_VISIBILITY) {
            val degrees = angleBetween(
                hip.x - knee.x, hip.y - knee.y, hip.z - knee.z,
                ankle.x - knee.x, ankle.y - knee.y, ankle.z - knee.z,
            ) ?: return LegAngle(thighDegrees(hip, knee), confidence * NO_ANKLE_PENALTY)
            return LegAngle(degrees, confidence)
        }
        return LegAngle(thighDegrees(hip, knee), confidence * NO_ANKLE_PENALTY)
    }

    /**
     * Inclinaison de la cuisse par rapport à la verticale, exprimée comme un angle de genou
     * équivalent : cuisse verticale (debout) vaut 180°, cuisse horizontale vaut 90°.
     */
    private fun thighDegrees(hip: PosePoint, knee: PosePoint): Float {
        val dx = hip.x - knee.x
        val dy = hip.y - knee.y
        val dz = hip.z - knee.z
        val length = sqrt(dx * dx + dy * dy + dz * dz)
        if (length < 1e-4f) return 180f
        // L'axe vertical du repère métrique : la hanche est au-dessus du genou quand on est debout.
        val fromVertical = Math.toDegrees(
            acos((abs(dy) / length).coerceIn(0f, 1f).toDouble()),
        ).toFloat()
        return (180f - fromVertical).coerceIn(0f, 180f)
    }

    private fun angleBetween(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
    ): Float? {
        val lengthA = sqrt(ax * ax + ay * ay + az * az)
        val lengthB = sqrt(bx * bx + by * by + bz * bz)
        if (lengthA < 1e-4f || lengthB < 1e-4f) return null
        val cosine = ((ax * bx + ay * by + az * bz) / (lengthA * lengthB)).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(cosine.toDouble())).toFloat()
    }

    private fun guidance(message: String): SquatOutcome {
        if (message == lastGuidance) return SquatOutcome.None
        lastGuidance = message
        return SquatOutcome.Guidance(message)
    }

    private companion object {
        /** Seuil abaissé : un pantalon sombre fait chuter la confiance sans rendre le point faux. */
        const val MIN_VISIBILITY = 0.35f
        const val CONFIDENT = 0.6f
        const val NO_ANKLE_PENALTY = 0.8f
        const val STANDING_DEGREES = 160f
        const val MAX_ASYMMETRY_DEGREES = 45f
    }
}
