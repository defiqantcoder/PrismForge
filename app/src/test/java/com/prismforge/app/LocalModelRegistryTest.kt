package com.prismforge.app

import com.prismforge.app.data.HuggingFaceModelClient
import com.prismforge.app.pipeline.LocalModelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelRegistryTest {

    @Test
    fun `supported models declare unique ids and valid extensions`() {
        val models = LocalModelRegistry.supportedModels
        assertEquals(5, models.size)
        assertEquals(models.size, models.map { it.id }.toSet().size)
        assertTrue(
            models.all {
                it.fileName.endsWith(".onnx") ||
                    it.fileName.endsWith(".tflite") ||
                    it.fileName.endsWith(".litertlm")
            }
        )
    }

    @Test
    fun `recommended verified models map to valid allowlisted Hugging Face URLs`() {
        val byId = LocalModelRegistry.supportedModels.associateBy { it.id }

        assertEquals("mlboydaisuke/zero-dce-litert", byId["zero_dce"]?.recommendedRepoId)
        assertEquals("zerodce_512.tflite", byId["zero_dce"]?.recommendedFileName)

        assertEquals("kurzemnieks/nafnet-gopro-onnx", byId["nafnet"]?.recommendedRepoId)
        assertEquals("nafnet_gopro_width64.onnx", byId["nafnet"]?.recommendedFileName)

        assertEquals("Heliosoph/realesrgan-onnx", byId["realesrgan_fast"]?.recommendedRepoId)
        assertEquals("realesr-general-x4v3.onnx", byId["realesrgan_fast"]?.recommendedFileName)

        assertEquals("othytenk/realesrgan-x4plus", byId["realesrgan_v4"]?.recommendedRepoId)
        assertEquals("realesrgan_x4plus_fp16.onnx", byId["realesrgan_v4"]?.recommendedFileName)

        LocalModelRegistry.supportedModels.forEach { spec ->
            val url = HuggingFaceModelClient.buildResolveUrl(spec.recommendedRepoId, spec.recommendedFileName)
            assertTrue("Expected allowlisted HF URL for ${spec.id}: $url", HuggingFaceModelClient.isAllowedDownloadUrl(url))
        }
    }

    @Test
    fun `recommendedModels catalog contains all 9 verified entries with descriptions and valid URLs`() {
        val validSlotIds = LocalModelRegistry.supportedModels.map { it.id }.toSet()
        val catalog = LocalModelRegistry.recommendedModels
        assertEquals(9, catalog.size)

        catalog.forEach { item ->
            assertTrue("Unknown slot ${item.targetSlotId}", item.targetSlotId in validSlotIds)
            assertTrue("Missing description for ${item.displayName}", item.description.isNotBlank())
            assertTrue("Missing tileHint for ${item.displayName}", item.tileHint.isNotBlank())
            assertTrue("URL rejected by allowlist: ${item.downloadUrl}", HuggingFaceModelClient.isAllowedDownloadUrl(item.downloadUrl))
            assertEquals(
                item.downloadUrl,
                HuggingFaceModelClient.buildResolveUrl(item.repoId, item.fileName)
            )
        }

        val llmEntries = catalog.filter { it.targetSlotId == "prompt_llm" }
        assertEquals(2, llmEntries.size)
        assertTrue(llmEntries.all { !it.isGated && it.fileName.endsWith(".litertlm") })
    }

    @Test
    fun `formats file size cleanly in megabytes`() {
        assertEquals("12.5 MB", LocalModelRegistry.formatFileSize((12.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `validateModelHeader rejects tiny files html stubs and bad tflite magic`() {
        val tempDir = java.nio.file.Files.createTempDirectory("pf_model_verify_test").toFile()
        try {
            // Tiny file (< 100 KB)
            val tiny = java.io.File(tempDir, "tiny.onnx").apply { writeBytes(ByteArray(1024)) }
            assertTrue(LocalModelRegistry.validateModelHeader(tiny, "realesrgan_fast_x2.onnx") != null)

            // HTML payload >= 100 KB
            val html = java.io.File(tempDir, "page.onnx").apply {
                val content = "<!DOCTYPE html><html>login</html>".toByteArray()
                val padded = ByteArray(120 * 1024)
                System.arraycopy(content, 0, padded, 0, content.size)
                writeBytes(padded)
            }
            assertTrue(LocalModelRegistry.validateModelHeader(html, "realesrgan_fast_x2.onnx") != null)

            // Bad TFLite magic bytes
            val badTflite = java.io.File(tempDir, "bad.tflite").apply { writeBytes(ByteArray(120 * 1024)) }
            assertTrue(LocalModelRegistry.validateModelHeader(badTflite, "zero_dce.tflite") != null)

            // Valid TFLite header (bytes 4..7 == "TFL3") >= 100 KB
            val goodTflite = java.io.File(tempDir, "good.tflite").apply {
                val bytes = ByteArray(120 * 1024)
                "TFL3".toByteArray(Charsets.US_ASCII).copyInto(bytes, 4)
                writeBytes(bytes)
            }
            assertEquals(null, LocalModelRegistry.validateModelHeader(goodTflite, "zero_dce.tflite"))

            // Compact valid TFLite header (20 KB >= 16 KB minimum, e.g., zerodce_512.tflite)
            val compactTflite = java.io.File(tempDir, "compact.tflite").apply {
                val bytes = ByteArray(20 * 1024)
                "TFL3".toByteArray(Charsets.US_ASCII).copyInto(bytes, 4)
                writeBytes(bytes)
            }
            assertEquals(null, LocalModelRegistry.validateModelHeader(compactTflite, "zero_dce.tflite"))

            // Too-small TFLite file (10 KB < 16 KB minimum)
            val tooSmallTflite = java.io.File(tempDir, "small.tflite").apply {
                val bytes = ByteArray(10 * 1024)
                "TFL3".toByteArray(Charsets.US_ASCII).copyInto(bytes, 4)
                writeBytes(bytes)
            }
            assertTrue(LocalModelRegistry.validateModelHeader(tooSmallTflite, "zero_dce.tflite") != null)

            // Too-small .litertlm file (1 MB < 10 MB minimum)
            val tooSmallLlm = java.io.File(tempDir, "tiny.litertlm").apply {
                writeBytes(ByteArray(1 * 1024 * 1024))
            }
            assertTrue(LocalModelRegistry.validateModelHeader(tooSmallLlm, "prompt_llm.litertlm") != null)

            // HTML error page disguised as .litertlm (>= 10 MB)
            val htmlLlm = java.io.File(tempDir, "html.litertlm").apply {
                val bytes = ByteArray(10 * 1024 * 1024 + 64)
                "<!DOCTYPE html><html>error</html>".toByteArray().copyInto(bytes, 0)
                writeBytes(bytes)
            }
            assertTrue(LocalModelRegistry.validateModelHeader(htmlLlm, "prompt_llm.litertlm") != null)

            // Binary .litertlm file >= 10 MB passes validation
            val validLlm = java.io.File(tempDir, "valid.litertlm").apply {
                val bytes = ByteArray(10 * 1024 * 1024 + 64)
                bytes[0] = 'L'.code.toByte()
                bytes[1] = 'I'.code.toByte()
                writeBytes(bytes)
            }
            assertEquals(null, LocalModelRegistry.validateModelHeader(validLlm, "prompt_llm.litertlm"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `models manifest saves loads and removes entries cleanly`() {
        val tempDir = java.nio.file.Files.createTempDirectory("pf_manifest_test").toFile()
        try {
            val entry = com.prismforge.app.pipeline.ModelManifestEntry(
                slotId = "realesrgan_fast",
                repoId = "Heliosoph/realesrgan-onnx",
                fileName = "realesrgan_fast_x2.onnx",
                bytesDownloaded = 4_900_000L,
                sha256Prefix = "a1b2c3d4",
                downloadedAtEpochMs = 1_700_000_000_000L
            )
            LocalModelRegistry.saveManifestEntry(tempDir, entry)
            val loaded = LocalModelRegistry.loadManifest(tempDir)
            assertEquals("a1b2c3d4", loaded["realesrgan_fast"]?.sha256Prefix)
            assertEquals("Heliosoph/realesrgan-onnx", loaded["realesrgan_fast"]?.repoId)

            LocalModelRegistry.removeManifestEntry(tempDir, "realesrgan_fast")
            assertTrue(LocalModelRegistry.loadManifest(tempDir).isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
