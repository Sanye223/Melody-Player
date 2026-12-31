package com.melody.player.data.lyrics

import com.melody.player.data.model.Lyrics
import com.melody.player.data.model.LyricsQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 酷狗 KRC 逐字歌词数据源。
 *
 * 流程：
 * 1. 用 [AmllMatcher.buildQueries] 生成最多 4 个搜索词，依次请求酷狗搜索接口
 *    `songsearch.kugou.com/song_search_v2`；
 * 2. 把搜索结果转成 [NcmSearchSong]（`id = 列表下标 + 1`），用 [AmllMatcher.match] 严格匹配；
 * 3. 对命中的曲目请求 `krcs.kugou.com/search` 取 `id` / `accesskey` 候选，
 *    再请求 `lyrics.kugou.com/download` 下载 `fmt=krc`；
 * 4. 只有 `contenttype == 0`（加密 KRC）才尝试 [KrcCrypto.decodeBase64ToText] +
 *    [KrcParser.parse]，且必须解析出真实逐字时间（`lyrics.hasWordTiming`）才算命中。
 *    `contenttype == 1`（明文 LRC）/ `2`（纯文本）没有逐字时间，跳过。
 *
 * 全程不生成、不均分伪造逐字；网络异常区分 `isNetwork`，协程取消照常重抛。
 */
object KugouKrcClient : WordLyricClient {

    const val LABEL = "酷狗 KRC"

    private const val SEARCH_URL = "https://songsearch.kugou.com/song_search_v2"
    private const val KRCS_SEARCH_URL = "https://krcs.kugou.com/search"
    private const val DOWNLOAD_URL = "https://lyrics.kugou.com/download"
    private const val REFERER = "https://www.kugou.com/"

    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val TOTAL_BUDGET_MS = 16_000L

    private const val MAX_KEYWORDS = 4
    private const val MAX_CANDIDATES = 6

    private val HEADERS = mapOf("Referer" to REFERER)

    /** 酷狗搜索返回的一首歌（已去掉无关字段，保留匹配与取词需要的全部信息）。 */
    internal data class KugouSong(
        /** 匹配用的唯一 id：搜索列表（过滤后）的下标 + 1。 */
        val searchId: Long,
        val name: String,
        val singers: String,
        val album: String,
        val durationSec: Int,
        val fileHash: String,
    ) {
        /** 转成 [AmllMatcher] 使用的候选结构。 */
        fun toNcmSong(): NcmSearchSong = NcmSearchSong(
            id = searchId,
            name = name,
            artists = AmllMatcher.splitArtists(singers),
            album = album,
            durationMs = durationSec * 1000L,
        )
    }

    /** krcs 搜索返回的歌词候选（取第一个 id / accesskey 都非空的）。 */
    internal data class KrcCandidate(val id: String, val accessKey: String)

    private sealed interface KrcFetch {
        data class Ok(val rawText: String, val lyrics: Lyrics) : KrcFetch
        data object NotFound : KrcFetch
        data class Network(val message: String, val isNetwork: Boolean) : KrcFetch
    }

    // ---------------------------------------------------------------- 自动取词

    override suspend fun fetch(query: LyricsQuery): WordLyricFetchResult {
        if (query.title.isBlank() || query.durationMs <= 0L) return WordLyricFetchResult.NotFound
        return try {
            val outcome = withTimeoutOrNull(TOTAL_BUDGET_MS) { fetchWithinBudget(query) }
            outcome ?: WordLyricFetchResult.Failed("酷狗 KRC 请求超时", isNetwork = true)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: LyricsException) {
            WordLyricFetchResult.Failed(
                message = exception.message ?: "网络请求失败，请检查网络后重试",
                isNetwork = exception.isNetwork,
            )
        } catch (throwable: Exception) {
            WordLyricFetchResult.Failed(
                message = "酷狗 KRC 请求失败：${throwable.javaClass.simpleName}",
                isNetwork = false,
            )
        }
    }

