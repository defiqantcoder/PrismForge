package com.prismforge.app.pipeline

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Immutable
import com.prismforge.app.model.EditParams
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Immutable parsed Adobe/Iridas `.cube` 3D Look-Up Table.
 * Pure Kotlin math so parsing and trilinear interpolation are directly JVM-unit-testable.
 */
@Immutable
data class CubeLut(
    val title: String,
    val size: Int,
    val domainMin: FloatArray = floatArrayOf(0f, 0f, 0f),
    val domainMax: FloatArray = floatArrayOf(1f, 1f, 1f),
    val data: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CubeLut) return false
        return title == other.title &&
            size == other.size &&
            domainMin.contentEquals(other.domainMin) &&
            domainMax.contentEquals(other.domainMax) &&
            data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + size
        result = 31 * result + domainMin.contentHashCode()
        result = 31 * result + domainMax.contentHashCode()
        result = 31 * result + data.contentHashCode()
        return result
    }

    /**
     * Evaluates the 3D LUT using trilinear interpolation for normalized RGB inputs in `[0f, 1f]`.
     * Writes `[r, g, b]` into [out] clamped to `[0f, 1f]`.
     */
    fun sampleTrilinear(r: Float, g: Float, b: Float, out: FloatArray) {
        val maxIdx = (size - 1).toFloat()
        val rn = ((r - domainMin[0]) / (domainMax[0] - domainMin[0]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f) * maxIdx
        val gn = ((g - domainMin[1]) / (domainMax[1] - domainMin[1]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f) * maxIdx
        val bn = ((b - domainMin[2]) / (domainMax[2] - domainMin[2]).coerceAtLeast(1e-5f)).coerceIn(0f, 1f) * maxIdx

        val r0 = floor(rn).toInt().coerceIn(0, size - 1)
        val g0 = floor(gn).toInt().coerceIn(0, size - 1)
        val b0 = floor(bn).toInt().coerceIn(0, size - 1)
        val r1 = (r0 + 1).coerceAtMost(size - 1)
        val g1 = (g0 + 1).coerceAtMost(size - 1)
        val b1 = (b0 + 1).coerceAtMost(size - 1)

        val fr = rn - r0
        val fg = gn - g0
        val fb = bn - b0

        val s2 = size * size
        val i000 = (b0 * s2 + g0 * size + r0) * 3
        val i100 = (b0 * s2 + g0 * size + r1) * 3
        val i010 = (b0 * s2 + g1 * size + r0) * 3
        val i110 = (b0 * s2 + g1 * size + r1) * 3
        val i001 = (b1 * s2 + g0 * size + r0) * 3
        val i101 = (b1 * s2 + g0 * size + r1) * 3
        val i011 = (b1 * s2 + g1 * size + r0) * 3
        val i111 = (b1 * s2 + g1 * size + r1) * 3

        for (c in 0..2) {
            val c00 = data[i000 + c] + (data[i100 + c] - data[i000 + c]) * fr
            val c10 = data[i010 + c] + (data[i110 + c] - data[i010 + c]) * fr
            val c01 = data[i001 + c] + (data[i101 + c] - data[i001 + c]) * fr
            val c11 = data[i011 + c] + (data[i111 + c] - data[i011 + c]) * fr
            val c0 = c00 + (c10 - c00) * fg
            val c1 = c01 + (c11 - c01) * fg
            out[c] = (c0 + (c1 - c0) * fb).coerceIn(0f, 1f)
        }
    }

    /**
     * Applies this 3D LUT to [source] blended with [intensityPercent] (`0..100`).
     * Always returns a new ARGB_8888 Bitmap when `intensityPercent > 0`.
     */
    fun applyToBitmap(source: Bitmap, intensityPercent: Int): Bitmap {
        val alpha = (intensityPercent / 100f).coerceIn(0f, 1f)
        if (alpha <= 0.001f) return source.copy(Bitmap.Config.ARGB_8888, false)

        val w = source.width
        val h = source.height
        val count = w * h
        val pixels = IntArray(count)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = FloatArray(3)
        val inv = 1f - alpha

        for (i in 0 until count) {
            val p = pixels[i]
            val r = ((p ushr 16) and 0xFF) / 255f
            val g = ((p ushr 8) and 0xFF) / 255f
            val b = (p and 0xFF) / 255f
            sampleTrilinear(r, g, b, out)

            val nr = ((r * inv + out[0] * alpha) * 255f).roundToInt().coerceIn(0, 255)
            val ng = ((g * inv + out[1] * alpha) * 255f).roundToInt().coerceIn(0, 255)
            val nb = ((b * inv + out[2] * alpha) * 255f).roundToInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    companion object {
        const val MIN_LUT_SIZE = 2
        const val MAX_LUT_SIZE = 65

        fun parseCube(rawText: String, fallbackTitle: String = "Imported LUT"): Result<CubeLut> = runCatching {
            var title = fallbackTitle
            var size = 0
            val domainMin = floatArrayOf(0f, 0f, 0f)
            val domainMax = floatArrayOf(1f, 1f, 1f)
            val values = ArrayList<Float>()

            rawText.lineSequence().forEach { rawLine ->
                val line = rawLine.substringBefore('#').trim()
                if (line.isEmpty()) return@forEach

                val upper = line.uppercase(Locale.US)
                when {
                    upper.startsWith("TITLE") -> {
                        val extracted = line.substring(5).trim().trim('"')
                        if (extracted.isNotEmpty()) title = extracted
                    }
                    upper.startsWith("LUT_3D_SIZE") -> {
                        val parts = line.split(Regex("\\s+"))
                        require(parts.size >= 2) { "Invalid LUT_3D_SIZE line: $line" }
                        size = parts[1].toInt()
                        require(size in MIN_LUT_SIZE..MAX_LUT_SIZE) {
                            "Unsupported LUT_3D_SIZE $size (must be $MIN_LUT_SIZE..$MAX_LUT_SIZE)."
                        }
                    }
                    upper.startsWith("LUT_1D_SIZE") -> {
                        error("1D .cube LUTs are not supported yet. Please import a 3D .cube LUT.")
                    }
                    upper.startsWith("DOMAIN_MIN") -> {
                        val parts = line.split(Regex("\\s+"))
                        if (parts.size >= 4) {
                            domainMin[0] = parts[1].toFloat()
                            domainMin[1] = parts[2].toFloat()
                            domainMin[2] = parts[3].toFloat()
                        }
                    }
                    upper.startsWith("DOMAIN_MAX") -> {
                        val parts = line.split(Regex("\\s+"))
                        if (parts.size >= 4) {
                            domainMax[0] = parts[1].toFloat()
                            domainMax[1] = parts[2].toFloat()
                            domainMax[2] = parts[3].toFloat()
                        }
                    }
                    else -> {
                        val parts = line.split(Regex("\\s+"))
                        if (parts.size >= 3) {
                            val r = parts[0].toFloatOrNull()
                            val g = parts[1].toFloatOrNull()
                            val b = parts[2].toFloatOrNull()
                            if (r != null && g != null && b != null) {
                                values.add(r)
                                values.add(g)
                                values.add(b)
                            }
                        }
                    }
                }
            }

            require(size in MIN_LUT_SIZE..MAX_LUT_SIZE) { "Missing LUT_3D_SIZE header in .cube file." }
            val expectedFloats = size * size * size * 3
            require(values.size == expectedFloats) {
                "Expected ${expectedFloats / 3} RGB triplets for ${size}x${size}x${size} LUT, got ${values.size / 3}."
            }
            CubeLut(
                title = title,
                size = size,
                domainMin = domainMin,
                domainMax = domainMax,
                data = values.toFloatArray()
            )
        }
    }
}

@Immutable
data class EditRecipe(
    val id: String,
    val name: String,
    val createdAtEpochMs: Long,
    val params: EditParams,
    val lutFileName: String? = null,
    val lutTitle: String? = null,
    val lutIntensity: Int = 100,
    val beforeThumbPath: String? = null,
    val afterThumbPath: String? = null
)

@Immutable
data class SavedLutInfo(
    val fileName: String,
    val title: String,
    val size: Int
)

/**
 * Atomic local recipe and `.cube` 3D LUT store under app-private `filesDir/recipes/`.
 * Zero cloud sync, zero LLM involvement.
 */
class LutRecipeStore(private val baseDir: File) {

    private val indexFile: File
        get() = File(baseDir, "recipes_index.json")

    private val lutsDir: File
        get() = File(baseDir, "luts")

    private val thumbsDir: File
        get() = File(baseDir, "thumbs")

    @Synchronized
    fun loadRecipes(): List<EditRecipe> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(indexFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val pObj = obj.optJSONObject("params") ?: JSONObject()
                    add(
                        EditRecipe(
                            id = obj.getString("id"),
                            name = obj.optString("name", "Untitled Recipe"),
                            createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                            params = jsonToEditParams(pObj),
                            lutFileName = obj.optString("lutFileName").takeIf { it.isNotBlank() },
                            lutTitle = obj.optString("lutTitle").takeIf { it.isNotBlank() },
                            lutIntensity = obj.optInt("lutIntensity", 100).coerceIn(0, 100),
                            beforeThumbPath = obj.optString("beforeThumbPath").takeIf { it.isNotBlank() },
                            afterThumbPath = obj.optString("afterThumbPath").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveRecipe(
        name: String,
        params: EditParams,
        beforeThumbBytes: ByteArray? = null,
        afterThumbBytes: ByteArray? = null,
        lutFileName: String? = null,
        lutTitle: String? = null,
        lutIntensity: Int = 100
    ): EditRecipe {
        baseDir.mkdirs()
        thumbsDir.mkdirs()
        val id = "recipe_${UUID.randomUUID().toString().take(8)}"
        val cleanName = name.trim().ifEmpty { "Recipe ${loadRecipes().size + 1}" }

        val beforePath = beforeThumbBytes?.let { bytes ->
            val file = File(thumbsDir, "${id}_before.jpg")
            writeBytesAtomically(file, bytes)
            file.absolutePath
        }
        val afterPath = afterThumbBytes?.let { bytes ->
            val file = File(thumbsDir, "${id}_after.jpg")
            writeBytesAtomically(file, bytes)
            file.absolutePath
        }

        val recipe = EditRecipe(
            id = id,
            name = cleanName,
            createdAtEpochMs = System.currentTimeMillis(),
            params = params.clamped(),
            lutFileName = lutFileName?.takeIf { it.isNotBlank() },
            lutTitle = lutTitle?.takeIf { it.isNotBlank() },
            lutIntensity = lutIntensity.coerceIn(0, 100),
            beforeThumbPath = beforePath,
            afterThumbPath = afterPath
        )

        val updated = (listOf(recipe) + loadRecipes()).take(MAX_RECIPES)
        writeIndex(updated)
        return recipe
    }

    @Synchronized
    fun deleteRecipe(recipeId: String): Boolean {
        val current = loadRecipes()
        val target = current.firstOrNull { it.id == recipeId } ?: return false
        target.beforeThumbPath?.let { runCatching { File(it).delete() } }
        target.afterThumbPath?.let { runCatching { File(it).delete() } }
        writeIndex(current.filterNot { it.id == recipeId })
        return true
    }

    @Synchronized
    fun saveCubeLut(displayName: String, rawText: String): Result<Pair<SavedLutInfo, CubeLut>> = runCatching {
        val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { "Imported LUT" }
        val parsed = CubeLut.parseCube(rawText, fallbackTitle).getOrThrow()
        lutsDir.mkdirs()
        val slug = parsed.title.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifEmpty { "lut" }
        val hash = sha256Short(rawText)
        val fileName = "${slug}_$hash.cube"
        val dest = File(lutsDir, fileName)
        writeBytesAtomically(dest, rawText.toByteArray(Charsets.UTF_8))
        SavedLutInfo(fileName = fileName, title = parsed.title, size = parsed.size) to parsed
    }

    @Synchronized
    fun loadCubeLut(fileName: String): CubeLut? {
        val safeName = File(fileName).name
        val file = File(lutsDir, safeName)
        if (!file.exists()) return null
        return runCatching {
            CubeLut.parseCube(file.readText(Charsets.UTF_8), safeName.substringBeforeLast('.')).getOrThrow()
        }.getOrNull()
    }

    @Synchronized
    fun listCubeLuts(): List<SavedLutInfo> {
        if (!lutsDir.exists()) return emptyList()
        return lutsDir.listFiles { f -> f.isFile && f.name.endsWith(".cube", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { file ->
                val lut = loadCubeLut(file.name) ?: return@mapNotNull null
                SavedLutInfo(fileName = file.name, title = lut.title, size = lut.size)
            }.orEmpty()
    }

    @Synchronized
    fun deleteCubeLut(fileName: String): Boolean {
        val safeName = File(fileName).name
        val file = File(lutsDir, safeName)
        return file.exists() && file.delete()
    }

    private fun writeIndex(recipes: List<EditRecipe>) {
        val array = JSONArray()
        recipes.forEach { r ->
            array.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("createdAtEpochMs", r.createdAtEpochMs)
                    put("params", editParamsToJson(r.params))
                    put("lutFileName", r.lutFileName ?: "")
                    put("lutTitle", r.lutTitle ?: "")
                    put("lutIntensity", r.lutIntensity)
                    put("beforeThumbPath", r.beforeThumbPath ?: "")
                    put("afterThumbPath", r.afterThumbPath ?: "")
                }
            )
        }
        writeBytesAtomically(indexFile, array.toString().toByteArray(Charsets.UTF_8))
    }

    private fun editParamsToJson(p: EditParams): JSONObject = JSONObject().apply {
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
    }

    private fun jsonToEditParams(obj: JSONObject): EditParams = EditParams(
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
        grain = obj.optInt("grain", 0)
    ).clamped()

    private fun writeBytesAtomically(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(4).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DIR_NAME = "recipes"
        private const val MAX_RECIPES = 40

        fun encodeThumbnailJpeg(bitmap: Bitmap, maxEdgePx: Int = 160): ByteArray? = runCatching {
            val longest = maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
            val scaled = if (longest > maxEdgePx) {
                val ratio = maxEdgePx.toFloat() / longest.toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    maxOf(1, (bitmap.width * ratio).toInt()),
                    maxOf(1, (bitmap.height * ratio).toInt()),
                    true
                )
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            if (scaled !== bitmap) scaled.recycle()
            out.toByteArray()
        }.getOrNull()

        fun decodeThumbBitmap(path: String?): Bitmap? {
            if (path.isNullOrBlank()) return null
            val file = File(path)
            if (!file.exists()) return null
            return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
    }
}
