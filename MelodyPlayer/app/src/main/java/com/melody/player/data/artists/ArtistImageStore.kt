package com.melody.player.data.artists

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * 艺术家图片的本地存储：**自定义图片 > 在线缓存 > 专辑封面兜底**（最后的兜底在界面层做）。
 *
 * 存储布局（`filesDir/artist-images/`，属于用户资产，不放在 cache 里被系统清掉）：
 * - `custom/<key>.jpg`：用户在艺术家详情页从相册选择的自定义图片（裁到最长边 1024px，JPEG 88）；
 * - `online/<key>.jpg`：在线获取的图片（QQ 音乐 / 网易云音乐）；
 * - `index.json`：在线条目的来源、时间与最近访问时间，以及检索失败的负缓存时间戳。
 *
 * `<key>` 是 [ArtistImageKey.forName] 生成的稳定键（按归一化艺术家名哈希），
 * 列表艺术家与「专辑艺术家」视图里的同一位艺术家因此共用同一张图片。
 *
 * 稳定性与在线封面一致：全局最多 [CONCURRENCY] 个并发请求、同一艺术家 in-flight 去重、
 * 失败写 7 天负缓存（网络异常不写，下次还能重试）、超过容量按最近访问时间淘汰。
 * 自定义图片不受负缓存影响，存在时直接返回且不会发起任何网络请求。
 */
object ArtistImageStore {

    private const val TAG = "ArtistImage"
    private const val DIR_NAME = "artist-images"
    private const val CUSTOM_DIR = "custom"
    private const val ONLINE_DIR = "online"
    private const val INDEX_NAME = "index.json"

    private const val MAX_BYTES = 32L * 1024 * 1024
    private const val MAX_ENTRIES = 300
    private const val CONCURRENCY = 2
    private const val MISS_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val INDEX_VERSION = 1

    /** 自定义图片最长边与压缩质量。 */
    private const val CUSTOM_MAX_PX = 1024
    private const val CUSTOM_JPEG_QUALITY = 88

    private val mutex = Mutex()
    private val gate = Semaphore(CONCURRENCY)
    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private class Entry(
        val source: String,
        var bytes: Long,
        var writtenAt: Long,
        var lastAccess: Long,
    )

    private var loaded = false
    private val entries = HashMap<String, Entry>()
    private val misses = HashMap<String, Long>()

    /** 单次获取的结果，语义与在线封面的同名枚举一致。 */
    enum class Result { HAVE_LOCAL, FETCHED, NO_MATCH, FAILED, BUSY }

    /** 艺术家名对应的稳定键。 */
    fun keyFor(artistName: String): String = ArtistImageKey.forName(artistName)

    // ------------------------------------------------------------------ 读取（不触发网络）

    /** 用户自定义图片文件；不存在或为空返回 null。 */
    fun customFile(context: Context, key: String): File? {
        if (key.isBlank()) return null
        return File(File(rootDir(context), CUSTOM_DIR), "$key.jpg")
            .takeIf { it.isFile && it.length() > 0L }
    }

    /** 在线缓存图片文件；不存在或为空返回 null。 */
    fun onlineFile(context: Context, key: String): File? {
        if (key.isBlank()) return null
        return File(File(rootDir(context), ONLINE_DIR), "$key.jpg")
            .takeIf { it.isFile && it.length() > 0L }
    }

    fun hasCustomImage(context: Context, key: String): Boolean = customFile(context, key) != null

    /**
     * 当前图片版本号，用于换掉 Coil 缓存 key：取自定义图 / 在线缓存文件修改时间的较大值；
     * 两者都没有时返回 0。写入新文件后修改时间变化，URL 也随之变化，不会一直显示旧图。
     */
    fun revision(context: Context, key: String): Long {
        val custom = customFile(context, key)?.lastModified() ?: 0L
        val online = onlineFile(context, key)?.lastModified() ?: 0L
        return maxOf(custom, online)
    }

    /** 供 ContentProvider 读取：自定义图优先，其次在线缓存；不触发网络。 */
    fun cachedBytes(context: Context, key: String): ByteArray? {
        readFile(customFile(context, key))?.let { return it }
        return readFile(onlineFile(context, key))
    }

