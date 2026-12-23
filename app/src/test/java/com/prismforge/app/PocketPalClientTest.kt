package com.prismforge.app

import com.prismforge.app.data.PocketPalClient
import com.prismforge.app.model.EditParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketPalClientTest {

    private val client = PocketPalClient()

    @Test
    fun `allows strictly local loopback URLs`() {
        assertTrue(client.isLoopbackUrl("http://127.0.0.1:8080/v1"))
        assertTrue(client.isLoopbackUrl("http://localhost:8080/v1"))
        assertTrue(client.isLoopbackUrl("http://[::1]:8080/v1"))
        assertTrue(client.isLoopbackUrl("https://127.0.0.1:8443/v1"))
    }

    @Test
    fun `rejects non-loopback and non-http URLs`() {
        assertFalse(client.isLoopbackUrl("https://api.openai.com/v1"))
        assertFalse(client.isLoopbackUrl("http://192.168.1.20:8080/v1"))
        assertFalse(client.isLoopbackUrl("http://example.com/v1"))
        assertFalse(client.isLoopbackUrl("file:///127.0.0.1/v1"))
        assertFalse(client.isLoopbackUrl(""))
    }

    @Test
    fun `parses raw JSON and markdown fenced JSON with clamping`() {
        val raw = """
            ```json
            {"exposure": 0.45, "highlights": -20, "shadows": 135, "warmth": 18, "dehaze": 25, "denoise": -5}
            ```
        """.trimIndent()

        val parsed = client.parseEditParamsJson(raw, EditParams.Default)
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
        assertNull(client.parseEditParamsJson("Sorry, I cannot help with that.", EditParams.Default))
        assertNull(client.parseEditParamsJson("{not valid json}", EditParams.Default))
    }
}
