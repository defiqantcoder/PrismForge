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
        assertEquals(4, models.size)
        assertEquals(models.size, models.map { it.id }.toSet().size)
        assertTrue(models.all { it.fileName.endsWith(".onnx") || it.fileName.endsWith(".tflite") })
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
    fun `recommendedModels catalog contains all 7 verified entries with descriptions and valid URLs`() {
        val validSlotIds = LocalModelRegistry.supportedModels.map { it.id }.toSet()
        val catalog = LocalModelRegistry.recommendedModels
        assertEquals(7, catalog.size)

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
    }

    @Test
    fun `formats file size cleanly in megabytes`() {
        assertEquals("12.5 MB", LocalModelRegistry.formatFileSize((12.5 * 1024 * 1024).toLong()))
    }
}