    private suspend fun fetchWithinBudget(query: LyricsQuery): WordLyricFetchResult {
        val keywords = AmllMatcher.buildQueries(query.title, query.artist, MAX_KEYWORDS)
        var searchSuccesses = 0
        var searchNetworkError: KrcFetch.Network? = null
        var krcNetworkError: KrcFetch.Network? = null

        for (keyword in keywords) {
            val songs = try {
                withContext(Dispatchers.IO) { search(keyword) }
            } catch (exception: LyricsException) {
                if (searchNetworkError == null) {
                    searchNetworkError = KrcFetch.Network(
                        message = exception.message ?: "网络请求失败，请检查网络后重试",
                        isNetwork = exception.isNetwork,
                    )
                }
                continue
            }
            searchSuccesses++
            if (songs.isEmpty()) continue
            val match = AmllMatcher.match(query, songs.map { it.toNcmSong() }) ?: continue
            val song = songs.firstOrNull { it.searchId == match.song.id } ?: continue
            when (val result = withContext(Dispatchers.IO) { fetchKrc(song) }) {
                is KrcFetch.Ok -> return WordLyricFetchResult.Found(
                    WordLyricHit(
                        lyrics = result.lyrics,
                        provider = LABEL,
                        matched = describeMatched(song),
                        rawText = result.rawText,
                    ),
                )
                is KrcFetch.NotFound -> Unit
                is KrcFetch.Network -> if (krcNetworkError == null) krcNetworkError = result
            }
        }

        val krcError = krcNetworkError
        if (krcError != null) {
            return WordLyricFetchResult.Failed(krcError.message, isNetwork = krcError.isNetwork)
        }
        val searchError = searchNetworkError
        if (searchSuccesses == 0 && searchError != null) {
            return WordLyricFetchResult.Failed(searchError.message, isNetwork = searchError.isNetwork)
        }
        return WordLyricFetchResult.NotFound
    }

    // ---------------------------------------------------------------- 手动搜索

    override suspend fun searchCandidates(query: LyricsQuery): List<WordLyricCandidate> {
        if (query.title.isBlank() && query.artist.isBlank()) return emptyList()
        return try {
            withTimeoutOrNull(TOTAL_BUDGET_MS) { searchCandidatesWithinBudget(query) } ?: emptyList()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            emptyList()
        }
    }

