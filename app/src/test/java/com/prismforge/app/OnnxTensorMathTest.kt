package com.prismforge.app

import com.prismforge.app.pipeline.OnnxTensorMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class OnnxTensorMathTest {

    @Test
    fun `argb to nchw float and back preserves pixels accurately`() {
        val w = 2
        val h = 2
        val pixels = intArrayOf(
            (0xFF shl 24) or (255 shl 16) or (0 shl 8) or 0,       // Red
            (0xFF shl 24) or (0 shl 16) or (128 shl 8) or 255,     // Teal-Blue
            (0xFF shl 24) or (124 shl 16) or (58 shl 8) or 237,    // PrismForge Violet
            (0xFF shl 24) or (20 shl 16) or (20 shl 8) or 20       // Dark gray
        )

        val nchw = OnnxTensorMath.argbToNchwFloat(pixels, w, h)
        assertEquals(3 * 4, nchw.size)
        // Verify planar NCHW layout: first pixel R=1, G=0, B=0
        assertEquals(1.0f, nchw[0], 0.0001f)
        assertEquals(0.0f, nchw[4], 0.0001f)
        assertEquals(0.0f, nchw[8], 0.0001f)

        val restored = OnnxTensorMath.nchwFloatToArgb(nchw, w, h)
        for (i in pixels.indices) {
            assertTrue(abs(((pixels[i] ushr 16) and 0xFF) - ((restored[i] ushr 16) and 0xFF)) <= 1)
            assertTrue(abs(((pixels[i] ushr 8) and 0xFF) - ((restored[i] ushr 8) and 0xFF)) <= 1)
            assertTrue(abs((pixels[i] and 0xFF) - (restored[i] and 0xFF)) <= 1)
        }
    }

    @Test
    fun `nchw float to argb clamps out of range values`() {
        val tensor = floatArrayOf(-0.5f, 1.8f, 0.5f) // 1x1 pixel
        val pixels = OnnxTensorMath.nchwFloatToArgb(tensor, 1, 1)
        assertEquals(0, (pixels[0] ushr 16) and 0xFF)
        assertEquals(255, (pixels[0] ushr 8) and 0xFF)
        assertEquals(128, pixels[0] and 0xFF)
    }

    @Test
    fun `ieee 754 fp16 round trip preserves pixel values accurately`() {
        val samples = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f, 124f / 255f, 58f / 255f, 237f / 255f)
        for (v in samples) {
            val h = OnnxTensorMath.floatToHalf(v)
            val back = OnnxTensorMath.halfToFloat(h)
            assertTrue("FP16 mismatch for $v -> $back", abs(v - back) < 0.002f)
        }

        val pixels = intArrayOf(
            (0xFF shl 24) or (255 shl 16) or (0 shl 8) or 0,
            (0xFF shl 24) or (124 shl 16) or (58 shl 8) or 237
        )
        val halfTensor = OnnxTensorMath.argbToNchwHalf(pixels, 2, 1)
        val restored = OnnxTensorMath.nchwHalfToArgb(halfTensor, 2, 1)
        for (i in pixels.indices) {
            assertTrue(abs(((pixels[i] ushr 16) and 0xFF) - ((restored[i] ushr 16) and 0xFF)) <= 1)
            assertTrue(abs(((pixels[i] ushr 8) and 0xFF) - ((restored[i] ushr 8) and 0xFF)) <= 1)
            assertTrue(abs((pixels[i] and 0xFF) - (restored[i] and 0xFF)) <= 1)
        }
    }

    @Test
    fun `padReplicateEdgePixels extends border pixels cleanly`() {
        val src = intArrayOf(1, 2, 3, 4) // 2x2
        val padded = OnnxTensorMath.padReplicateEdgePixels(src, 2, 2, 4, 3)
        assertEquals(12, padded.size)
        // Row 0: 1, 2, 2, 2
        assertEquals(1, padded[0])
        assertEquals(2, padded[1])
        assertEquals(2, padded[2])
        assertEquals(2, padded[3])
        // Row 1: 3, 4, 4, 4
        assertEquals(3, padded[4])
        assertEquals(4, padded[5])
        assertEquals(4, padded[6])
        assertEquals(4, padded[7])
        // Row 2 (replicated row 1): 3, 4, 4, 4
        assertEquals(3, padded[8])
        assertEquals(4, padded[9])
        assertEquals(4, padded[10])
        assertEquals(4, padded[11])
    }
}
