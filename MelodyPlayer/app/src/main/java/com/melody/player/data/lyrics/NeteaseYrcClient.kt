package com.melody.player.data.lyrics

import com.melody.player.data.model.LyricsQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import kotlin.math.abs

/**
 * 网易云音乐 YRC 逐字歌词源。
 *
 * 流程：
 * 1. 用标题 / 歌手通过 [AmllMatcher.buildQueries] 生成最多 4 组搜索词，并发 POST 网易云搜索接口，
 *    用 [AmllMatcher.parseSearchResponse] 解析并按网易云歌曲 ID 合并去重；
 * 2. 用 [AmllMatcher.match] 严格匹配（规则由 AmllMatcher 维护，本客户端只调用公开方法），
 *    没有合格候选直接放弃（返回 NotFound，由调用方回退其它歌词源）；
 * 3. 按网易云歌曲 ID 请求 `/api/song/lyric?...&yrc=true`，取 `yrc.lyric` 交给 [YrcParser] 解析；
 * 4. 只有真正解析出逐字时间（[com.melody.player.data.model.Lyrics.hasWordTiming]）才返回 Found，
 *    绝不生成或均分伪造逐字时间。
 *
 * 手动搜索 [searchCandidates] 按相关度取前 6 首（不要求通过严格匹配），并行取 YRC，单曲失败跳过。
 */
object NeteaseYrcClient : WordLyricClient {

    const val LABEL = "网易云 YRC"

    private const val NCM_SEARCH_URL = "https://interface.music.163.com/api/search/get/"
    private const val NCM_LYRIC_URL = "https://interface.music.163.com/api/song/lyric"

    private const val SEARCH_LIMIT = 30
    private const val MAX_SEARCH_QUERIES = 4
    private const val CANDIDATE_QUERIES = 2
    private const val MAX_CANDIDATES = 6

    /** 单请求 connect / read 超时：短超时避免拖慢播放页回退。 */
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 8_000

    /** 搜索阶段预算（4 个关键词并发）与整体兜底（搜索 + 取词）。 */
    private const val SEARCH_BUDGET_MS = 8_000L
    private const val TOTAL_BUDGET_MS = 16_000L

    /**
     * 对一个本地曲目尝试获取逐字歌词（自动匹配）。在线请求，调用方需在 IO 协程中调用。
     *
     * 返回约定：
     * - 命中：[WordLyricFetchResult.Found]，`lyrics.hasWordTiming == true`；
     * - 没有合格候选 / YRC 为空或解析不出逐字：[WordLyricFetchResult.NotFound]；
     * - 网络 / 超时：`Failed(isNetwork = true)`；其它异常：`Failed(isNetwork = false)`；
     * - 协程取消（[CancellationException]）始终重抛。
     */
    override suspend fun fetch(query: LyricsQuery): WordLyricFetchResult {
        if (query.title.isBlank()) return WordLyricFetchResult.NotFound
        return try {
            val outcome = withTimeoutOrNull(TOTAL_BUDGET_MS) {
                val songs = withTimeoutOrNull(SEARCH_BUDGET_MS) {
                    searchAllQueries(query, MAX_SEARCH_QUERIES)
                } ?: return@withTimeoutOrNull WordLyricFetchResult.Failed(
                    "网易云音乐搜索超时",
                    isNetwork = true,
                )
                if (songs.isEmpty()) return@withTimeoutOrNull WordLyricFetchResult.NotFound
                val match = AmllMatcher.match(query, songs)
                    ?: return@withTimeoutOrNull WordLyricFetchResult.NotFound
                fetchYrcForMatch(match)
            }
            outcome ?: WordLyricFetchResult.Failed("网易云 YRC 请求超时", isNetwork = true)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: LyricsException) {
            WordLyricFetchResult.Failed(
                message = exception.message ?: "网络请求失败，请检查网络后重试",
                isNetwork = exception.isNetwork,
            )
        } catch (exception: Exception) {
            WordLyricFetchResult.Failed(
                message = "网易云 YRC 请求失败：${exception.javaClass.simpleName}",
                isNetwork = false,
            )
        }
    }

    /**
     * 手动搜索面板用：用标题 + 歌手搜网易云，按相关度取前约 6 首，并行取每首的 YRC。
     * 单曲取词 / 解析失败直接跳过；没有任何结果或整体异常时返回空列表（不抛异常）。
     */
    override suspend fun searchCandidates(query: LyricsQuery): List<WordLyricCandidate> {
        if (query.title.isBlank()) return emptyList()
        return try {
            withTimeoutOrNull(TOTAL_BUDGET_MS) { collectCandidates(query) } ?: emptyList()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            emptyList()
        }
    }

