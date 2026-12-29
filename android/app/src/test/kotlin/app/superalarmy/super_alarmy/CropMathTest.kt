package app.superalarmy.super_alarmy

import app.superalarmy.super_alarmy.CropMath.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CropMathTest {
    @Test
    fun `un objet proche reste analysable même si sa marge dépasse le capteur`() {
        assertEquals(
            CropMath.Region(160, 0, 640, 480),
            CropMath.paddedSquareAround(Box(170, 0, 640, 480), 640, 480, 0.25f),
        )
    }

    @Test
    fun `deux détections identiques ne masquent pas le second objet`() {
        val box = Box(50, 50, 250, 250)
        val regions = CropMath.candidateRegions(
            640, 480, listOf(box, box, Box(350, 50, 450, 150)), 2, 0.9f, 0.25f,
        )
        assertTrue(CropMath.Region(325, 25, 475, 175) in regions)
    }

    @Test
    fun `centerSquare couvre le petit côté et reste centrée`() {
        val region = CropMath.centerSquare(640, 480, coverage = 0.9f)
        assertNotNull(region)
        region!!
        assertEquals(432, region.width)
        assertEquals(432, region.height)
        assertEquals((640 - 432) / 2, region.left)
        assertEquals((480 - 432) / 2, region.top)
    }

    @Test
    fun `centerSquare refuse une image vide ou une coverage invalide`() {
        assertNull(CropMath.centerSquare(0, 480, 0.9f))
        assertNull(CropMath.centerSquare(640, 0, 0.9f))
        assertNull(CropMath.centerSquare(640, 480, 0f))
        assertNull(CropMath.centerSquare(640, 480, 1.5f))
    }

    @Test
    fun `paddedSquareAround étend la boîte en carré rembourré`() {
        // Boîte 100x200 : le carré prend le grand côté + rembourrage de 25% de chaque côté.
        val region = CropMath.paddedSquareAround(
            Box(left = 100, top = 100, right = 200, bottom = 300),
            imageWidth = 640,
            imageHeight = 480,
            paddingFraction = 0.25f,
        )
        assertNotNull(region)
        region!!.let {
            assertEquals(300, it.width)
            assertEquals(300, it.height)
            assertEquals(0, it.left) // centre x = 150, demi-côté 150 -> colle au bord gauche
            assertEquals(50, it.top) // centre y = 200 -> top = 50
        }
    }

    @Test
    fun `paddedSquareAgainst glisse contre le bord au lieu de déborder`() {
        val region = CropMath.paddedSquareAround(
            Box(left = 600, top = 200, right = 640, bottom = 240),
            imageWidth = 640,
            imageHeight = 480,
            paddingFraction = 1f,
        )
        assertNotNull(region)
        region!!.let {
            assertTrue(it.left >= 0)
            assertTrue(it.right <= 640)
            assertTrue(it.top >= 0)
            assertTrue(it.bottom <= 480)
        }
    }

    @Test
    fun `clampBox rejette les boîtes hors image ou vides`() {
        assertNull(CropMath.clampBox(Box(-10, -10, -1, -1), 640, 480))
        assertNull(CropMath.clampBox(Box(100, 100, 100, 400), 640, 480))
        assertEquals(Box(0, 0, 640, 480), CropMath.clampBox(Box(-50, -50, 9999, 9999), 640, 480))
    }

    @Test
    fun `candidateRegions place les boîtes détectées avant le carré central`() {
        val small = Box(10, 10, 60, 60)
        val large = Box(200, 100, 500, 400)
        val regions = CropMath.candidateRegions(
            imageWidth = 640,
            imageHeight = 480,
            boxes = listOf(small, large),
            maxBoxes = 3,
            centerCoverage = 0.9f,
            boxPaddingFraction = 0.25f,
        )
        assertEquals(3, regions.size)
        // La plus vaste des détections d'abord.
        val paddedLarge = CropMath.paddedSquareAround(large, 640, 480, 0.25f)!!
        assertEquals(paddedLarge, regions.first())
        // Le carré central reste le dernier recours.
        val center = CropMath.centerSquare(640, 480, 0.9f)!!
        assertEquals(center, regions.last())
    }

    @Test
    fun `candidateRegions sans détection ne propose que le carré central`() {
        val regions = CropMath.candidateRegions(
            imageWidth = 640,
            imageHeight = 480,
            boxes = emptyList(),
            maxBoxes = 3,
            centerCoverage = 0.9f,
            boxPaddingFraction = 0.25f,
        )
        assertEquals(listOf(CropMath.centerSquare(640, 480, 0.9f)), regions)
    }

    @Test
    fun `candidateRegions dédoublonne et respecte la limite de candidats`() {
        val first = Box(0, 0, 200, 200)
        val duplicate = Box(5, 5, 195, 195) // même carré rembourré après extension
        val regions = CropMath.candidateRegions(
            imageWidth = 640,
            imageHeight = 480,
            boxes = listOf(first, duplicate),
            maxBoxes = 1,
            centerCoverage = 0.9f,
            boxPaddingFraction = 0.25f,
        )
        assertEquals(2, regions.size) // 1 détection unique + repli central
    }
}
