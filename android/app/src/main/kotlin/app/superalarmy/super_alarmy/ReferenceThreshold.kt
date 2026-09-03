package app.superalarmy.super_alarmy

/**
 * Seuil de reconnaissance du repère, calculé à partir des vues enrôlées.
 *
 * Cette règle vivait à l'intérieur du magasin chiffré, donc hors de portée des tests — et elle
 * était inversée : elle partait de la similarité **la pire** entre les vues du soir, si bien que
 * plus l'enrôlement était soigné, plus la barre du matin montait, jusqu'à 0,86. Un objet déplacé
 * de quelques dizaines de centimètres ne repassait jamais au-dessus.
 *
 * Extraite ici, la règle est bornée par le haut et ne varie que vers le bas : des vues très
 * différentes entre elles signalent un objet dont l'apparence change selon l'angle, ce qui
 * justifie d'être plus tolérant — jamais plus sévère.
 */
object ReferenceThreshold {
    const val BASE = 0.62
    const val MINIMUM = 0.46
    private const val MARGIN = 0.05

    fun forEmbeddings(embeddings: List<FloatArray>): Double {
        if (embeddings.size < 2) return BASE
        var worst = Double.MAX_VALUE
        for (first in embeddings.indices) {
            for (second in first + 1 until embeddings.size) {
                val similarity = EmbeddingMath.cosine(embeddings[first], embeddings[second])
                if (similarity < worst) worst = similarity
            }
        }
        return minOf(BASE, worst - MARGIN).coerceIn(MINIMUM, BASE)
    }
}
