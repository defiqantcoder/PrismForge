package com.prismforge.app

import com.prismforge.app.pipeline.LowLightDenoiseStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LowLightDenoiseTest {

    @Test
    fun `zeroDceCurve lifts midtones preserves endpoints and stays monotonic`() {
        assertEquals(0f, LowLightDenoiseStage.zeroDceCurve(0f, 0.5f), 0.0001f)
        assertEquals(1f, LowLightDenoiseStage.zeroDceCurve(1f, 0.5f), 0.0001f)

        val lifted = LowLightDenoiseStage.zeroDceCurve(0.2f, 0.45f, iterations = 4)
        assertTrue("Expected curve lift above 0.2, got $lifted", lifted > 0.2f)
        assertTrue(lifted < 1.0f)

        var prev = -1f
        for (i in 0..20) {
            val y = LowLightDenoiseStage.zeroDceCurve(i / 20f, 0.5f, iterations = 4)
            assertTrue("Curve must be monotonic at step $i ($y < $prev)", y >= prev)
            prev = y
        }
    }

    @Test
    fun `autoZeroDceAlpha only lifts dark scenes`() {
        assertEquals(0f, LowLightDenoiseStage.autoZeroDceAlpha(65f), 0.0001f)
        assertEquals(0f, LowLightDenoiseStage.autoZeroDceAlpha(50f), 0.0001f)
        assertTrue(LowLightDenoiseStage.autoZeroDceAlpha(15f) > 0.3f)
    }

    @Test
    fun `bilateral denoise smooths flat noise while preserving sharp edge`() {
        val w = 8
        val h = 8
        val src = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val base = if (x < 4) 40 else 220
                val noise = if ((x + y) % 2 == 0) 6 else -6
                val v = (base + noise).coerceIn(0, 255)
                src[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }

        val out = LowLightDenoiseStage.bilateralDenoisePixels(src, w, h, strength = 0.85f)

        // Flat noisy left interior should have smaller diff from 40 after denoise
        val inErr = abs((src[2 * w + 1] and 0xFF) - 40)
        val outErr = abs((out[2 * w + 1] and 0xFF) - 40)
        assertTrue("Expected noise reduced ($outErr < $inErr)", outErr < inErr)

        // Hard edge between x=3 (dark) and x=4 (bright) must remain crisp (> 140 apart)
        val leftEdge = out[3 * w + 3] and 0xFF
        val rightEdge = out[3 * w + 4] and 0xFF
        assertTrue("Edge contrast collapsed: $leftEdge vs $rightEdge", (rightEdge - leftEdge) > 140)
    }
}
