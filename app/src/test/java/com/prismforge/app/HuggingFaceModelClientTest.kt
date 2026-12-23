package com.prismforge.app

import com.prismforge.app.data.HfTokenStore
import com.prismforge.app.data.HuggingFaceModelClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HuggingFaceModelClientTest {

    @Test
    fun `allowlist accepts HTTPS huggingface and known CDN hosts`() {
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://huggingface.co/org/repo/resolve/main/model.onnx"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://cdn-lfs.huggingface.co/repos/abc/file.onnx"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://cdn-lfs-us-1.huggingface.co/repos/abc/file.tflite"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://hf.co/org/repo/resolve/main/model.tflite"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://cas-bridge.xethub.hf.co/xet/abc"))
    }

    @Test
    fun `allowlist rejects HTTP and arbitrary or lookalike domains`() {
        assertFalse(HuggingFaceModelClient.isAllowedDownloadUrl("http://huggingface.co/org/repo/resolve/main/model.onnx"))
        assertFalse(HuggingFaceModelClient.isAllowedDownloadUrl("https://evil.com/model.onnx"))
        assertFalse(HuggingFaceModelClient.isAllowedDownloadUrl("https://huggingface.co.evil.com/model.onnx"))
        assertFalse(HuggingFaceModelClient.isAllowedDownloadUrl("file:///sdcard/model.onnx"))
        assertFalse(HuggingFaceModelClient.isAllowedDownloadUrl(""))
    }

    @Test
    fun `maskToken never leaks middle characters`() {
        val secret = "hf_AbCdEfGhIjKlMnOpQrStUvWx1234"
        val masked = HfTokenStore.maskToken(secret)
        assertTrue(masked.startsWith("hf_"))
        assertTrue(masked.endsWith("1234"))
        assertFalse(masked.contains("AbCdEf"))
        assertFalse(masked.contains("MnOpQr"))
        assertEquals("hf_•••••1234", masked)

        assertEquals("•••••", HfTokenStore.maskToken("hf_12"))
        assertEquals("", HfTokenStore.maskToken("   "))
    }

    @Test
    fun `parseUsername extracts account name from whoami json`() {
        val client = HuggingFaceModelClient()
        assertEquals("prism_user", client.parseUsername("""{"name":"prism_user","type":"user"}"""))
    }
}
