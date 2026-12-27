package com.prismforge.app

import com.prismforge.app.model.EditParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditParamsTest {

    @Test
    fun `default params report unmodified`() {
        assertTrue(EditParams.Default.isDefault)
        assertEquals("unmodified source", EditParams.Default.summaryLine())
    }

    @Test
    fun `clamped enforces architecture bounds`() {
        val outOfRange = EditParams(
            exposure = 5.5f,
            highlights = -180,
            shadows = 250,
            contrast = 120,
            clarity = -101,
            warmth = 300,
            dehaze = -10,
            denoise = 150,
            enhancementStrength = 200
        ).clamped()

        assertEquals(2.0f, outOfRange.exposure, 0.0001f)
        assertEquals(-100, outOfRange.highlights)
        assertEquals(100, outOfRange.shadows)
        assertEquals(100, outOfRange.contrast)
        assertEquals(-100, outOfRange.clarity)
        assertEquals(100, outOfRange.warmth)
        assertEquals(0, outOfRange.dehaze)
        assertEquals(100, outOfRange.denoise)
        assertEquals(100, outOfRange.enhancementStrength)
    }

    @Test
    fun `auto enhance preset is within valid range`() {
        val preset = EditParams.AutoEnhancePreset
        assertFalse(preset.isDefault)
        assertEquals(preset, preset.clamped())
        assertEquals("+0.12", EditParams.formatEv(preset.exposure))
        assertEquals("-18", EditParams.formatSigned(preset.highlights))
        assertEquals("+14", EditParams.formatSigned(preset.shadows))
        assertEquals(16, preset.contrast)
        assertEquals(55, preset.enhancementStrength)
    }

    @Test
    fun `compact readout matches expected format`() {
        val params = EditParams(exposure = -0.5f, shadows = 12)
        assertEquals("-0.50 EV • SH +12", params.compactReadout())
    }

    @Test
    fun `startup auto enhance starts at 75 percent`() {
        val startup = EditParams.StartupAutoEnhance
        assertEquals(75, EditParams.STARTUP_AUTO_ENHANCE_STRENGTH)
        assertEquals(75, startup.enhancementStrength)
        assertEquals(startup, startup.clamped())
        assertTrue(startup.shadows > EditParams.AutoEnhancePreset.shadows)
        assertTrue(startup.dehaze > EditParams.AutoEnhancePreset.dehaze)
    }

    @Test
    fun `applyAutoEnhanceStrength zero clears auto enhance fields`() {
        val cleared = EditParams.StartupAutoEnhance.applyAutoEnhanceStrength(0)
        assertEquals(0, cleared.enhancementStrength)
        assertEquals(0f, cleared.exposure, 0.0001f)
        assertEquals(0, cleared.shadows)
        assertEquals(0, cleared.highlights)
        assertEquals(0, cleared.dehaze)
        assertEquals(0, cleared.denoise)
    }
}