    // ---------------------------------------------------------------- 搜索与匹配

    /**
     * 并发执行多组搜索词，按网易云歌曲 ID 合并去重（[LinkedHashMap] 保留首次出现顺序）。
     *
     * 只要有任意一组搜索成功（哪怕返回空列表）就返回当前合并结果（可能为空 → 调用方按 NotFound）；
     * 所有搜索都失败时抛出第一个异常（[fetch] 统一映射为 Failed）。
     */
    private suspend fun searchAllQueries(query: LyricsQuery, maxQueries: Int): List<NcmSearchSong> =
        coroutineScope {
            val keywords = AmllMatcher.buildQueries(query.title, query.artist, maxQueries)
            if (keywords.isEmpty()) return@coroutineScope emptyList()
            val results = keywords.map { keyword ->
                async(Dispatchers.IO) { runCatching { searchNcm(keyword) } }
            }.awaitAll()
            val pool = LinkedHashMap<Long, NcmSearchSong>()
            var hadSuccess = false
            var firstError: Throwable? = null
            for (result in results) {
                val error = result.exceptionOrNull()
                if (error is CancellationException) throw error
                if (result.isSuccess) {
                    hadSuccess = true
                    result.getOrThrow().forEach { song -> pool.putIfAbsent(song.id, song) }
                } else if (firstError == null) {
                    firstError = error
                }
            }
            if (pool.isNotEmpty() || hadSuccess) return@coroutineScope pool.values.toList()
            throw firstError
                ?: LyricsException("网络请求失败，请检查网络后重试", isNetwork = true)
        }

