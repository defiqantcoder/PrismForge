package com.prismforge.app

import com.prismforge.app.model.ExportFormat
import com.prismforge.app.model.ExportSettings
import com.prismforge.app.model.PhotoMetadata
import com.prismforge.app.pipeline.ExportManager
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportManagerTest {

    private val sampleMeta = PhotoMetadata(width = 4032, height = 3024)

    @Test
    fun `higher quality estimates larger file size`() {
        val low = ExportManager.estimateFileSizeMb(sampleMeta, ExportSettings(ExportFormat.JPEG, quality = 60))
        val high = ExportManager.estimateFileSizeMb(sampleMeta, ExportSettings(ExportFormat.JPEG, quality = 95))
        assertTrue(high > low)
    }

    @Test
    fun `webp estimates smaller than jpeg at equal quality and png is largest`() {
        val webp = ExportManager.estimateFileSizeMb(sampleMeta, ExportSettings(ExportFormat.WEBP, quality = 90))
        val jpeg = ExportManager.estimateFileSizeMb(sampleMeta, ExportSettings(ExportFormat.JPEG, quality = 90))
        val png = ExportManager.estimateFileSizeMb(sampleMeta, ExportSettings(ExportFormat.PNG))
        assertTrue(webp < jpeg)
        assertTrue(png > jpeg)
    }
}
