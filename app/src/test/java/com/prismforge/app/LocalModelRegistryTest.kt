package com.prismforge.app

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
    fun `formats file size cleanly in megabytes`() {
        assertEquals("12.5 MB", LocalModelRegistry.formatFileSize((12.5 * 1024 * 1024).toLong()))
    }
}
