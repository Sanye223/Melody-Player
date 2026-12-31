package com.melody.player.data.lyrics

import com.melody.player.data.model.LyricsQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlin.math.abs

/**
 * QQ 音乐 QRC 逐字歌词源。
 *
 * 流程：
 * 1. 用 [QqMusicClient.searchByMeta]（`withDetails = true`，补全时长）搜索，把 [QqSong] 转成
 *    [NcmSearchSong]（`id = songId`，缺失时退到列表下标 + 1），用 [AmllMatcher.match] 严格匹配；
 * 2. 命中的数字歌曲 ID 请求
 *    `POST https://c.y.qq.com/qqmusic/fcgi-bin/lyric_download.fcg`
 *    （`version=15&miniversion=100&lrctype=4&musicid=<songId>`，Referer `y.qq.com/portal/player.html`），
 *    取 XML 里 `<content ...><![CDATA[<hex>]]></content>` 的十六进制密文；
 * 3. [QrcCrypto.decryptHexToText] 解密（QQ 专用 Triple-DES + zlib）→
 *    [QrcParser.extractLyricContent] 取 `LyricContent`（若明文本身是 XML）→ [QrcParser.parse]；
 * 4. 只有真正解析出逐字时间（`lyrics.hasWordTiming`）才算命中，[WordLyricHit.rawText] 存的是
 *    解密后的**明文 QRC**，可被 [QrcParser.parse] 再次解析（不存加密 hex / XML）。
 *
 * 手动搜索 [searchCandidates] 对相关度靠前的至多 6 首并行取 QRC，单条失败静默跳过。
 * 全程不生成、不均分伪造逐字；网络异常区分 `isNetwork`，协程取消照常重抛。
 */
object QqQrcClient : WordLyricClient {

    const val LABEL = "QQ QRC"

    private const val LYRIC_DOWNLOAD_URL = "https://c.y.qq.com/qqmusic/fcgi-bin/lyric_download.fcg"
    private const val REFERER = "https://y.qq.com/portal/player.html"

    /** 单请求 connect / read 超时：短超时避免拖慢播放页回退。 */
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 8_000

    /** 搜索阶段预算与整体兜底（搜索 + 取 QRC）。 */
    private const val SEARCH_BUDGET_MS = 12_000L
    private const val TOTAL_BUDGET_MS = 20_000L

    private const val SEARCH_LIMIT = 10
    private const val MAX_CANDIDATES = 6
    private const val MAX_RESPONSE_BYTES = 1 shl 20

    /** 响应里的主歌词 `<content ...><![CDATA[<hex>]]></content>`；`\b` 保证不匹配 `<contentts>` / `<contentroma>`。 */
    private val CONTENT_REGEX =
        Regex("""<content\b[^>]*>\s*<!\[CDATA\[(.*?)\]\]>""", RegexOption.DOT_MATCHES_ALL)

    // ---------------------------------------------------------------- 自动取词

    /**
     * 对一个本地曲目尝试获取 QRC 逐字歌词（自动匹配）。在线请求，调用方需在 IO 协程中调用。
     *
     * 返回约定：
     * - 命中：[WordLyricFetchResult.Found]，`lyrics.hasWordTiming == true`；
     * - 没有合格候选 / 没有 QRC / 密文或明文解析不出逐字：[WordLyricFetchResult.NotFound]；
     * - 网络 / 超时：`Failed(isNetwork = true)`；其它异常：`Failed(isNetwork = false)`；
     * - 协程取消（[CancellationException]）始终重抛。
     */
    override suspend fun fetch(query: LyricsQuery): WordLyricFetchResult {
        if (query.title.isBlank()) return WordLyricFetchResult.NotFound
        return try {
            val outcome = withTimeoutOrNull(TOTAL_BUDGET_MS) { fetchWithinBudget(query) }
            outcome ?: WordLyricFetchResult.Failed("QQ QRC 请求超时", isNetwork = true)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: LyricsException) {
            WordLyricFetchResult.Failed(
                message = exception.message ?: "网络请求失败，请检查网络后重试",
                isNetwork = exception.isNetwork,
            )
        } catch (exception: Exception) {
            WordLyricFetchResult.Failed(
                message = "QQ QRC 请求失败：${exception.javaClass.simpleName}",
                isNetwork = false,
            )
        }
    }

