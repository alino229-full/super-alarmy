package app.superalarmy.super_alarmy

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Détecteurs de mouvement des missions physiques.
 *
 * Classes Kotlin pures, alimentées par des échantillons de capteurs et vérifiables par signaux
 * synthétiques en test.
 *
 * Deux principes les gouvernent :
 *
 * 1. **La sévérité ne se négocie pas.** La difficulté choisie par la personne change l'effort
 *    demandé — durée de marche continue, profondeur des flexions — jamais la crédulité de la
 *    détection. Un réveil trompable en mode facile n'a aucune valeur.
 * 2. **Le téléphone n'observe que le téléphone.** Là où cette limite empêche toute preuve
 *    honnête, elle est nommée plutôt que masquée par des seuils.
 */

/**
 * Projette l'accélération sur la verticale réelle du téléphone.
 *
 * La gravité est isolée par un filtre passe-bas dont la constante de temps est exprimée en
 * secondes et recalculée à chaque échantillon. Un filtre à coefficient fixe suivait le mouvement
 * lui-même et annulait le signal utile.
 */
class VerticalProjection(private val tauSeconds: Float = 0.9f) {
    private val gravity = FloatArray(3)
    private var primed = false
    private var lastSampleMs = 0L

    /** Direction de la gravité, normalisée. Vide tant que le filtre n'est pas amorcé. */
    val direction: FloatArray? get() = if (primed) normalized() else null

    fun reset() {
        primed = false
        lastSampleMs = 0L
    }

    /** @return l'accélération verticale en m/s² (positive vers le haut), ou `null` à l'amorçage. */
    fun update(values: FloatArray, nowMs: Long): Float? {
        if (values.size < 3) return null
        if (!primed) {
            for (axis in 0..2) gravity[axis] = values[axis]
            primed = true
            lastSampleMs = nowMs
            return null
        }
        val deltaSeconds = (nowMs - lastSampleMs).coerceIn(1L, 200L) / 1000f
        lastSampleMs = nowMs
        val alpha = tauSeconds / (tauSeconds + deltaSeconds)
        for (axis in 0..2) {
            gravity[axis] = alpha * gravity[axis] + (1f - alpha) * values[axis]
        }
        val norm = magnitude(gravity)
        if (norm < 1f) return null
        var vertical = 0f
        for (axis in 0..2) vertical += (values[axis] - gravity[axis]) * gravity[axis]
        return vertical / norm
    }

    private fun normalized(): FloatArray? {
        val norm = magnitude(gravity)
        if (norm < 1f) return null
        return floatArrayOf(gravity[0] / norm, gravity[1] / norm, gravity[2] / norm)
    }

    private fun magnitude(v: FloatArray) = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
}

/**
 * Trois signatures qui séparent une démarche d'un geste de la main.
 *
 * Aucune ne demande de permission ni de modèle : elles se lisent dans l'accéléromètre et le
 * gyroscope, ce dernier n'étant jusqu'ici pas exploité par les missions physiques.
 */
class GaitSignature {
    private var rotationEnergy = 0f
    private var verticalEnergy = 0f
    private var lateralEnergy = 0f
    private var tiltDeviation = 0f
    private var referenceDirection: FloatArray? = null
    private var samples = 0

    /**
     * Les moyennes lissées ne veulent rien dire tant qu'elles n'ont pas convergé : pendant les
     * premières fractions de seconde, aucun verdict ne doit être rendu.
     */
    val warm: Boolean get() = samples >= WARMUP_SAMPLES

    /** Énergie de rotation lissée, en rad/s. */
    val rotation: Float get() = rotationEnergy

    /** Part du mouvement portée par la verticale, entre 0 et 1. */
    val verticalShare: Float
        get() {
            val total = verticalEnergy + lateralEnergy
            return if (total < 1e-3f) 0f else verticalEnergy / total
        }

    /** Écart angulaire moyen de la verticale, en degrés. */
    val tilt: Float get() = tiltDeviation

    fun onGyroscope(values: FloatArray) {
        if (values.size < 3) return
        val magnitude = sqrt(
            values[0] * values[0] + values[1] * values[1] + values[2] * values[2],
        )
        rotationEnergy += SMOOTHING * (magnitude - rotationEnergy)
    }

    fun onAcceleration(vertical: Float, values: FloatArray, direction: FloatArray?) {
        samples++
        verticalEnergy += SMOOTHING * (abs(vertical) - verticalEnergy)
        if (values.size >= 3 && direction != null) {
            var alongGravity = 0f
            for (axis in 0..2) alongGravity += values[axis] * direction[axis]
            var lateral = 0f
            for (axis in 0..2) {
                val component = values[axis] - alongGravity * direction[axis]
                lateral += component * component
            }
            lateralEnergy += SMOOTHING * (sqrt(lateral) - lateralEnergy)

            val reference = referenceDirection
            if (reference == null) {
                referenceDirection = direction.copyOf()
            } else {
                var dot = 0f
                for (axis in 0..2) dot += reference[axis] * direction[axis]
                val degrees = Math.toDegrees(
                    kotlin.math.acos(dot.coerceIn(-1f, 1f)).toDouble(),
                ).toFloat()
                tiltDeviation += SMOOTHING * (degrees - tiltDeviation)
                for (axis in 0..2) {
                    reference[axis] += SMOOTHING * (direction[axis] - reference[axis])
                }
            }
        }
    }

