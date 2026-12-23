package com.prismforge.app

import com.prismforge.app.data.HfTokenStore
import com.prismforge.app.data.HuggingFaceModelClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HuggingFaceModelClientTest {

    @Test
    fun `allowlist accepts HTTPS huggingface, hf, and amazonaws S3 presigned hosts`() {
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://huggingface.co/org/repo/resolve/main/model.onnx"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://cdn-lfs.huggingface.co/repos/abc/file.onnx"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://cdn-lfs-us-1.huggingface.co/repos/abc/file.tflite"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://hf.co/org/repo/resolve/main/model.tflite"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://cas-bridge.xethub.hf.co/xet/abc"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://transfer.xethub.hf.co/xet/xyz"))
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl("https://hf-lfs-prod.s3.us-east-1.amazonaws.com/bucket/model.onnx"))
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

    @Test
    fun `parseSearchResults extracts repos with download counts and gated flag`() {
        val client = HuggingFaceModelClient()
        val raw = """
            [
              {"id":"owner/realesrgan-onnx","author":"owner","downloads":42100,"likes":120,"gated":false},
              {"modelId":"org/gated-nafnet","downloads":500,"gated":"auto"}
            ]
        """.trimIndent()

        val repos = client.parseSearchResults(raw)
        assertEquals(2, repos.size)
        assertEquals("owner/realesrgan-onnx", repos[0].id)
        assertEquals("owner", repos[0].author)
        assertEquals(42100L, repos[0].downloads)
        assertFalse(repos[0].isGated)
        assertEquals("org/gated-nafnet", repos[1].id)
        assertEquals("org", repos[1].author)
        assertTrue(repos[1].isGated)
    }

    @Test
    fun `parseModelFiles filters only onnx and tflite and reads direct or lfs size`() {
        val client = HuggingFaceModelClient()
        val raw = """
            {
              "siblings": [
                {"rfilename":"README.md","size":1234},
                {"rfilename":"weights/model.onnx","size":16777216},
                {"rfilename":"zero_dce.tflite","lfs":{"size":12582912}},
                {"rfilename":"model.pt","size":99999}
              ]
            }
        """.trimIndent()

        val files = client.parseModelFiles(raw)
        assertEquals(2, files.size)
        assertEquals("weights/model.onnx", files[0].rfilename)
        assertEquals(16777216L, files[0].sizeBytes)
        assertEquals("zero_dce.tflite", files[1].rfilename)
        assertEquals(12582912L, files[1].sizeBytes)
    }

    @Test
    fun `buildResolveUrl constructs allowlisted direct download URL`() {
        val url = HuggingFaceModelClient.buildResolveUrl("owner/repo", "onnx/model_x2.onnx")
        assertEquals("https://huggingface.co/owner/repo/resolve/main/onnx/model_x2.onnx?download=true", url)
        assertTrue(HuggingFaceModelClient.isAllowedDownloadUrl(url))
    }
}
