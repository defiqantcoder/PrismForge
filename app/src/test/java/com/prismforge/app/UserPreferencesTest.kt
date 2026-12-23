package com.prismforge.app

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.prismforge.app.data.UserPreferences
import com.prismforge.app.data.UserPreferencesRepository
import com.prismforge.app.model.ExportFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UserPreferencesTest {

    @Test
    fun `persists and reads back all user preferences with privacy-safe defaults`() = runBlocking {
        val tempDir = Files.createTempDirectory("prismforge_prefs_test").toFile()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempDir, "test.preferences_pb") }
            )
            val repo = UserPreferencesRepository(dataStore)

            val defaults = repo.preferencesFlow.first()
            assertEquals(UserPreferences.DEFAULT_ENDPOINT, defaults.pocketPalEndpointUrl)
            assertTrue(defaults.gpuAccelerationEnabled)
            assertTrue(defaults.tiledInferenceEnabled)
            assertTrue(defaults.stripExifByDefault)
            assertTrue(defaults.keepSrgbByDefault)
            assertEquals(ExportFormat.JPEG, defaults.lastExportFormat)
            assertEquals(95, defaults.lastExportQuality)
            assertFalse(defaults.previewUnfoldedLayout)

            repo.setPocketPalEndpointUrl("http://localhost:9000/v1")
            repo.setGpuAccelerationEnabled(false)
            repo.setTiledInferenceEnabled(false)
            repo.setStripExifByDefault(false)
            repo.setKeepSrgbByDefault(false)
            repo.setLastExportFormat(ExportFormat.WEBP)
            repo.setLastExportQuality(82)
            repo.setPreviewUnfoldedLayout(true)

            val updated = repo.preferencesFlow.first()
            assertEquals("http://localhost:9000/v1", updated.pocketPalEndpointUrl)
            assertFalse(updated.gpuAccelerationEnabled)
            assertFalse(updated.tiledInferenceEnabled)
            assertFalse(updated.stripExifByDefault)
            assertFalse(updated.keepSrgbByDefault)
            assertEquals(ExportFormat.WEBP, updated.lastExportFormat)
            assertEquals(82, updated.lastExportQuality)
            assertTrue(updated.previewUnfoldedLayout)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `parseExportFormat falls back safely to JPEG`() {
        assertEquals(ExportFormat.PNG, UserPreferencesRepository.parseExportFormat("png"))
        assertEquals(ExportFormat.WEBP, UserPreferencesRepository.parseExportFormat("WEBP"))
        assertEquals(ExportFormat.JPEG, UserPreferencesRepository.parseExportFormat("UNKNOWN"))
    }
}