    /**
     * Une démarche garde le téléphone à peu près dans le même plan, avec peu de rotation et un
     * mouvement dominé par la verticale. Secouer à la main inverse les trois.
     */
    fun looksLikeGait(): Boolean {
        if (rotationEnergy > MAX_ROTATION) return false
        if (tiltDeviation > MAX_TILT_DEGREES) return false
        // La part verticale ne veut rien dire au repos : ce n'est alors que du bruit de capteur.
        // Ne l'exiger que lorsqu'il y a réellement du mouvement évite de rejeter les premiers pas
        // d'une personne qui démarre depuis l'immobilité.
        if (isMoving() && verticalShare < MIN_VERTICAL_SHARE) return false
        return true
    }

    private fun isMoving(): Boolean = verticalEnergy + lateralEnergy > MIN_MOVEMENT

    fun reason(): String = when {
        rotationEnergy > MAX_ROTATION -> "Trop de rotation du poignet"
        tiltDeviation > MAX_TILT_DEGREES -> "Le téléphone bascule trop"
        isMoving() && verticalShare < MIN_VERTICAL_SHARE -> "Mouvement pas assez vertical"
        else -> ""
    }

    private companion object {
        const val SMOOTHING = 0.04f
        const val MAX_ROTATION = 1.9f
        const val MAX_TILT_DEGREES = 22f
        const val MIN_VERTICAL_SHARE = 0.42f
        const val MIN_MOVEMENT = 0.35f
        const val WARMUP_SAMPLES = 40
    }
}

/** Ce que la difficulté change pour la marche : l'effort, jamais la détection. */
data class StepEffort(
    /** Nombre de pas à enchaîner sans pause pour valider la mission. */
    val continuousStreak: Int,
) {
    companion object {
        /**
         * @param difficulty 1 facile, 2 normal, 3 difficile
         * @param target nombre total de pas demandé
         */
        fun forDifficulty(difficulty: Int, target: Int): StepEffort = StepEffort(
            continuousStreak = when (difficulty.coerceIn(1, 3)) {
                1 -> 0
                2 -> target / 3
                else -> target / 2
            },
        )
    }
}

sealed interface StepOutcome {
    /** Rien de neuf. */
    data object None : StepOutcome

    /** Un ou plusieurs pas validés. */
    data class Steps(val count: Int) : StepOutcome

    /** Mouvement détecté mais écarté, avec la raison à afficher. */
    data class Rejected(val reason: String) : StepOutcome
}

/**
 * Comptage des pas.
 *
 * Le détecteur matériel d'Android applique un modèle de démarche entraîné par le constructeur :
 * quand il existe, **son verdict est requis**. L'accéléromètre et le gyroscope ne font alors que
 * corroborer. Les deux sources étaient auparavant fusionnées par un OU, si bien qu'il suffisait
 * de remuer le téléphone assis pour valider la mission.
 *
 * Sur un appareil dépourvu du capteur, le repli accélérométrique exige les trois signatures et
 * met les premiers pas en attente : ils ne sont validés ensemble que si la fenêtre ressemble
 * vraiment à une marche.
 */
