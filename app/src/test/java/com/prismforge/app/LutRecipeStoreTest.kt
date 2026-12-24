package com.prismforge.app

import com.prismforge.app.model.EditParams
import com.prismforge.app.pipeline.CubeLut
import com.prismforge.app.pipeline.LutRecipeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class LutRecipeStoreTest {

    private val identity2x2x2Cube = """
        # Sample 2x2x2 identity 3D LUT
        TITLE "Neutral Test"
        LUT_3D_SIZE 2
        DOMAIN_MIN 0.0 0.0 0.0
        DOMAIN_MAX 1.0 1.0 1.0
        0.0 0.0 0.0
        1.0 0.0 0.0
        0.0 1.0 0.0
        1.0 1.0 0.0
        0.0 0.0 1.0
        1.0 0.0 1.0
        0.0 1.0 1.0
        1.0 1.0 1.0
    """.trimIndent()

    @Test
    fun `parses valid 3D cube LUT and samples trilinearly`() {
        val result = CubeLut.parseCube(identity2x2x2Cube)
        assertTrue(result.isSuccess)
        val lut = result.getOrThrow()
        assertEquals("Neutral Test", lut.title)
        assertEquals(2, lut.size)

        val out = FloatArray(3)
        lut.sampleTrilinear(0.25f, 0.5f, 0.75f, out)
        assertEquals(0.25f, out[0], 0.001f)
        assertEquals(0.5f, out[1], 0.001f)
        assertEquals(0.75f, out[2], 0.001f)
    }

    @Test
    fun `rejects 1D cube LUT and mismatched triplet count`() {
        val oneD = "TITLE \"Bad\"\nLUT_1D_SIZE 2\n0 0 0\n1 1 1"
        assertTrue(CubeLut.parseCube(oneD).isFailure)

        val badCount = "TITLE \"Short\"\nLUT_3D_SIZE 2\n0 0 0\n1 1 1"
        assertTrue(CubeLut.parseCube(badCount).isFailure)
    }

    @Test
    fun `saves loads and deletes recipes and cube LUT files atomically`() {
        val tempDir = Files.createTempDirectory("pf_recipes_test").toFile()
        try {
            val store = LutRecipeStore(tempDir)
            val savedLut = store.saveCubeLut("moody.cube", identity2x2x2Cube).getOrThrow().first
            assertEquals("Neutral Test", savedLut.title)
            assertEquals(1, store.listCubeLuts().size)
            assertNotNull(store.loadCubeLut(savedLut.fileName))

            val params = EditParams(exposure = 0.2f, contrast = 18, warmth = 10, sharpen = 24, grain = 12)
            val savedRecipe = store.saveRecipe(
                name = "Dusk Coast",
                params = params,
                beforeThumbBytes = byteArrayOf(1, 2, 3, 4),
                afterThumbBytes = byteArrayOf(5, 6, 7, 8),
                lutFileName = savedLut.fileName,
                lutTitle = savedLut.title,
                lutIntensity = 75
            )

            val loaded = store.loadRecipes()
            assertEquals(1, loaded.size)
            assertEquals("Dusk Coast", loaded[0].name)
            assertEquals(75, loaded[0].lutIntensity)
            assertEquals(savedLut.fileName, loaded[0].lutFileName)
            assertEquals(24, loaded[0].params.sharpen)
            assertEquals(12, loaded[0].params.grain)
            assertNotNull(loaded[0].beforeThumbPath)
            assertNotNull(loaded[0].afterThumbPath)

            assertTrue(store.deleteRecipe(savedRecipe.id))
            assertTrue(store.loadRecipes().isEmpty())
            assertTrue(store.deleteCubeLut(savedLut.fileName))
            assertTrue(store.listCubeLuts().isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
