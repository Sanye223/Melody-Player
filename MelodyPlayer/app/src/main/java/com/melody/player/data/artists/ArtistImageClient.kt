package com.melody.player.data.artists

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/**
 * 在线艺术家图片检索。
 *
 * 只使用国内网络可直接访问的公开接口（与歌词 / 封面模块同源，无需登录、无需密钥）：
 *
 * 1. **QQ 音乐**：联想搜索 `smartbox_new.fcg` 的 `data.singer.itemlist[]`（含 `mid` 与 `pic`），
 *    把图片放大到 500×500 后下载。华语 / 日韩命中率最高。
 * 2. **网易云音乐**：`/api/search/get/`（`type=100` 艺术家搜索）返回 `result.artists[].picUrl`
 *    与 `alias[]`，带 `param=500y500` 下载。补 QQ 音乐没有的欧美与独立音乐人。
 *
 * 与上游 RetroMusicPlayer 的 Deezer 方案不同：Deezer 在国内不可达，这里改成上面两个国内源。
 * 匹配规则见 [ArtistImageMatcher]：只接受本名或别名完全一致，绝不按包含关系乱配图；
 * 没有合格候选 / 下载失败时静默降级到专辑封面，不影响播放与界面。
 */
object ArtistImageClient {

    private const val TAG = "ArtistImage"

    private const val QQ_SEARCH_URL = "https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg"
    private const val NCM_SEARCH_URL = "https://interface.music.163.com/api/search/get/"

    const val SOURCE_QQ = "QQ音乐"
    const val SOURCE_NCM = "网易云音乐"

    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 6_000

    /** 小于这个体积视为占位图 / 错误页。 */
    private const val MIN_IMAGE_BYTES = 2 * 1024

    /** 单张艺术家图最大接受体积。 */
    private const val MAX_IMAGE_BYTES = 8 * 1024 * 1024

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    /** 检索结果：把「确实没有」和「这次没连上」分开，二者的缓存策略不同。 */
    sealed interface LookupResult {
        data class Found(val image: FetchedArtistImage) : LookupResult
        data object NoMatch : LookupResult
        data class Failed(val reason: String) : LookupResult
    }

    data class FetchedArtistImage(val bytes: ByteArray, val hit: ArtistImageHit)

    /** 搜索产物：候选列表 + 本次是否发生过网络 / 解析错误。 */
    private data class Outcome(val hits: List<ArtistImageHit>, val failed: Boolean)

    /**
     * 依次询问 QQ 音乐 → 网易云音乐，返回最可信且已通过体积 / 魔数校验的图片字节。
     * 全部失败时返回 [LookupResult.NoMatch] 或 [LookupResult.Failed]，不会抛异常
     * （协程取消照常抛出）。
     */
    suspend fun fetchImage(artistName: String): LookupResult = withContext(Dispatchers.IO) {
        if (!ArtistImageMatcher.isSearchable(artistName)) return@withContext LookupResult.NoMatch

        var anyFailed = false

        val qq = searchQq(artistName)
        if (qq.failed) anyFailed = true
        val qqBest = ArtistImageMatcher.pickBest(artistName, qq.hits)
        if (qqBest != null) {
            val bytes = download(qqBest.url)
            if (bytes != null) {
                Log.i(TAG, "artist image ok: ${qqBest.source} score=${qqBest.score} ${qqBest.name}")
                return@withContext LookupResult.Found(FetchedArtistImage(bytes, qqBest))
            }
            anyFailed = true
        }

        val ncm = searchNcm(artistName)
        if (ncm.failed) anyFailed = true
        val ncmBest = ArtistImageMatcher.pickBest(artistName, ncm.hits)
        if (ncmBest != null) {
            val bytes = download(ncmBest.url)
            if (bytes != null) {
                Log.i(TAG, "artist image ok: ${ncmBest.source} score=${ncmBest.score} ${ncmBest.name}")
                return@withContext LookupResult.Found(FetchedArtistImage(bytes, ncmBest))
            }
            anyFailed = true
        }

        if (anyFailed) {
            Log.i(TAG, "artist image fetch failed for $artistName")
            LookupResult.Failed("fetch failed")
        } else {
            Log.i(TAG, "no artist image candidate for $artistName")
            LookupResult.NoMatch
        }
    }

    // ------------------------------------------------------------------ QQ 音乐

