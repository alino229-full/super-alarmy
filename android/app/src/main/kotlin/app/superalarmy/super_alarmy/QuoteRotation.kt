package app.superalarmy.super_alarmy

import kotlin.random.Random

/**
 * Ordre de passage des citations du matin.
 *
 * La règle demandée : aucune citation ne revient avant au moins trente jours. Elle est tenue par
 * un mécanisme plus fort qu'un simple garde-fou — un cycle complet. Tant que la base n'a pas été
 * parcourue entièrement, une citation déjà servie n'est jamais retirée du chapeau ; au passage au
 * cycle suivant, les dernières servies restent écartées le temps de la garde.
 *
 * Avec deux cents citations, cela repousse la première répétition à plus de six mois.
 */
object QuoteRotation {

    /**
     * Nombre de réveils accomplis pendant lesquels une citation servie ne peut pas revenir.
     *
     * Le compte se fait en tirages, pas en dates : un réveil par jour, la garde vaut trente
     * jours ; plusieurs réveils par jour, elle est d'autant plus stricte.
     */
    const val MINIMUM_GAP_DAYS = 30

    /**
     * @param total nombre de citations disponibles
     * @param recent index déjà servis, du plus récent au plus ancien
     */
    fun next(
        total: Int,
        recent: List<Int>,
        minimumGap: Int = MINIMUM_GAP_DAYS,
        random: Random = Random.Default,
    ): Int {
        if (total <= 0) return 0
        val blocked = recent.filter { it in 0 until total }.toSet()
        val candidates = (0 until total).filter { it !in blocked }
        if (candidates.isNotEmpty()) return candidates.random(random)
        // Base plus courte que la garde : on écarte au moins les plus récentes.
        val guard = recent.take(minimumGap.coerceAtMost(total - 1)).toSet()
        val fallback = (0 until total).filter { it !in guard }
        return if (fallback.isEmpty()) random.nextInt(total) else fallback.random(random)
    }

    /**
     * Historique mis à jour après affichage.
     *
     * Le cycle achevé, seules les dernières citations restent mémorisées : elles forment la garde
     * qui empêche une répétition à cheval sur deux cycles.
     */
    fun remember(
        recent: List<Int>,
        chosen: Int,
        total: Int,
        minimumGap: Int = MINIMUM_GAP_DAYS,
    ): List<Int> {
        val updated = ArrayList<Int>(recent.size + 1)
        updated += chosen
        updated += recent.filter { it != chosen }
        if (total > 0 && updated.size >= total) {
            return updated.take(minimumGap.coerceAtMost(total - 1).coerceAtLeast(0))
        }
        return updated
    }
}