    private suspend fun searchCandidatesWithinBudget(query: LyricsQuery): List<WordLyricCandidate> {
        val keywords = AmllMatcher.buildQueries(query.title, query.artist, MAX_KEYWORDS)
        val pool = LinkedHashMap<String, KugouSong>()
        for (keyword in keywords) {
            val songs = try {
                withContext(Dispatchers.IO) { search(keyword) }
            } catch (exception: LyricsException) {
                continue
            }
            for (song in songs) {
                if (pool.size >= MAX_CANDIDATES) break
                pool.putIfAbsent(song.fileHash, song)
            }
            if (pool.size >= MAX_CANDIDATES) break
        }
        val songs = pool.values.take(MAX_CANDIDATES)
        if (songs.isEmpty()) return emptyList()
        // 并行获取每个候选的 KRC；单条失败 / 不是逐字直接跳过。
        return coroutineScope {
            songs.map { song ->
                async(Dispatchers.IO) {
                    try {
                        when (val result = fetchKrc(song)) {
                            is KrcFetch.Ok -> WordLyricCandidate(
                                id = "kugou-krc:${song.fileHash}",
                                provider = LABEL,
                                title = song.name,
                                artist = song.singers,
                                album = song.album.takeIf { it.isNotBlank() },
                                durationSec = song.durationSec,
                                text = result.rawText,
                                lyrics = result.lyrics,
                            )
                            is KrcFetch.NotFound, is KrcFetch.Network -> null
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    // ---------------------------------------------------------------- 网络访问

    private fun search(keyword: String): List<KugouSong> =
        parseSearchSongs(httpGet(buildSearchUrl(keyword)))

    /** 单个曲目取 KRC：krcs 搜索 → 下载 → 解密 → 解析；只有带逐字时间才算成功。 */
    private fun fetchKrc(song: KugouSong): KrcFetch {
        val candidate = try {
            parseFirstCandidate(httpGet(buildKrcSearchUrl(song)))
        } catch (exception: LyricsException) {
            return KrcFetch.Network(
                message = exception.message ?: "网络请求失败，请检查网络后重试",
                isNetwork = exception.isNetwork,
            )
        } ?: return KrcFetch.NotFound

        val downloadJson = try {
            httpGet(buildDownloadUrl(candidate))
        } catch (exception: LyricsException) {
            return KrcFetch.Network(
                message = exception.message ?: "网络请求失败，请检查网络后重试",
                isNetwork = exception.isNetwork,
            )
        }
        val base64 = parseKrcDownload(downloadJson) ?: return KrcFetch.NotFound
        val rawText = KrcCrypto.decodeBase64ToText(base64) ?: return KrcFetch.NotFound
        val lyrics = KrcParser.parse(rawText) ?: return KrcFetch.NotFound
        if (!lyrics.hasWordTiming) return KrcFetch.NotFound
        return KrcFetch.Ok(rawText = rawText, lyrics = lyrics)
    }

    private fun httpGet(url: String): String = LyricsHttp.get(
        url = url,
        headers = HEADERS,
        connectTimeoutMs = CONNECT_TIMEOUT_MS,
        readTimeoutMs = READ_TIMEOUT_MS,
    )

    private fun describeMatched(song: KugouSong): String = buildString {
        append(song.name)
        if (song.singers.isNotBlank()) append(" - ").append(song.singers)
    }

    // ---------------------------------------------------------------- 纯解析逻辑（可离线单测）

    internal fun buildSearchUrl(keyword: String): String {
        val encoded = URLEncoder.encode(keyword, "UTF-8").replace("+", "%20")
        return "$SEARCH_URL?callback=&keyword=$encoded&page=1&pagesize=10&userid=-1&clientver=" +
            "&platform=WebFilter&filter=2&iscorrection=1&privilege_filter=0"
    }

    internal fun buildKrcSearchUrl(song: KugouSong): String =
        "$KRCS_SEARCH_URL?ver=1&man=yes&client=mobi&keyword=&duration=${song.durationSec}&hash=${song.fileHash}"

    internal fun buildDownloadUrl(candidate: KrcCandidate): String =
        "$DOWNLOAD_URL?ver=1&client=pc&id=${candidate.id}&accesskey=${candidate.accessKey}&fmt=krc&charset=utf8"

    /**
     * 解析 `songsearch.kugou.com/song_search_v2` 的返回。
     *
     * `FileName` 形如 `CoCo李玟、周杰伦 - 刀马旦`；`SongName` / `SingerName` 缺失时从
     * `FileName` 按 `歌手 - 歌名` 拆。`FileHash` 为空时退回 `HQFileHash`。
     */
    internal fun parseSearchSongs(json: String): List<KugouSong> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        if (readLong(root, "status") != 1L) return emptyList()
        val lists = root.optJSONObject("data")?.optJSONArray("lists") ?: return emptyList()
        val out = ArrayList<KugouSong>(lists.length())
        for (index in 0 until lists.length()) {
            val item = lists.optJSONObject(index) ?: continue
            val fileName = item.optString("FileName").trim()
            val parsedFileName = parseFileName(fileName)
            val name = item.optString("SongName").trim().ifEmpty { parsedFileName?.second.orEmpty() }
            if (name.isEmpty()) continue
            val singers = item.optString("SingerName").trim().ifEmpty { parsedFileName?.first.orEmpty() }
            val fileHash = item.optString("FileHash").trim().ifEmpty { item.optString("HQFileHash").trim() }
            if (fileHash.isEmpty()) continue
            val durationSec = readLong(item, "Duration").toInt()
            if (durationSec <= 0) continue
            out += KugouSong(
                searchId = out.size + 1L,
                name = name,
                singers = singers,
                album = item.optString("AlbumName").trim(),
                durationSec = durationSec,
                fileHash = fileHash,
            )
        }
        return out
    }

    /** 解析 `krcs.kugou.com/search` 的返回，取第一个 `id` 与 `accesskey` 都非空的候选。 */
    internal fun parseFirstCandidate(json: String): KrcCandidate? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (readLong(root, "status") != 200L) return null
        val candidates = root.optJSONArray("candidates") ?: return null
        for (index in 0 until candidates.length()) {
            val item = candidates.optJSONObject(index) ?: continue
            val id = item.optString("id").trim()
            val accessKey = item.optString("accesskey").trim()
            if (id.isNotEmpty() && accessKey.isNotEmpty()) return KrcCandidate(id = id, accessKey = accessKey)
        }
        return null
    }

    /**
     * 解析 `lyrics.kugou.com/download` 的返回。
     * 只有 `contenttype == 0`（加密 KRC）才返回 base64 `content`；
     * `1`（明文 LRC）/ `2`（纯文本）没有逐字时间，返回 null。
     */
    internal fun parseKrcDownload(json: String): String? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (readLong(root, "status") != 200L) return null
        if (readLong(root, "contenttype") != 0L) return null
        val content = root.optString("content").trim()
        return content.ifEmpty { null }
    }

    /** `歌手 - 歌名` 拆成 `歌手 to 歌名`；找不到分隔符返回 null。 */
    private fun parseFileName(fileName: String): Pair<String, String>? {
        val separator = fileName.indexOf(" - ")
        if (separator <= 0) return null
        val singers = fileName.substring(0, separator).trim()
        val name = fileName.substring(separator + 3).trim()
        if (singers.isEmpty() || name.isEmpty()) return null
        return singers to name
    }

    /** 宽容读取数字字段（接口里既有数字也有字符串形式的数字）。 */
    private fun readLong(obj: JSONObject, key: String): Long {
        return when (val value = obj.opt(key)) {
            is Number -> value.toLong()
            is String -> value.trim().toDoubleOrNull()?.toLong() ?: 0L
            else -> 0L
        }
    }
}
