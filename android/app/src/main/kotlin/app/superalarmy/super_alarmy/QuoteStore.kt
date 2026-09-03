package app.superalarmy.super_alarmy

import android.content.Context

/**
 * Choisit la parole du matin et retient celles déjà servies.
 *
 * Aucun réseau, aucun compte, aucune génération : la base est embarquée et le tirage se fait sur
 * l'appareil. C'est ce qui permet au message d'être prêt à l'instant où la mission s'achève,
 * sans jamais faire attendre quelqu'un qui vient de se lever.
 */
class QuoteStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /** Historique des index servis, du plus récent au plus ancien. */
    fun recent(): List<Int> = preferences.getString(KEY_RECENT, null)
        ?.split(',')
        ?.mapNotNull { it.trim().toIntOrNull() }
        ?: emptyList()

    /**
     * Tire la parole du jour et l'inscrit à l'historique.
     *
     * Un appel unique par réveil accompli : deux appels rapprochés consommeraient deux citations.
     */
    fun takeNext(): Quote {
        val quotes = MorningQuotes.all
        if (quotes.isEmpty()) return FALLBACK
        val history = recent()
        val index = QuoteRotation.next(quotes.size, history)
        val updated = QuoteRotation.remember(history, index, quotes.size)
        preferences.edit()
            .putString(KEY_RECENT, updated.joinToString(","))
            .apply()
        return quotes.getOrElse(index) { FALLBACK }
    }

    /** Remet le cycle à zéro. Utile en test et en cas de base remplacée. */
    fun reset() {
        preferences.edit().remove(KEY_RECENT).apply()
    }

    private companion object {
        const val PREFERENCES = "super_alarmy_quotes"
        const val KEY_RECENT = "recent"

        /** Une base vide ne doit jamais laisser l'écran de fin muet. */
        val FALLBACK = Quote(
            "Vous êtes debout, et c'était la seule chose négociable.",
            "Super Alarmy",
        )
    }
}