class StepEngine(
    private val hardwareAvailable: Boolean,
    private val effort: StepEffort = StepEffort(0),
) {
    private val projection = VerticalProjection(0.9f)
    private val signature = GaitSignature()

    private var mean = 0f
    private var deviation = 0f
    private var armed = false
    private var lastStepMs = 0L
    private var lastRejection = ""
    private val recentSteps = ArrayDeque<Long>()
    private val pending = ArrayDeque<Long>()
    private val warmup = ArrayDeque<Long>()

    private var streak = 0
    private var bestStreak = 0

    /** Meilleure série de pas enchaînés sans pause. */
    val longestStreak: Int get() = bestStreak

    val streakSatisfied: Boolean get() = bestStreak >= effort.continuousStreak

    fun onGyroscope(values: FloatArray) = signature.onGyroscope(values)

    /** Un pas signalé par le capteur matériel. */
    fun onHardwareStep(nowMs: Long): StepOutcome {
        // Les tout premiers pas arrivent avant que les signatures aient convergé : ils attendent
        // plutôt que d'être accordés d'office, ce qui laissait passer le début d'une secousse.
        if (!signature.warm) {
            holdWarmup(nowMs)
            return StepOutcome.None
        }
        if (!signature.looksLikeGait()) {
            lastRejection = signature.reason()
            return StepOutcome.Rejected(lastRejection)
        }
        return if (accept(nowMs)) StepOutcome.Steps(1) else StepOutcome.None
    }

    /** Un échantillon d'accéléromètre. */
    fun onAccelerometer(values: FloatArray, nowMs: Long): StepOutcome {
        val vertical = projection.update(values, nowMs) ?: return StepOutcome.None
        signature.onAcceleration(vertical, values, projection.direction)

        mean += SMOOTHING * (vertical - mean)
        val centered = vertical - mean
        deviation += SMOOTHING * (abs(centered) - deviation)

        if (signature.warm && warmup.isNotEmpty()) {
            val released = releaseWarmup()
            if (released != StepOutcome.None) return released
        }

        // Le capteur matériel décide seul du comptage : ici, l'accéléromètre n'entretient que
        // les signatures qui corroborent ou écartent son verdict.
        if (hardwareAvailable) return StepOutcome.None

        val threshold = maxOf(MIN_PEAK, deviation * 1.25f)
        if (!armed) {
            if (centered > threshold) armed = true
            return StepOutcome.None
        }
        if (centered >= -threshold * 0.45f) return StepOutcome.None
        armed = false

        if (!signature.warm) {
            holdWarmup(nowMs)
            return StepOutcome.None
        }
        if (!signature.looksLikeGait()) {
            pending.clear()
            lastRejection = signature.reason()
            return StepOutcome.Rejected(lastRejection)
        }
        if (!accept(nowMs)) return StepOutcome.None

        // Validation par lot : les premiers pas restent en attente le temps de vérifier que la
        // cadence tient, ce qu'un geste isolé ne fait jamais.
        pending.addLast(nowMs)
        if (pending.size < BATCH_SIZE) return StepOutcome.None
        if (!cadenceIsRegular()) {
            pending.removeFirst()
            lastRejection = "Cadence irrégulière"
            return StepOutcome.Rejected(lastRejection)
        }
        val released = pending.size
        pending.clear()
        return StepOutcome.Steps(released)
    }

    private fun holdWarmup(nowMs: Long) {
        warmup.addLast(nowMs)
        if (warmup.size > WARMUP_BUFFER) warmup.removeFirst()
    }

    /** Verdict différé sur les pas mis en attente, une fois les signatures stabilisées. */
    private fun releaseWarmup(): StepOutcome {
        if (warmup.isEmpty()) return StepOutcome.None
        if (!signature.looksLikeGait()) {
            warmup.clear()
            lastRejection = signature.reason()
            return StepOutcome.Rejected(lastRejection)
        }
        var released = 0
        while (warmup.isNotEmpty()) {
            if (accept(warmup.removeFirst())) released++
        }
        return if (released > 0) StepOutcome.Steps(released) else StepOutcome.None
    }

    private fun cadenceIsRegular(): Boolean {
        if (pending.size < 3) return true
        val intervals = pending.zipWithNext { a, b -> (b - a).toFloat() }
        val average = intervals.average().toFloat()
        if (average !in MIN_INTERVAL_MS..MAX_INTERVAL_MS) return false
        val spread = intervals.maxOf { abs(it - average) }
        return spread <= average * MAX_INTERVAL_SPREAD
    }

    private fun accept(nowMs: Long): Boolean {
        val since = if (lastStepMs == 0L) Long.MAX_VALUE else nowMs - lastStepMs
        if (since < REFRACTORY_MS) return false
        if (recentSteps.size == BURST_WINDOW && nowMs - recentSteps.first() < BURST_MIN_MS) {
            lastRejection = "Cadence hors marche humaine"
            return false
        }
        streak = if (since <= STREAK_PAUSE_MS) streak + 1 else 1
        if (streak > bestStreak) bestStreak = streak
        lastStepMs = nowMs
        recentSteps.addLast(nowMs)
        if (recentSteps.size > BURST_WINDOW) recentSteps.removeFirst()
        return true
    }

    private companion object {
        const val SMOOTHING = 0.04f
        const val MIN_PEAK = 0.55f
        const val REFRACTORY_MS = 260L
        const val BURST_WINDOW = 4
        const val BURST_MIN_MS = 1_200L
        const val BATCH_SIZE = 4
        const val MIN_INTERVAL_MS = 300f
        const val MAX_INTERVAL_MS = 1_100f
        const val MAX_INTERVAL_SPREAD = 0.45f
        const val STREAK_PAUSE_MS = 2_500L
        const val WARMUP_BUFFER = 6
    }
}

/** Mouvements francs du poignet, sans exigence de posture. */
class ShakeEngine {
    private var lastMovementMs = 0L

    fun onAccelerometer(values: FloatArray, nowMs: Long): Boolean {
        if (values.size < 3) return false
        val magnitude = sqrt(
            values[0] * values[0] + values[1] * values[1] + values[2] * values[2],
        )
        if (abs(magnitude - EARTH_GRAVITY) <= THRESHOLD) return false
        if (lastMovementMs != 0L && nowMs - lastMovementMs < REFRACTORY_MS) return false
        lastMovementMs = nowMs
        return true
    }

    private companion object {
        const val EARTH_GRAVITY = 9.80665f
        const val THRESHOLD = 5.2f
        const val REFRACTORY_MS = 260L
    }
}