    private fun readFile(file: File?): ByteArray? {
        if (file == null) return null
        return runCatching { file.readBytes() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    // ------------------------------------------------------------------ 在线获取

    /**
     * 确保这位艺术家有图：本地已有（自定义或在线缓存）直接返回；否则联网检索并落盘。
     *
     * @param force 忽略负缓存强制重试（本地已有图时仍直接返回）。
     */
    suspend fun ensure(context: Context, artistName: String, force: Boolean = false): Result {
        val appContext = context.applicationContext
        val key = keyFor(artistName)
        if (artistName.isBlank() || key.isBlank()) return Result.NO_MATCH

        // 1) 本地优先：自定义图或已缓存的在线图，零网络开销
        if (customFile(appContext, key) != null || onlineFile(appContext, key) != null) {
            return Result.HAVE_LOCAL
        }
        if (!ArtistImageMatcher.isSearchable(artistName)) return Result.NO_MATCH

        // 2) 负缓存：最近查过且没有结果，7 天内不再打扰接口
        if (!force && hasFreshMiss(appContext, key)) return Result.NO_MATCH

        // 3) 去重：同一艺术家只允许一个请求
        if (!inFlight.add(key)) return Result.BUSY

        return try {
            gate.withPermit {
                when (val lookup = ArtistImageClient.fetchImage(artistName)) {
                    is ArtistImageClient.LookupResult.Found -> {
                        if (saveOnline(appContext, key, lookup.image)) {
                            clearMiss(appContext, key)
                            Result.FETCHED
                        } else {
                            Result.FAILED
                        }
                    }

                    ArtistImageClient.LookupResult.NoMatch -> {
                        recordMiss(appContext, key)
                        Result.NO_MATCH
                    }

                    is ArtistImageClient.LookupResult.Failed -> Result.FAILED
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Exception) {
            Log.w(TAG, "ensure failed: ${throwable.javaClass.simpleName}: ${throwable.message}")
            Result.FAILED
        } finally {
            inFlight.remove(key)
        }
    }

    // ------------------------------------------------------------------ 自定义图片

    /**
     * 把用户从相册选中的图片保存为该艺术家的自定义图片。
     * 自动缩到最长边 [CUSTOM_MAX_PX] 并压成 JPEG；读取 / 解码 / 写入任何一步失败返回 false。
     */
    suspend fun setCustomImage(context: Context, artistName: String, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val key = keyFor(artistName)
            if (key.isBlank()) return@withContext false
            val bytes = runCatching { encodeCustomImage(appContext, uri) }.getOrNull()
                ?: return@withContext false
            runCatching {
                val dir = File(rootDir(appContext), CUSTOM_DIR).apply { if (!exists()) mkdirs() }
                val target = File(dir, "$key.jpg")
                val temp = File(dir, "$key.tmp")
                temp.writeBytes(bytes)
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    target.writeBytes(bytes)
                    temp.delete()
                }
                target.isFile && target.length() > 0L
            }.getOrDefault(false)
        }

    /** 移除自定义图片；之后会重新显示在线缓存（若存在）或回退到专辑封面。 */
    suspend fun clearCustomImage(context: Context, artistName: String): Boolean =
        withContext(Dispatchers.IO) {
            val key = keyFor(artistName)
            val file = customFile(context.applicationContext, key) ?: return@withContext true
            runCatching { file.delete() }.getOrDefault(false)
        }

    /** 解码相册图片并缩放 / 压缩成 JPEG 字节；失败返回 null。 */
    private fun encodeCustomImage(context: Context, uri: Uri): ByteArray? {
        val resolver = context.contentResolver

        // 先只读尺寸，算好 inSampleSize，避免直接解码超大原图导致内存峰值
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= CUSTOM_MAX_PX) sample *= 2

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOptions)
        } ?: return null

        val bitmap = try {
            val longestDecoded = maxOf(decoded.width, decoded.height)
            if (longestDecoded <= CUSTOM_MAX_PX) {
                decoded
            } else {
                val scale = CUSTOM_MAX_PX.toFloat() / longestDecoded
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            }
        } catch (throwable: Exception) {
            decoded.recycle()
            return null
        }

        val out = ByteArrayOutputStream()
        val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, CUSTOM_JPEG_QUALITY, out)
        bitmap.recycle()
        return out.toByteArray().takeIf { ok && it.isNotEmpty() }
    }

    // ------------------------------------------------------------------ 落盘 / 索引

    private suspend fun saveOnline(
        context: Context,
        key: String,
        image: ArtistImageClient.FetchedArtistImage,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(rootDir(context), ONLINE_DIR).apply { if (!exists()) mkdirs() }
            val target = File(dir, "$key.jpg")
            val temp = File(dir, "$key.tmp")
            temp.writeBytes(image.bytes)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                target.writeBytes(image.bytes)
                temp.delete()
            }
            if (!target.isFile || target.length() <= 0L) error("write failed")
            mutex.withLock {
                ensureLoaded(context)
                val now = System.currentTimeMillis()
                entries[key] = Entry(
                    source = image.hit.source,
                    bytes = image.bytes.size.toLong(),
                    writtenAt = now,
                    lastAccess = now,
                )
                trimLocked(context)
                persistLocked(context)
            }
            true
        }.getOrElse {
            Log.w(TAG, "save artist image failed: ${it.javaClass.simpleName}")
            false
        }
    }

    /** 超过容量 / 条目数时按最近访问时间淘汰，同时删掉图片文件。 */
    private fun trimLocked(context: Context) {
        if (entries.size <= MAX_ENTRIES && entries.values.sumOf { it.bytes } <= MAX_BYTES) return
        val ordered = entries.entries.sortedBy { it.value.lastAccess }
        var total = entries.values.sumOf { it.bytes }
        var count = entries.size
        for ((key, entry) in ordered) {
            if (count <= MAX_ENTRIES && total <= MAX_BYTES) break
            entries.remove(key)
            total -= entry.bytes
            count--
            runCatching { File(File(rootDir(context), ONLINE_DIR), "$key.jpg").delete() }
        }
    }

    private fun rootDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun indexFile(context: Context): File = File(rootDir(context), INDEX_NAME)

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val file = indexFile(context)
        if (!file.isFile) return
        runCatching {
            val root = JSONObject(file.readText())
            if (root.optInt("version", 1) < INDEX_VERSION) return@runCatching
            root.optJSONObject("entries")?.let { obj ->
                obj.keys().forEach { key ->
                    val item = obj.optJSONObject(key) ?: return@forEach
                    entries[key] = Entry(
                        source = item.optString("source"),
                        bytes = item.optLong("bytes", 0L),
                        writtenAt = item.optLong("writtenAt", 0L),
                        lastAccess = item.optLong("lastAccess", 0L),
                    )
                }
            }
            root.optJSONObject("misses")?.let { obj ->
                obj.keys().forEach { key ->
                    misses[key] = obj.optLong(key, 0L)
                }
            }
        }.onFailure { Log.w(TAG, "artist image index broken, rebuilding") }
    }

    private fun persistLocked(context: Context) {
        runCatching {
            val root = JSONObject()
            val entryObj = JSONObject()
            entries.forEach { (key, e) ->
                entryObj.put(
                    key,
                    JSONObject()
                        .put("source", e.source)
                        .put("bytes", e.bytes)
                        .put("writtenAt", e.writtenAt)
                        .put("lastAccess", e.lastAccess),
                )
            }
            val missObj = JSONObject()
            misses.forEach { (key, ts) -> missObj.put(key, ts) }
            root.put("version", INDEX_VERSION).put("entries", entryObj).put("misses", missObj)
            indexFile(context).writeText(root.toString())
        }.onFailure { Log.w(TAG, "persist artist image index failed: ${it.javaClass.simpleName}") }
    }

    private suspend fun hasFreshMiss(context: Context, key: String): Boolean =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                ensureLoaded(context)
                val ts = misses[key] ?: return@withLock false
                System.currentTimeMillis() - ts < MISS_TTL_MS
            }
        }

    private suspend fun recordMiss(context: Context, key: String) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                ensureLoaded(context)
                misses[key] = System.currentTimeMillis()
                persistLocked(context)
            }
        }
    }

    private suspend fun clearMiss(context: Context, key: String) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (misses.remove(key) != null) persistLocked(context)
            }
        }
    }
}
