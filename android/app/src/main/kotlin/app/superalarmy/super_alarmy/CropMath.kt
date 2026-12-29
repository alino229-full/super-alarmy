package app.superalarmy.super_alarmy

/**
 * Géométrie de recadrage des missions photo.
 *
 * Comparer une empreinte de scène complète revient à comparer la table, le mur et la lumière :
 * dès que l'objet bouge, la similarité s'effondre. Toute la chaîne de reconnaissance repose donc
 * désormais sur des empreintes d'**objets recadrés**. Cette classe porte la seule partie purement
 * géométrique — volontairement sans dépendance Android pour rester testable en JVM.
 */
object CropMath {

    /** Zone rectangulaire en pixels d'image, toujours bornée aux dimensions de l'image. */
    data class Region(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
        val area: Long get() = width.toLong() * height.toLong()
    }

    /** Boîte brute renvoyée par un détecteur, avant extension et bornage. */
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

    /**
     * Bornes une boîte détectée aux dimensions de l'image.
     *
     * @return `null` lorsque la boîte bornée est vide ou inversée : elle ne désigne rien.
     */
    fun clampBox(box: Box, imageWidth: Int, imageHeight: Int): Box? {
        if (imageWidth <= 0 || imageHeight <= 0) return null
        val left = box.left.coerceIn(0, imageWidth)
        val top = box.top.coerceIn(0, imageHeight)
        val right = box.right.coerceIn(0, imageWidth)
        val bottom = box.bottom.coerceIn(0, imageHeight)
        if (right - left <= 0 || bottom - top <= 0) return null
        return Box(left, top, right, bottom)
    }

    /**
     * Carré centré couvrant [coverage] du petit côté de l'image.
     *
     * C'est le repli quand aucun objet n'est localisé, et la zone que matérialise le viseur :
     * il doit rester généreux pour contenir ce que l'utilisateur voit dans le cadre.
     */
    fun centerSquare(imageWidth: Int, imageHeight: Int, coverage: Float): Region? {
        if (imageWidth <= 0 || imageHeight <= 0) return null
        if (coverage !in 0f..1f) return null
        val side = (minOf(imageWidth, imageHeight) * coverage).toInt()
        if (side <= 0) return null
        val left = (imageWidth - side) / 2
        val top = (imageHeight - side) / 2
        return Region(left, top, left + side, top + side)
    }

    /**
     * Étend une boîte détectée en un carré rembourré autour de l'objet.
     *
     * Le rembourrage ([paddingFraction] du grand côté de la boîte) garde un peu de contexte —
     * utile quand la détection mord sur l'objet — sans ramener toute la scène dans l'empreinte.
     * Le résultat est ensuite borné : contre un bord d'image, le carré glisse plutôt que déborder.
     */
    fun paddedSquareAround(
        box: Box,
        imageWidth: Int,
        imageHeight: Int,
        paddingFraction: Float,
    ): Region? {
        val bounded = clampBox(box, imageWidth, imageHeight) ?: return null
        if (!paddingFraction.isFinite() || paddingFraction < 0f) return null
        val base = maxOf(bounded.right - bounded.left, bounded.bottom - bounded.top)
        val padding = (base * paddingFraction).toInt()
        val side = minOf(base.toLong() + 2L * padding, imageWidth.toLong(), imageHeight.toLong()).toInt()
        val centerX = bounded.left + (bounded.right - bounded.left) / 2
        val centerY = bounded.top + (bounded.bottom - bounded.top) / 2
        val left = (centerX - side / 2).coerceIn(0, imageWidth - side)
        val top = (centerY - side / 2).coerceIn(0, imageHeight - side)
        return Region(left, top, left + side, top + side)
    }

    /**
     * Candidats de recadrage pour une frame, du plus prometteur au dernier recours.
     *
     * Les boîtes détectées viennent d'abord, les plus vastes en tête (l'objet le plus proche est
     * presque toujours celui que la personne montre), dédoublonnées ; le carré central ferme la
     * marche quand la détection n'a rien vu. À la validation, chaque candidat est comparé et le
     * meilleur score gagne : l'objet peut avoir déménagé, la comparaison le cherche partout.
     */
    fun candidateRegions(
        imageWidth: Int,
        imageHeight: Int,
        boxes: List<Box>,
        maxBoxes: Int,
        centerCoverage: Float,
        boxPaddingFraction: Float,
    ): List<Region> {
        val regions = mutableListOf<Region>()
        boxes.asSequence()
            .mapNotNull { paddedSquareAround(it, imageWidth, imageHeight, boxPaddingFraction) }
            .sortedByDescending { it.area }
            .distinct()
            .take(maxBoxes.coerceAtLeast(0))
            .toCollection(regions)
        centerSquare(imageWidth, imageHeight, centerCoverage)?.let { center ->
            if (regions.none { it == center }) regions += center
        }
        return regions
    }
}
