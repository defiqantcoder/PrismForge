package com.prismforge.app.data

import android.net.Uri
import com.prismforge.app.model.EditParams
import com.prismforge.app.model.EditSnapshot
import com.prismforge.app.model.GalleryPhoto
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class PersistedPhotoRecord(
    val id: String,
    val fileName: String,
    val uriString: String,
    val width: Int,
    val height: Int,
    val formatBadge: String,
    val exifSummary: String,
    val lastEditedEpochMs: Long,
    val megapixels: Float
)

data class PersistedSnapshotStack(
    val activeSnapshotId: String?,
    val snapshots: List<EditSnapshot>
)

/**
 * Lightweight, atomic JSON persistence for recent edits and per-photo EditParams snapshot stacks.
 * Stores all data strictly under app-private `filesDir/history/` with zero cloud sync.
 *
 * Pure JVM File + org.json implementation so read/write roundtrips are directly unit-testable.
 */
class HistoryStore(private val baseDir: File) {

    private val recentFile: File
        get() = File(baseDir, "recent_edits.json")

    private fun snapshotsFileFor(photoId: String): File {
        val safeKey = sha256Short(photoId)
        return File(baseDir, "snapshots_$safeKey.json")
    }

    @Synchronized
    fun loadRecentPhotos(): List<PersistedPhotoRecord> {
        if (!recentFile.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(recentFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        PersistedPhotoRecord(
                            id = obj.getString("id"),
                            fileName = obj.getString("fileName"),
                            uriString = obj.getString("uriString"),
                            width = obj.optInt("width", 4032),
                            height = obj.optInt("height", 3024),
                            formatBadge = obj.optString("formatBadge", "JPG"),
                            exifSummary = obj.optString("exifSummary", "On-Device"),
                            lastEditedEpochMs = obj.optLong("lastEditedEpochMs", 0L),
                            megapixels = obj.optDouble("megapixels", 12.0).toFloat()
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveRecentPhotos(records: List<PersistedPhotoRecord>) {
        baseDir.mkdirs()
        val array = JSONArray()
        records.take(MAX_RECENT_ITEMS).forEach { r ->
            array.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("fileName", r.fileName)
                    put("uriString", r.uriString)
                    put("width", r.width)
                    put("height", r.height)
                    put("formatBadge", r.formatBadge)
                    put("exifSummary", r.exifSummary)
                    put("lastEditedEpochMs", r.lastEditedEpochMs)
                    put("megapixels", r.megapixels.toDouble())
                }
            )
        }
        writeAtomically(recentFile, array.toString())
    }

    @Synchronized
    fun upsertRecentPhoto(record: PersistedPhotoRecord) {
        val current = loadRecentPhotos().filterNot { it.id == record.id || it.uriString == record.uriString }
        saveRecentPhotos(listOf(record) + current)
    }

    @Synchronized
    fun removeRecentPhoto(photoId: String) {
        val remaining = loadRecentPhotos().filterNot { it.id == photoId }
        saveRecentPhotos(remaining)
        runCatching { snapshotsFileFor(photoId).delete() }
    }

    @Synchronized
    fun saveSnapshotStack(
        photoId: String,
        snapshots: List<EditSnapshot>,
        activeSnapshotId: String?
    ) {
        baseDir.mkdirs()
        val array = JSONArray()
        snapshots.take(MAX_SNAPSHOTS_PER_PHOTO).forEach { snap ->
            array.put(
                JSONObject().apply {
                    put("id", snap.id)
                    put("title", snap.title)
                    put("subtitle", snap.subtitle)
                    put("timestamp", snap.timestamp)
                    put("params", encodeEditParams(snap.params))
                }
            )
        }
        val root = JSONObject().apply {
            if (activeSnapshotId != null) put("activeSnapshotId", activeSnapshotId)
            put("snapshots", array)
        }
        writeAtomically(snapshotsFileFor(photoId), root.toString())
    }

    @Synchronized
    fun loadSnapshotStack(photoId: String): PersistedSnapshotStack? {
        val file = snapshotsFileFor(photoId)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val activeId = if (root.has("activeSnapshotId")) root.optString("activeSnapshotId").ifBlank { null } else null
            val array = root.optJSONArray("snapshots") ?: JSONArray()
            val list = buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val params = decodeEditParams(obj.getJSONObject("params"))
                    add(
                        EditSnapshot(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            subtitle = obj.getString("subtitle"),
                            timestamp = obj.getString("timestamp"),
                            params = params
                        )
                    )
                }
            }
            if (list.isEmpty()) null else PersistedSnapshotStack(activeId, list)
        }.getOrNull()
    }

    fun toGalleryPhoto(record: PersistedPhotoRecord, sortOrder: Int): GalleryPhoto {
        val mpLabel = if (record.megapixels >= 1f) {
            String.format(java.util.Locale.US, "%.1fMP", record.megapixels)
        } else {
            "${record.width}×${record.height}"
        }
        return GalleryPhoto(
            id = record.id,
            fileName = record.fileName,
            formatBadge = record.formatBadge,
            resolutionLabel = mpLabel,
            relativeDate = formatRelativeTime(record.lastEditedEpochMs),
            megapixels = record.megapixels,
            sortOrder = sortOrder,
            width = record.width,
            height = record.height,
            exifSummary = record.exifSummary,
            sampleDrawableRes = null,
            uri = runCatching { Uri.parse(record.uriString) }.getOrNull()
        )
    }

    private fun writeAtomically(target: File, content: String) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }

    private fun encodeEditParams(p: EditParams): JSONObject = JSONObject().apply {
        put("exposure", p.exposure.toDouble())
        put("highlights", p.highlights)
        put("shadows", p.shadows)
        put("contrast", p.contrast)
        put("clarity", p.clarity)
        put("warmth", p.warmth)
        put("dehaze", p.dehaze)
        put("denoise", p.denoise)
        put("enhancementStrength", p.enhancementStrength)
        put("tint", p.tint)
        put("vibrance", p.vibrance)
        put("saturation", p.saturation)
        put("sharpen", p.sharpen)
        put("vignette", p.vignette)
        put("grain", p.grain)
        put("chromaticAberration", p.chromaticAberration)
        put("distortion", p.distortion)
    }

    private fun decodeEditParams(obj: JSONObject): EditParams = EditParams(
        exposure = obj.optDouble("exposure", 0.0).toFloat(),
        highlights = obj.optInt("highlights", 0),
        shadows = obj.optInt("shadows", 0),
        contrast = obj.optInt("contrast", 0),
        clarity = obj.optInt("clarity", 0),
        warmth = obj.optInt("warmth", 0),
        dehaze = obj.optInt("dehaze", 0),
        denoise = obj.optInt("denoise", 0),
        enhancementStrength = obj.optInt("enhancementStrength", 0),
        tint = obj.optInt("tint", 0),
        vibrance = obj.optInt("vibrance", 0),
        saturation = obj.optInt("saturation", 0),
        sharpen = obj.optInt("sharpen", 0),
        vignette = obj.optInt("vignette", 0),
        grain = obj.optInt("grain", 0),
        chromaticAberration = obj.optInt("chromaticAberration", 0),
        distortion = obj.optInt("distortion", 0)
    ).clamped()

    private fun formatRelativeTime(epochMs: Long): String {
        if (epochMs <= 0L) return "Recent"
        val deltaMinutes = ((System.currentTimeMillis() - epochMs) / 60_000L).coerceAtLeast(0L)
        return when {
            deltaMinutes < 2 -> "Just now"
            deltaMinutes < 60 -> "${deltaMinutes}m ago"
            deltaMinutes < 24 * 60 -> "${deltaMinutes / 60}h ago"
            deltaMinutes < 7 * 24 * 60 -> "${deltaMinutes / (24 * 60)}d ago"
            else -> "${deltaMinutes / (7 * 24 * 60)}w ago"
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DIR_NAME = "history"
        const val MAX_RECENT_ITEMS = 40
        const val MAX_SNAPSHOTS_PER_PHOTO = 25
    }
}