    private suspend fun fetchWithinBudget(query: LyricsQuery): WordLyricFetchResult {
        val songs = withTimeoutOrNull(SEARCH_BUDGET_MS) {
            QqMusicClient.searchByMeta(
                title = query.title,
                artist = query.artist,
                album = query.album.orEmpty(),
                limit = SEARCH_LIMIT,
                withDetails = true,
            )
        } ?: return WordLyricFetchResult.Failed("QQ音乐搜索超时", isNetwork = true)
        if (songs.isEmpty()) return WordLyricFetchResult.NotFound

        val candidates = songs.mapIndexed { index, song -> song to song.toNcmSong(index) }
        val match = AmllMatcher.match(query, candidates.map { it.second })
            ?: return WordLyricFetchResult.NotFound
        // 用引用找回原始 QqSong：匹配只打分，取词必须用真实的数字 songId（不能用兜底的假 id）。
        val matched = candidates.firstOrNull { it.second === match.song }?.first
            ?: return WordLyricFetchResult.NotFound
        if (matched.songId <= 0L) return WordLyricFetchResult.NotFound

        val hit = withContext(Dispatchers.IO) { fetchQrcForSong(matched) }
            ?: return WordLyricFetchResult.NotFound
        return WordLyricFetchResult.Found(hit)
    }

    // ---------------------------------------------------------------- 手动搜索

    /**
     * 手动搜索面板用：搜索后按相关度取前至多 6 首，并行取每首的 QRC。
     * 单曲失败 / 不是逐字直接跳过；没有任何结果或整体异常时返回空列表（不抛异常）。
     */
    override suspend fun searchCandidates(query: LyricsQuery): List<WordLyricCandidate> {
        if (query.title.isBlank() && query.artist.isBlank()) return emptyList()
        return try {
            withTimeoutOrNull(TOTAL_BUDGET_MS) { collectCandidates(query) } ?: emptyList()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            emptyList()
        }
    }