    /** POST 网易云搜索接口；HTTP 异常 / 网络异常以 [LyricsException] 抛出。 */
    private fun searchNcm(keyword: String): List<NcmSearchSong> {
        val body = "s=" + URLEncoder.encode(keyword, "UTF-8") +
            "&type=1&limit=$SEARCH_LIMIT&offset=0"
        var connection: HttpURLConnection? = null
        try {
            connection = (URI.create(NCM_SEARCH_URL).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", LyricsHttp.BROWSER_UA)
                setRequestProperty("Referer", "https://music.163.com/")
                setRequestProperty("Origin", "https://music.163.com")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                setRequestProperty("Accept", "application/json, text/plain, */*")
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) throw LyricsException("网易云音乐搜索异常（HTTP $code）")
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return AmllMatcher.parseSearchResponse(text)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: LyricsException) {
            throw exception
        } catch (exception: IOException) {
            throw LyricsException("网络请求失败，请检查网络后重试", isNetwork = true, cause = exception)
        } catch (exception: Exception) {
            throw LyricsException(
                "网易云音乐搜索失败：${exception.javaClass.simpleName}",
                isNetwork = false,
                cause = exception,
            )
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    // ---------------------------------------------------------------- 取 YRC

    private suspend fun fetchYrcForMatch(match: AmllMatch): WordLyricFetchResult {
        val song = match.song
        val yrcText = withContext(Dispatchers.IO) { requestYrc(song.id) }
            ?: return WordLyricFetchResult.NotFound
        val lyrics = YrcParser.parse(yrcText)
        if (lyrics == null || !lyrics.hasWordTiming) return WordLyricFetchResult.NotFound
        return WordLyricFetchResult.Found(
            WordLyricHit(
                lyrics = lyrics,
                provider = LABEL,
                matched = "${song.name} - ${song.artists.joinToString("/")}",
                rawText = yrcText,
            ),
        )
    }

    /**
     * GET 歌词接口并取出 `yrc.lyric`。
     * 接口正常但无 yrc / 文本为空时返回 null（→ NotFound）；网络或 HTTP 异常抛 [LyricsException]。
     */
    private fun requestYrc(songId: Long): String? {
        val url = "$NCM_LYRIC_URL?id=$songId&lv=-1&kv=-1&tv=-1&yv=-1&yrc=true"
        var connection: HttpURLConnection? = null
        try {
            connection = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", LyricsHttp.BROWSER_UA)
                setRequestProperty("Referer", "https://music.163.com/")
                setRequestProperty("Accept", "application/json, text/plain, */*")
                setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
            }
            val code = connection.responseCode
            if (code == 404 || code == 410) return null
            if (code !in 200..299) throw LyricsException("网易云歌词接口异常（HTTP $code）")
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return extractYrc(text)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: LyricsException) {
            throw exception
        } catch (exception: IOException) {
            throw LyricsException("网络请求失败，请检查网络后重试", isNetwork = true, cause = exception)
        } catch (exception: Exception) {
            throw LyricsException(
                "网易云歌词接口请求失败：${exception.javaClass.simpleName}",
                isNetwork = false,
                cause = exception,
            )
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    /**
     * 从 `/api/song/lyric` 的 JSON 响应里取出 `yrc.lyric` 文本。
     * 响应不是合法 JSON、code 非 200、没有 yrc 字段或文本为空时返回 null（调用方按 NotFound 处理）。
     */
    internal fun extractYrc(json: String?): String? {
        if (json.isNullOrBlank()) return null
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (root.optInt("code", 200) != 200) return null
        val yrc = root.optJSONObject("yrc") ?: return null
        val lyric = yrc.optString("lyric")
        return lyric.takeIf { it.isNotBlank() }
    }

    // ---------------------------------------------------------------- 手动搜索候选

    private suspend fun collectCandidates(query: LyricsQuery): List<WordLyricCandidate> = coroutineScope {
        val songs = withTimeoutOrNull(SEARCH_BUDGET_MS) {
            searchAllQueries(query, CANDIDATE_QUERIES)
        }.orEmpty()
        if (songs.isEmpty()) return@coroutineScope emptyList()
        rankCandidates(query, songs, MAX_CANDIDATES).map { song ->
            async(Dispatchers.IO) { buildCandidate(song) }
        }.awaitAll().filterNotNull()
    }

    /** 取一首歌的 YRC 并组装候选；取词 / 解析失败或没有逐字时间返回 null（跳过这一首）。 */
    private fun buildCandidate(song: NcmSearchSong): WordLyricCandidate? {
        val text = try {
            requestYrc(song.id)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            null
        } ?: return null
        val lyrics = YrcParser.parse(text) ?: return null
        if (!lyrics.hasWordTiming) return null
        return WordLyricCandidate(
            id = "ncm-yrc:${song.id}",
            provider = LABEL,
            title = song.name,
            artist = song.artists.joinToString("/"),
            album = song.album,
            durationSec = (song.durationMs / 1000L).toInt(),
            text = text,
            lyrics = lyrics,
        )
    }

    /**
     * 手动搜索候选排序：严格匹配分（[AmllMatcher.score]）优先，再叠加「标题相等 / 包含、歌手相等 / 包含、
     * 时长接近」的宽松相关度分。稳定排序，同分保持搜索接口返回的原始顺序。没有合格严格匹配也照样返回。
     */
    internal fun rankCandidates(
        query: LyricsQuery,
        songs: List<NcmSearchSong>,
        limit: Int = MAX_CANDIDATES,
    ): List<NcmSearchSong> {
        if (songs.isEmpty() || limit <= 0) return emptyList()
        return songs.sortedWith(compareByDescending<NcmSearchSong> { candidateRank(query, it) })
            .take(limit)
    }

    private fun candidateRank(query: LyricsQuery, song: NcmSearchSong): Int {
        var rank = AmllMatcher.score(query, song)?.score ?: 0
        val titleNorm = AmllMatcher.normalize(query.title)
        val songTitleNorm = AmllMatcher.normalize(song.name)
        if (titleNorm.isNotEmpty() && songTitleNorm.isNotEmpty()) {
            rank += when {
                titleNorm == songTitleNorm -> 40
                titleNorm.length >= 2 && songTitleNorm.length >= 2 &&
                    (titleNorm.contains(songTitleNorm) || songTitleNorm.contains(titleNorm)) -> 20
                else -> 0
            }
        }
        val localArtists = AmllMatcher.splitArtists(query.artist)
            .map { AmllMatcher.normalize(it) }
            .filter { it.isNotEmpty() }
        val songArtists = song.artists.map { AmllMatcher.normalize(it) }.filter { it.isNotEmpty() }
        if (localArtists.any { local -> songArtists.any { it == local } }) {
            rank += 25
        } else if (localArtists.any { local ->
                local.length >= 2 && songArtists.any { cand ->
                    cand.length >= 2 && (local.contains(cand) || cand.contains(local))
                }
            }
        ) {
            rank += 10
        }
        if (query.durationMs > 0L && song.durationMs > 0L) {
            val delta = abs(query.durationMs - song.durationMs)
            rank += when {
                delta <= 3_000L -> 20
                delta <= 10_000L -> 10
                delta <= 30_000L -> 4
                else -> 0
            }
        }
        return rank
    }
}