    private fun searchQq(rawArtist: String): Outcome = try {
        val keyword = ArtistImageMatcher.searchName(rawArtist)
        if (keyword.isBlank()) {
            Outcome(emptyList(), failed = false)
        } else {
            val url = "$QQ_SEARCH_URL?key=${encode(keyword)}&format=json&g_tk=5381"
            val body = httpGetText(
                url,
                mapOf("Referer" to "https://y.qq.com/", "Origin" to "https://y.qq.com"),
            )
            val hits = parseQqSingers(body)
            if (hits == null) Outcome(emptyList(), failed = true) else Outcome(hits, failed = false)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (throwable: Exception) {
        Log.w(TAG, "qq artist search failed: ${throwable.javaClass.simpleName}: ${throwable.message}")
        Outcome(emptyList(), failed = true)
    }

    /**
     * 解析 QQ 音乐联想搜索的歌手列表 `data.singer.itemlist[]`。
     * 返回 null 表示响应不是可识别的 QQ 结果（code 非 0 或非法 JSON）。
     */
    internal fun parseQqSingers(body: String): List<ArtistImageHit>? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (root.optInt("code", -1) != 0) return null
        val list = root.optJSONObject("data")
            ?.optJSONObject("singer")
            ?.optJSONArray("itemlist")
            ?: return emptyList()
        val out = ArrayList<ArtistImageHit>(list.length())
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            if (name.isEmpty()) continue
            val url = ArtistImageUrls.qqPicUrl(
                pic = item.optString("pic"),
                mid = item.optString("mid"),
            ) ?: continue
            out += ArtistImageHit(name = name, url = url, source = SOURCE_QQ)
        }
        return out
    }

    // ------------------------------------------------------------------ 网易云音乐

    private fun searchNcm(rawArtist: String): Outcome = try {
        val keyword = ArtistImageMatcher.searchName(rawArtist)
        if (keyword.isBlank()) {
            Outcome(emptyList(), failed = false)
        } else {
            val body = httpPostForm(
                url = NCM_SEARCH_URL,
                form = "s=${encode(keyword)}&type=100&limit=10&offset=0",
                headers = mapOf(
                    "Referer" to "https://music.163.com/",
                    "Origin" to "https://music.163.com",
                    "Accept" to "application/json, text/plain, */*",
                ),
            )
            val hits = parseNcmArtists(body)
            if (hits == null) Outcome(emptyList(), failed = true) else Outcome(hits, failed = false)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (throwable: Exception) {
        Log.w(TAG, "ncm artist search failed: ${throwable.javaClass.simpleName}: ${throwable.message}")
        Outcome(emptyList(), failed = true)
    }

    /**
     * 解析网易云艺术家搜索 `result.artists[]`。
     * 返回 null 表示响应不可识别（非法 JSON / code 非 200）。
     */
    internal fun parseNcmArtists(body: String): List<ArtistImageHit>? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (root.optInt("code", 200) != 200) return null
        val artists = root.optJSONObject("result")?.optJSONArray("artists") ?: return emptyList()
        val out = ArrayList<ArtistImageHit>(artists.length())
        for (i in 0 until artists.length()) {
            val item = artists.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            if (name.isEmpty()) continue
            val rawPic = item.optString("picUrl").ifBlank { item.optString("img1v1Url") }
            val url = ArtistImageUrls.ncmPicUrl(rawPic) ?: continue
            val aliases = item.optJSONArray("alias")?.let { aliasArray ->
                (0 until aliasArray.length()).mapNotNull { index ->
                    aliasArray.optString(index).takeIf { it.isNotBlank() }
                }
            }.orEmpty()
            out += ArtistImageHit(name = name, url = url, source = SOURCE_NCM, aliases = aliases)
        }
        return out
    }

    // ------------------------------------------------------------------ HTTP

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun open(url: String, headers: Map<String, String>): HttpURLConnection =
        (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("User-Agent", UA)
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }

    private fun httpGetText(url: String, headers: Map<String, String>): String {
        var connection: HttpURLConnection? = null
        try {
            connection = open(url, headers)
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun httpPostForm(url: String, form: String, headers: Map<String, String>): String {
        var connection: HttpURLConnection? = null
        try {
            connection = open(url, headers).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            connection.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    /**
     * 下载并校验：HTTP 2xx、content-type 是图片或缺失、体积在
     * [MIN_IMAGE_BYTES]~[MAX_IMAGE_BYTES] 之间、且 JPEG / PNG / WebP 魔数匹配。
     * 任何一步不满足返回 null，绝不把占位图 / 错误页当艺术家图片缓存。
     */
    private fun download(url: String): ByteArray? {
        var connection: HttpURLConnection? = null
        try {
            connection = open(
                url,
                mapOf("Accept" to "image/jpeg,image/png,image/webp,image/*;q=0.8"),
            )
            val code = connection.responseCode
            if (code !in 200..299) {
                Log.i(TAG, "artist image HTTP $code: $url")
                return null
            }
            val type = connection.contentType.orEmpty()
            if (type.isNotBlank() && !type.startsWith("image/")) {
                Log.i(TAG, "artist image not an image ($type): $url")
                return null
            }
            val bytes = connection.inputStream.use { input ->
                val buffer = ByteArrayOutputStream(64 * 1024)
                val chunk = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) return@use null
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: return null
            if (!looksLikeImage(bytes)) {
                Log.i(TAG, "artist image rejected (${bytes.size}B): $url")
                return null
            }
            return bytes
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Exception) {
            Log.w(TAG, "artist image download failed: ${throwable.javaClass.simpleName}")
            return null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    /** JPEG(FFD8FF) / PNG(89504E47) / WebP(RIFF....WEBP) 魔数 + 最小体积。 */
    internal fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < MIN_IMAGE_BYTES) return false
        val jpeg = bytes.size > 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        if (jpeg) return true
        val png = bytes.size > 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        if (png) return true
        val webp = bytes.size > 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte()
        return webp
    }
}