    private suspend fun collectCandidates(query: LyricsQuery): List<WordLyricCandidate> {
        val songs = QqMusicClient.searchByMeta(
            title = query.title,
            artist = query.artist,
            album = query.album.orEmpty(),
            limit = SEARCH_LIMIT,
            withDetails = true,
        )
        if (songs.isEmpty()) return emptyList()
        val selected = rankCandidates(query, songs).filter { it.songId > 0L }
        if (selected.isEmpty()) return emptyList()

        // 并行获取每个候选的 QRC；单条失败 / 不是逐字直接跳过。
        return coroutineScope {
            selected.map { song ->
                async(Dispatchers.IO) {
                    try {
                        val hit = fetchQrcForSong(song) ?: return@async null
                        WordLyricCandidate(
                            id = "qqqrc:${song.songId}",
                            provider = LABEL,
                            title = song.name,
                            artist = song.singers,
                            album = song.album,
                            durationSec = song.intervalSec,
                            text = hit.rawText,
                            lyrics = hit.lyrics,
                        )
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

    /** 对一首歌取 QRC 并组装命中；没有 QRC / 解密或解析失败返回 null。会抛 [LyricsException]。 */
    private fun fetchQrcForSong(song: QqSong): WordLyricHit? {
        val responseXml = requestQrcXml(song.songId) ?: return null
        return buildHit(song, responseXml)
    }

    /**
     * POST `lyric_download.fcg` 取 QRC 响应 XML。
     * HTTP 404 / 410 返回 null（→ NotFound）；其它 HTTP 异常 / 网络异常抛 [LyricsException]。
     */
    private fun requestQrcXml(songId: Long): String? {
        var connection: HttpURLConnection? = null
        try {
            connection = (URI.create(LYRIC_DOWNLOAD_URL).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", LyricsHttp.BROWSER_UA)
                setRequestProperty("Referer", REFERER)
                setRequestProperty("Origin", "https://y.qq.com")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                setRequestProperty("Accept", "text/xml, application/xml, text/plain, */*")
                setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
            }
            connection.outputStream.use { it.write(buildRequestBody(songId).toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code == 404 || code == 410) return null
            if (code !in 200..299) throw LyricsException("QQ音乐 QRC 接口返回异常（HTTP $code）")
            return readLimited(connection, MAX_RESPONSE_BYTES)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: LyricsException) {
            throw exception
        } catch (exception: IOException) {
            throw LyricsException("网络请求失败，请检查网络后重试", isNetwork = true, cause = exception)
        } catch (exception: Exception) {
            throw LyricsException(
                "QQ音乐 QRC 请求失败：${exception.javaClass.simpleName}",
                isNetwork = false,
                cause = exception,
            )
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun readLimited(connection: HttpURLConnection, limit: Int): String? {
        if (connection.contentLengthLong > limit) return null
        connection.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > limit) return null
                out.write(buffer, 0, read)
            }
            return String(out.toByteArray(), Charsets.UTF_8)
        }
    }

    // ---------------------------------------------------------------- 纯解析逻辑（可离线单测）

    internal fun buildRequestBody(songId: Long): String =
        "version=15&miniversion=100&lrctype=4&musicid=$songId"

    /**
     * 从 `lyric_download.fcg` 的响应 XML 里取出主歌词的十六进制密文（去掉 CDATA 内空白）。
     * 只匹配 `<content ...><![CDATA[...]]></content>`，不会误取 `<contentts>` / `<contentroma>`；
     * 没有 content 或 CDATA 为空返回 null。
     */
    internal fun extractContentHex(responseXml: String?): String? {
        if (responseXml.isNullOrBlank()) return null
        val match = CONTENT_REGEX.find(responseXml) ?: return null
        val hex = match.groupValues[1].filterNot { it.isWhitespace() }
        return hex.ifEmpty { null }
    }

    /**
     * 纯解析：[responseXml] → 主歌词 hex → [QrcCrypto] 解密 → [QrcParser] 提取并解析。
     * 任何一步失败或结果没有逐字时间都返回 null；[WordLyricHit.rawText] 为明文 QRC。
     */
    internal fun buildHit(song: QqSong, responseXml: String?): WordLyricHit? {
        val hex = extractContentHex(responseXml) ?: return null
        val decrypted = QrcCrypto.decryptHexToText(hex) ?: return null
        val plain = QrcParser.extractLyricContent(decrypted) ?: return null
        if (plain.isBlank()) return null
        val lyrics = QrcParser.parse(plain) ?: return null
        if (!lyrics.hasWordTiming) return null
        return WordLyricHit(
            lyrics = lyrics,
            provider = LABEL,
            matched = "${song.name} - ${song.singers}",
            rawText = plain,
        )
    }

    /** 把 [QqSong] 转成 [AmllMatcher] 使用的候选结构；`id` 缺失（0）时退到列表下标 + 1。 */
    private fun QqSong.toNcmSong(index: Int): NcmSearchSong = NcmSearchSong(
        id = songId.coerceAtLeast(index + 1L),
        name = name,
        artists = AmllMatcher.splitArtists(singers),
        album = album.orEmpty(),
        durationMs = intervalSec * 1000L,
    )

    /**
     * 手动搜索候选排序：严格匹配分（[AmllMatcher.score]）优先，再叠加「标题相等 / 包含、歌手相等 / 包含、
     * 时长接近」的宽松相关度分。稳定排序，同分保持搜索接口返回的原始顺序。
     */
    internal fun rankCandidates(
        query: LyricsQuery,
        songs: List<QqSong>,
        limit: Int = MAX_CANDIDATES,
    ): List<QqSong> {
        if (songs.isEmpty() || limit <= 0) return emptyList()
        return songs.sortedWith(compareByDescending<QqSong> { candidateRank(query, it) }).take(limit)
    }

    private fun candidateRank(query: LyricsQuery, song: QqSong): Int {
        var rank = AmllMatcher.score(query, song.toNcmSong(0))?.score ?: 0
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
        val songArtists = AmllMatcher.splitArtists(song.singers)
            .map { AmllMatcher.normalize(it) }
            .filter { it.isNotEmpty() }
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
        if (query.durationMs > 0L && song.intervalSec > 0) {
            val delta = abs(query.durationMs - song.intervalSec * 1000L)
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
