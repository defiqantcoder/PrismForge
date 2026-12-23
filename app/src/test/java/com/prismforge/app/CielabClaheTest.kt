package com.prismforge.app

import com.prismforge.app.pipeline.LabColorMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CielabClaheTest {

    @Test
    fun `srgb to lab and back preserves reference colors within 1 channel step`() {
        val samples = listOf(
            intArrayOf(0, 0, 0),
            intArrayOf(255, 255, 255),
            intArrayOf(128, 128, 128),
            intArrayOf(200, 120, 80),
            intArrayOf(40, 110, 190),
            intArrayOf(124, 58, 237)
        )
        val lab = FloatArray(3)
        val outRgb = IntArray(3)

        samples.forEach { rgb ->
            LabColorMath.rgbToLab(rgb[0], rgb[1], rgb[2], lab)
            LabColorMath.labToRgbArray(lab[0], lab[1], lab[2], outRgb)
            assertTrue("R mismatch for ${rgb.toList()}: ${outRgb[0]}", abs(rgb[0] - outRgb[0]) <= 1)
            assertTrue("G mismatch for ${rgb.toList()}: ${outRgb[1]}", abs(rgb[1] - outRgb[1]) <= 1)
            assertTrue("B mismatch for ${rgb.toList()}: ${outRgb[2]}", abs(rgb[2] - outRgb[2]) <= 1)
        }
    }

    @Test
    fun `clahe increases contrast on dark low-dynamic-range gradient`() {
        val w = 32
        val h = 32
        val lInput = FloatArray(w * h) { idx ->
            val x = idx % w
            12f + (x / (w - 1f)) * 18f // compressed shadows in [12..30]
        }

        val lOutput = LabColorMath.applyClaheLChannel(
            lChannel = lInput,
            width = w,
            height = h,
            tilesX = 4,
            tilesY = 4,
            clipLimitFactor = 2.0f
        )

        val inRange = (lInput.maxOrNull()!! - lInput.minOrNull()!!)
        val outRange = (lOutput.maxOrNull()!! - lOutput.minOrNull()!!)
        assertTrue("Expected CLAHE range ($outRange) > input range ($inRange)", outRange > inRange)
        assertTrue(lOutput.all { it in 0f..100f })
    }

    @Test
    fun `skin safe vibrance attenuates boost on skin tone hue compared to cool neutral`() {
        // Warm skin-tone hue (a* > 0, b* > 0, hue ~45°)
        val skinScale = LabColorMath.skinSafeVibranceScale(aStar = 14f, bStar = 14f, vibranceAmount = 0.8f)
        // Cool low-sat teal of identical chroma
        val tealScale = LabColorMath.skinSafeVibranceScale(aStar = -14f, bStar = -14f, vibranceAmount = 0.8f)

        assertTrue("Expected teal ($tealScale) to receive stronger vibrance than skin ($skinScale)", tealScale > skinScale)
        assertTrue("Skin tone boost should remain gentle (< 1.25x), was $skinScale", skinScale < 1.25f)
        assertEquals(1.0f, LabColorMath.skinSafeVibranceScale(14f, 14f, 0f), 0.0001f)
    }
}
