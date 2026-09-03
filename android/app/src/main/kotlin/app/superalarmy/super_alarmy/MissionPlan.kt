package app.superalarmy.super_alarmy

import android.content.Context
import android.content.Intent
import app.superalarmy.super_alarmy.bridge.NativeMissionMode
import org.json.JSONArray

enum class WakeMissionType(val wireName: String) {
    PLACE_PHOTO("placePhoto"),
    MATH("math"),
    STEPS("steps"),
    SQUATS("squats"),
    SHAKE("shake");

    companion object {
        fun fromWireName(value: String): WakeMissionType? = entries.firstOrNull { it.wireName == value }
    }
}

data class WakeMissionSpec(
    val type: WakeMissionType,
    val target: Int,
    val difficulty: Int,
)

object MissionPlanCodec {
    const val DEFAULT_JSON = "[{\"kind\":\"placePhoto\",\"target\":1,\"difficulty\":1}]"
    private const val MAX_MISSIONS = 5

    fun decode(raw: String?): List<WakeMissionSpec> = runCatching {
        val array = JSONArray(raw?.takeIf { it.isNotBlank() } ?: DEFAULT_JSON)
        buildList {
            for (index in 0 until minOf(array.length(), MAX_MISSIONS)) {
                val json = array.optJSONObject(index) ?: continue
                val type = WakeMissionType.fromWireName(json.optString("kind")) ?: continue
                add(
                    WakeMissionSpec(
                        type = type,
                        target = json.optInt("target", 1).coerceIn(1, 500),
                        difficulty = json.optInt("difficulty", 1).coerceIn(1, 3),
                    ),
                )
            }
        }.ifEmpty { decode(DEFAULT_JSON) }
    }.getOrElse {
        listOf(WakeMissionSpec(WakeMissionType.PLACE_PHOTO, 1, 1))
    }
}

object MissionProgress {
    /** Retourne l'index suivant, ou `null` lorsque le dernier jalon vient d'être accompli. */
    fun nextIndex(currentIndex: Int, missionCount: Int): Int? {
        if (missionCount <= 0) return null
        val next = currentIndex.coerceAtLeast(0) + 1
        return next.takeIf { it < missionCount }
    }
}

enum class MissionCompletionAction {
    ADVANCE_CHAIN,
    CONFIRM_SKY_OVERRIDE,
}

/**
 * Le secours ciel est une dérogation terminale, pas une mission de remplacement dans la chaîne.
 * Sa validation doit donc demander la phrase d'abandon sans consommer la mission courante.
 */
object MissionCompletionPolicy {
    fun actionFor(mode: NativeMissionMode): MissionCompletionAction =
        if (mode == NativeMissionMode.SKY_FALLBACK) {
            MissionCompletionAction.CONFIRM_SKY_OVERRIDE
        } else {
            MissionCompletionAction.ADVANCE_CHAIN
        }
}

object ReferencePreviewPolicy {
    fun shouldShow(
        mode: NativeMissionMode,
        hasReference: Boolean,
        hasThumbnail: Boolean,
    ): Boolean = mode == NativeMissionMode.PRECISE_PLACE && hasReference && hasThumbnail
}

/**
 * Reconnaissance du repère au réveil, sans défi gyroscopique.
 *
 * Les angles multiples enrôlés au coucher jouent le rôle que jouait le mouvement : fixer l'objet
 * suffit pour que le meilleur score parmi les vues franchisse le seuil. L'exigence ne disparaît
 * pas, elle change de forme — c'est la convergence de frames consécutives qui la porte.
 */
object PlaceMatchPolicy {

    /** Écart maximal au seuil en dessous duquel l'aperçu annonce l'objet plutôt qu'un ordre vague. */
    const val NEAR_MISS_DELTA = 0.05

    /** Une frame qui rate remet la preuve à zéro : rien ne s'accumule pendant les faux plans. */
    fun nextConsecutive(previous: Int, bestScore: Double, threshold: Double): Int =
        if (bestScore >= threshold) previous + 1 else 0

    /**
     * Le seul message utile au réveil : où en est la reconnaissance.
     *
     * Tant que la série n'a pas démarré, deux niveaux : l'objet est aperçu juste sous le seuil
     * (il faut tenir la position), ou il est encore introuvable (il faut le montrer).
     *
     * Quand une seule frame suffit, aucun compteur n'est annoncé : il n'existe pas d'état
     * intermédiaire à afficher entre « montrez l'objet » et la mission accomplie.
     */
    fun prompt(
        referenceLabel: String,
        consecutive: Int,
        lastScore: Double,
        threshold: Double,
        required: Int,
    ): String = when {
        consecutive > 0 && required > 1 -> "$consecutive / $required"
        lastScore >= threshold - NEAR_MISS_DELTA -> "Repère aperçu · ne bougez plus"
        else -> "Montrez $referenceLabel"
    }
}

object MissionRouter {
    fun intent(context: Context, alarmId: String): Intent {
        val mission = AlarmSession.currentMission(context)
        return when (mission.type) {
            WakeMissionType.PLACE_PHOTO -> MissionActivity.alarmIntent(context, alarmId)
            // Le squat est la seule mission qui doit observer le corps : elle a son propre écran.
            WakeMissionType.SQUATS -> SquatActivity.alarmIntent(context, alarmId)
            else -> ChallengeActivity.alarmIntent(context, alarmId, mission.type)
        }
    }
}
