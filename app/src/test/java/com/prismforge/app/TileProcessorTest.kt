package com.prismforge.app

import com.prismforge.app.pipeline.TileProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TileProcessorTest {

    @Test
    fun `computes full coverage for 4032x5040 photo without gaps`() {
        val width = 4032
        val height = 5040
        val tiles = TileProcessor.computeTiles(width, height, tileSize = 512, overlap = 32)

        assertTrue(tiles.isNotEmpty())
        assertTrue(tiles.all { it.left >= 0 && it.top >= 0 })
        assertTrue(tiles.all { it.right <= width && it.bottom <= height })

        // Last column touches right edge; last row touches bottom edge
        assertEquals(width, tiles.maxOf { it.right })
        assertEquals(height, tiles.maxOf { it.bottom })

        // Adjacent horizontal tiles overlap by 32px
        val firstRow = tiles.filter { it.row == 0 }
        for (i in 0 until firstRow.lastIndex) {
            assertEquals(32, firstRow[i].right - firstRow[i + 1].left)
        }
    }

    @Test
    fun `image smaller than tile produces single tile`() {
        val tiles = TileProcessor.computeTiles(320, 240, tileSize = 512, overlap = 32)
        assertEquals(1, tiles.size)
        val tile = tiles.single()
        assertEquals(0, tile.left)
        assertEquals(0, tile.top)
        assertEquals(320, tile.width)
        assertEquals(240, tile.height)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects invalid overlap`() {
        TileProcessor.computeTiles(1000, 1000, tileSize = 256, overlap = 256)
    }
}
