package com.prismforge.app

import com.prismforge.app.data.HistoryStore
import com.prismforge.app.data.PersistedPhotoRecord
import com.prismforge.app.model.EditParams
import com.prismforge.app.model.EditSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class HistoryStoreTest {

    @Test
    fun `persists and restores recent edits and deduplicates by uri`() {
        val tempDir = Files.createTempDirectory("prismforge_history_test").toFile()
        try {
            val store = HistoryStore(tempDir)
            val first = PersistedPhotoRecord(
                id = "photo_1",
                fileName = "IMG_0001.DNG",
                uriString = "content://media/picker/1",
                width = 4032,
                height = 3024,
                formatBadge = "DNG",
                exifSummary = "24mm • f/1.8 • ISO 100",
                lastEditedEpochMs = 1_700_000_000_000L,
                megapixels = 12.2f
            )
            val duplicate = first.copy(fileName = "IMG_0001_UPDATED.DNG", lastEditedEpochMs = 1_700_000_100_000L)

            store.upsertRecentPhoto(first)
            store.upsertRecentPhoto(duplicate)

            val loaded = store.loadRecentPhotos()
            assertEquals(1, loaded.size)
            assertEquals("IMG_0001_UPDATED.DNG", loaded.single().fileName)
            assertEquals("DNG", loaded.single().formatBadge)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `persists and restores full EditSnapshot stack with clamping`() {
        val tempDir = Files.createTempDirectory("prismforge_snaps_test").toFile()
        try {
            val store = HistoryStore(tempDir)
            val snaps = listOf(
                EditSnapshot(
                    id = "snap_2",
                    title = "AI Prompt: Sunset",
                    subtitle = "exposure +0.40",
                    timestamp = "14:25",
                    params = EditParams(exposure = 0.4f, shadows = 32, warmth = 18, dehaze = 20, denoise = 15)
                ),
                EditSnapshot(
                    id = "snap_1",
                    title = "Original",
                    subtitle = "unmodified source",
                    timestamp = "14:22",
                    params = EditParams.Default
                )
            )

            store.saveSnapshotStack("photo_1", snaps, activeSnapshotId = "snap_2")
            val loaded = store.loadSnapshotStack("photo_1")
            assertNotNull(loaded)
            assertEquals("snap_2", loaded!!.activeSnapshotId)
            assertEquals(2, loaded.snapshots.size)
            assertEquals(0.4f, loaded.snapshots[0].params.exposure, 0.0001f)
            assertEquals(32, loaded.snapshots[0].params.shadows)
            assertEquals(18, loaded.snapshots[0].params.warmth)

            store.removeRecentPhoto("photo_1")
            assertNull(store.loadSnapshotStack("photo_1"))
            assertTrue(store.loadRecentPhotos().isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
