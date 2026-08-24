package app.superalarmy.super_alarmy

import kotlin.random.Random

/**
 * Composition locale du message du matin.
 *
 * C'est le chemin garanti : il fonctionne hors ligne, sans compte et sans latence. Le générateur
 * distant, quand il est activé, ne fait que le remplacer lorsqu'il a répondu à temps.
 */
object MotivationEngine {

    enum class Intent { SPORT, TRAVAIL, ETUDE, PROCHES, SANTE, PROJET, NEUTRE }

    fun detect(reason: String): Intent {
        val text = reason.lowercase()
        fun has(vararg keys: String) = keys.any { text.contains(it) }
        return when {
            has("sport", "courir", "course", "run", "muscu", "salle", "vélo", "velo", "nage", "marche", "yoga") -> Intent.SPORT
            has("travail", "bureau", "boulot", "réunion", "reunion", "client", "chantier", "poste", "job") -> Intent.TRAVAIL
            has("étud", "etud", "cours", "révis", "revis", "exam", "concours", "mémoire", "memoire", "thèse", "these") -> Intent.ETUDE
            has("enfant", "fils", "fille", "famille", "maman", "papa", "école", "ecole", "crèche", "creche", "ami") -> Intent.PROCHES
            has("santé", "sante", "médecin", "medecin", "traitement", "rendez-vous", "kiné", "kine", "jeûne", "jeune") -> Intent.SANTE
            has("projet", "écrire", "ecrire", "code", "lancer", "entrepr", "boîte", "boite", "créer", "creer", "atelier") -> Intent.PROJET
            else -> Intent.NEUTRE
        }
    }

    /**
     * @param reason raison écrite par la personne la veille
     * @param secondsToProve temps écoulé entre la sonnerie et la preuve
     */
    fun compose(
        reason: String,
        hour: Int,
        minute: Int,
        secondsToProve: Long,
        random: Random = Random.Default,
    ): String {
        val cleaned = reason.trim().trimEnd('.', '!', '?')
        val closer = closers(hour, minute, secondsToProve).random(random)
        // Sans raison écrite, aucun modèle ne doit laisser apparaître son emplacement vide.
        if (cleaned.isEmpty()) return "${WITHOUT_REASON.random(random)} $closer"
        val opener = OPENERS.getValue(detect(cleaned)).random(random)
        return "${opener.replace(REASON_TOKEN, cleaned.replaceFirstChar { it.lowercase() })} $closer"
    }

    /**
     * Compose un secours local différent du dernier message réellement affiché.
     *
     * La génération distante peut être désactivée ou indisponible. Cette variante maintient tout
     * de même la sensation de nouveauté, sans réseau et sans retarder l'écran de réussite.
     */
    fun composeDistinct(
        reason: String,
        hour: Int,
        minute: Int,
        secondsToProve: Long,
        previous: String?,
        random: Random = Random.Default,
    ): String {
        repeat(DISTINCT_ATTEMPTS) {
            val candidate = compose(reason, hour, minute, secondsToProve, random)
            if (!sameMessage(candidate, previous)) return candidate
        }
        // Le catalogue contient plusieurs ouvertures et conclusions. Ce suffixe n'est atteint que
        // si une source de hasard personnalisée renvoie volontairement le même choix à chaque fois.
        return "${compose(reason, hour, minute, secondsToProve, random)} Nouvelle promesse tenue."
    }

    internal fun sameMessage(first: String?, second: String?): Boolean {
        if (first.isNullOrBlank() || second.isNullOrBlank()) return false
        return normalize(first) == normalize(second)
    }

    private fun normalize(value: String): String = value
        .lowercase()
        .replace(Regex("[^a-zà-ÿ0-9]+"), " ")
        .trim()

    private fun closers(hour: Int, minute: Int, seconds: Long): List<String> {
        val clock = String.format("%02d:%02d", hour, minute)
        val fast = seconds in 1..90
        return buildList {
            add("Debout à $clock, comme promis.")
            add("La journée commence du bon côté.")
            if (fast) add("$seconds secondes pour le prouver.")
            if (fast) add("Il a fallu $seconds secondes. C'est tout.")
            if (!fast) add("Vous y êtes, c'est ce qui compte.")
        }
    }

    private const val REASON_TOKEN = "{raison}"
    private const val DISTINCT_ATTEMPTS = 8

    private val WITHOUT_REASON = listOf(
        "Vous êtes debout, et c'était la seule chose négociable.",
        "La promesse d'hier soir tient encore ce matin.",
        "Le plus dur est derrière vous : vous avez ouvert les yeux et bougé.",
    )

    private val OPENERS: Map<Intent, List<String>> = mapOf(
        Intent.SPORT to listOf(
            "Le corps suit toujours celui qui se lève : $REASON_TOKEN, et vous êtes déjà debout.",
            "La partie la plus dure de $REASON_TOKEN vient de se jouer, et vous l'avez gagnée.",
            "Personne ne regrette $REASON_TOKEN une fois les chaussures aux pieds.",
        ),
        Intent.TRAVAIL to listOf(
            "Cette matinée vous appartient encore : $REASON_TOKEN commence à votre rythme.",
            "$REASON_TOKEN : vous arrivez en avance sur vous-même.",
            "Vous prenez la journée par le début, pas par la fin. $REASON_TOKEN vous attend.",
        ),
        Intent.ETUDE to listOf(
            "Le calme de cette heure ne se rattrape pas plus tard : $REASON_TOKEN.",
            "$REASON_TOKEN — l'heure la plus lucide de la journée est à vous.",
            "Ce que vous ferez maintenant pour $REASON_TOKEN, vous ne le referez pas ce soir.",
        ),
        Intent.PROCHES to listOf(
            "$REASON_TOKEN : ils verront quelqu'un de présent, pas quelqu'un de pressé.",
            "Vous vous êtes levé pour $REASON_TOKEN. Ça se remarque, même sans le dire.",
            "$REASON_TOKEN commence par être là. C'est fait.",
        ),
        Intent.SANTE to listOf(
            "$REASON_TOKEN : votre corps enregistre ce genre de matin.",
            "Vous tenez $REASON_TOKEN un jour de plus. C'est exactement comme ça que ça marche.",
            "$REASON_TOKEN ne demandait qu'une chose : que vous soyez là.",
        ),
        Intent.PROJET to listOf(
            "$REASON_TOKEN avance pendant que le monde dort encore.",
            "Vous venez d'offrir à $REASON_TOKEN l'heure que personne ne réclame.",
            "$REASON_TOKEN : la première heure est toujours celle qui décide.",
        ),
        Intent.NEUTRE to listOf(
            "$REASON_TOKEN : écrit hier soir, tenu ce matin.",
            "Vous vous êtes levé pour $REASON_TOKEN. Faites-en quelque chose.",
            "La raison tient debout. Vous aussi : $REASON_TOKEN.",
        ),
    )
}
