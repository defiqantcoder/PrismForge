package com.prismforge.app

import com.prismforge.app.data.EditParamsJsonParser
import com.prismforge.app.model.EditParams
import com.prismforge.app.pipeline.LocalPromptHeuristics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditParamsJsonParserTest {

    @Test
    fun `parses raw JSON and markdown fenced JSON with clamping`() {
        val raw = """
            ```json
            {"exposure": 0.45, "highlights": -20, "shadows": 135, "warmth": 18, "dehaze": 25, "denoise": -5}
            ```
        """.trimIndent()

        val parsed = EditParamsJsonParser.parseEditParamsJson(raw, EditParams.Default)
        assertNotNull(parsed)
        assertEquals(0.45f, parsed!!.exposure, 0.0001f)
        assertEquals(-20, parsed.highlights)
        assertEquals(100, parsed.shadows)
        assertEquals(18, parsed.warmth)
        assertEquals(25, parsed.dehaze)
        assertEquals(0, parsed.denoise)
    }

    @Test
    fun `returns null for invalid JSON response`() {
        assertNull(EditParamsJsonParser.parseEditParamsJson("Sorry, I cannot help with that.", EditParams.Default))
        assertNull(EditParamsJsonParser.parseEditParamsJson("{not valid json}", EditParams.Default))
    }

    @Test
    fun `paramsToJson round trips cleanly`() {
        val json = EditParamsJsonParser.paramsToJson(EditParams.AutoEnhancePreset)
        val parsed = EditParamsJsonParser.parseEditParamsJson(json, EditParams.Default)
        assertNotNull(parsed)
        assertEquals(EditParams.AutoEnhancePreset.exposure, parsed!!.exposure, 0.001f)
        assertEquals(EditParams.AutoEnhancePreset.contrast, parsed.contrast)
        assertEquals(EditParams.AutoEnhancePreset.dehaze, parsed.dehaze)
        assertEquals(EditParams.AutoEnhancePreset.enhancementStrength, parsed.enhancementStrength)
    }

    @Test
    fun `system prompt includes restrained text-only few-shot examples`() {
        val prompt = EditParamsJsonParser.SYSTEM_PROMPT.lowercase()
        assertTrue(prompt.contains("low-light"))
        assertTrue(prompt.contains("haze"))
        assertTrue(prompt.contains("portrait"))
        assertTrue(EditParamsJsonParser.parseEditParamsJson(
            """{"exposure": 0.25, "highlights": -16, "shadows": 18, "contrast": 14, "clarity": 8, "warmth": 4, "dehaze": 10, "denoise": 22, "enhancementStrength": 45}""",
            EditParams.Default
        ) != null)
    }
}

class LocalPromptHeuristicsTest {

    @Test
    fun `interprets warm sunset and shadow recovery prompt`() {
        val result = LocalPromptHeuristics.interpret(
            "Bring out golden sunset colors and lift foreground shadows",
            EditParams.Default
        )
        assertTrue(result.warmth > 0)
        assertTrue(result.shadows > 0)
        assertTrue(result.highlights < 0)
        assertTrue(result.clarity > 0)
    }

    @Test
    fun `interprets reset and monochrome prompts`() {
        val reset = LocalPromptHeuristics.interpret("reset to original", EditParams.AutoEnhancePreset)
        assertEquals(EditParams.Default, reset)

        val bw = LocalPromptHeuristics.interpret("classic black and white portrait", EditParams.Default)
        assertEquals(-100, bw.saturation)
        assertTrue(bw.contrast > 0)
    }
}
