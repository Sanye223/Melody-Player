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
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

/** 网易云搜索返回的一首歌（AMLL TTML DB 按网易云数字 ID 取 `ncm-lyrics/<id>.ttml`）。 */
data class NcmSearchSong(
    val id: Long,
    val name: String,
    /** 歌手名 + 别名（alias / alia / transNames），用于严格匹配。 */
    val artists: List<String>,
    val album: String,
    val durationMs: Long,
)

/** 一条通过严格匹配的候选。 */
data class AmllMatch(
    val song: NcmSearchSong,
    val score: Int,
    val titleScore: Int,
    val artistScore: Int,
    val albumScore: Int,
)

/** AMLL 逐字歌词的获取结果。 */
sealed interface AmllFetchResult {
    data class Found(val lyrics: Lyrics, val matched: String, val rawText: String) : AmllFetchResult
    data object NotFound : AmllFetchResult
    data class Failed(val message: String, val isNetwork: Boolean) : AmllFetchResult
}

/**
 * 本地曲目 → 网易云音乐候选的严格匹配（与 `tools/amll-probe.ps1` 的验证规则一致）。
 *
 * 规则刻意保守，宁可不中也不配错（配错会导致逐字时间轴和本地音频完全错位）：
 * 1. 歌名归一化后相等（100）或互相包含（45，双方至少 2 个字符）；
 * 2. 本地歌手（拆 feat./with/& /、）与候选歌手或别名有相等（50）或包含（25）关系；
 * 3. 本地与候选时长都必须已知，差值不超过 min(3000ms, 本地时长/50)；
 * 4. live / 伴奏 / remix / demo / acoustic / piano 等版本标记必须一致（cover 交给艺人与时长区分）；
 * 5. 专辑相等 +15、包含 +8 用于压过同歌同艺人同长度的重复条目；
 * 6. 最高分与第二名相差 ≥ 4 分才采纳，否则视为歧义放弃。
 */
object AmllMatcher {

    private val FEAT_REGEX = Regex("\\s+(feat\\.?|ft\\.?|with)\\s+", RegexOption.IGNORE_CASE)
    private val AMP_REGEX = Regex("\\s*&\\s*")
    private val BRACKET_GROUP = Regex("[(\uff08\\[【][^)\uff09\\]】]*[)\uff09\\]】]")

    private val EDITION_PATTERNS = listOf(
        "live" to Regex("(?i)(live|现场|演唱会|unplugged|不插电)"),
        "instrumental" to Regex("(?i)(instrumental|inst\\.?|伴奏|纯音乐|卡拉ok|karaoke)"),
        "remix" to Regex("(?i)(remix|dj版|dj |mix版)"),
        "demo" to Regex("(?i)(\\bdemo\\b|小样)"),
        "cover" to Regex("(?i)(\\bcover\\b|翻唱)"),
        "acoustic" to Regex("(?i)(acoustic|木吉他版)"),
        "piano" to Regex("(?i)(piano|钢琴版|钢琴)"),
    )

    /** NFKC + 小写 + 只保留字母/数字（CJK 属于字母）。 */
    fun normalize(value: String): String {
        if (value.isEmpty()) return ""
        val folded = Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase()
        val sb = StringBuilder(folded.length)
        for (ch in folded) if (ch.isLetterOrDigit()) sb.append(ch)
        return sb.toString()
    }

    fun splitArtists(artist: String): List<String> {
        if (artist.isBlank()) return emptyList()
        val replaced = AMP_REGEX.replace(FEAT_REGEX.replace(artist, "、"), "、")
        return replaced.split('、', ',', '，', '/', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    /** 去掉所有括号组及其内容，得到“干净歌名”。 */
    fun cleanedTitle(title: String): String {
        var current = title
        while (true) {
            val next = BRACKET_GROUP.replace(current, "")
            if (next == current) break
            current = next
        }
        return current.trim()
    }

    /** 生成搜索词，取前 [maxQueries] 个（与探针脚本 Build-Queries 一致）。 */
    fun buildQueries(title: String, artist: String, maxQueries: Int = 4): List<String> {
        val t = title.trim()
        val a = artist.trim()
        val primary = splitArtists(a).firstOrNull().orEmpty()
        val cleaned = cleanedTitle(t)
        val list = ArrayList<String>()
        list += "$t $a"
        list += "$t ($a)"
        if (cleaned.isNotEmpty() && normalize(cleaned) != normalize(t)) list += "$cleaned $a"
        if (cleaned.isNotEmpty()) list += "$cleaned $primary"
        list += t
        return list.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(maxQueries)
    }

    /** 版本标记集合（live / instrumental / remix / demo / cover / acoustic / piano）。 */
    fun editions(text: String): Set<String> {
        val normalized = text.replace('（', '(').replace('）', ')')
        return EDITION_PATTERNS.filter { it.second.containsMatchIn(normalized) }.map { it.first }.toSet()
    }

    /** 解析网易云搜索接口返回的 JSON（code=200 且带 result.songs）。 */
    fun parseSearchResponse(json: String): List<NcmSearchSong> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        if (root.optInt("code", -1) != 200) return emptyList()
        val songs = root.optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
        val out = ArrayList<NcmSearchSong>(songs.length())
        for (i in 0 until songs.length()) {
            val s = songs.optJSONObject(i) ?: continue
            val id = s.optLong("id", 0L)
            if (id <= 0L) continue
            val name = s.optString("name").trim()
            if (name.isEmpty()) continue
            val artists = ArrayList<String>()
            val artistArr = s.optJSONArray("artists")
            if (artistArr != null) {
                for (j in 0 until artistArr.length()) {
                    val a = artistArr.optJSONObject(j) ?: continue
                    a.optString("name").takeIf { it.isNotBlank() }?.let { artists += it }
                    for (key in listOf("alias", "alia", "transNames")) {
                        val aliases = a.optJSONArray(key) ?: continue
                        for (k in 0 until aliases.length()) {
                            if (aliases.isNull(k)) continue
                            aliases.optString(k).takeIf { it.isNotBlank() }?.let { artists += it }
                        }
                    }
                }
            }
            val album = s.optJSONObject("album")?.let { album->
                if (album.isNull("name")) "" else album.optString("name")
            }.orEmpty()
            out += NcmSearchSong(
                id = id,
                name = name,
                artists = artists.distinct(),
                album = album,
                durationMs = s.optLong("duration", 0L),
            )
        }
        return out
    }

    /** 给单个候选打分；不满足任一硬性条件返回 null。 */
    fun score(query: LyricsQuery, song: NcmSearchSong): AmllMatch? {
        val titleNorm = normalize(query.title)
        val candTitleNorm = normalize(song.name)
        if (titleNorm.isEmpty() || candTitleNorm.isEmpty()) return null

        val titleScore = when {
            titleNorm == candTitleNorm -> 100
            titleNorm.length >= 2 && candTitleNorm.length >= 2 &&
                (titleNorm.contains(candTitleNorm) || candTitleNorm.contains(titleNorm)) -> 45
            else -> return null
        }

        val localArtists = splitArtists(query.artist).map { normalize(it) }.filter { it.isNotEmpty() }
        val candArtists = song.artists.map { normalize(it) }.filter { it.isNotEmpty() }.distinct()
        // 逐个本地歌手累计：本地有多个歌手（如「李玟/周杰伦」）时，
        // 与候选歌手重合越多分越高，避免同一个歌手的另一版合唱压过原版。
        var artistScore = 0
        for (la in localArtists) {
            var best = 0
            for (ca in candArtists) {
                if (la == ca) {
                    best = 50
                    break
                } else if (la.length >= 2 && ca.length >= 2 &&
                    (la.contains(ca) || ca.contains(la))
                ) {
                    best = maxOf(best, 25)
                }
            }
            artistScore += best
        }
        if (artistScore == 0) return null

        if (query.durationMs <= 0L || song.durationMs <= 0L) return null
        val maxDelta = min(3000L, query.durationMs / 50L)
        if (abs(query.durationMs - song.durationMs) > maxDelta) return null

        val localEditions = editions("${query.title} ${query.artist}")
        val candEditions = editions(song.name)
        for ((key, _) in EDITION_PATTERNS) {
            if (key == "cover") continue
            if ((key in localEditions) != (key in candEditions)) return null
        }

        var albumScore = 0
        val localAlbum = normalize(query.album.orEmpty())
        val candAlbum = normalize(song.album)
        if (localAlbum.isNotEmpty() && candAlbum.isNotEmpty()) {
            albumScore = when {
                localAlbum == candAlbum -> 15
                localAlbum.length >= 2 && candAlbum.length >= 2 &&
                    (localAlbum.contains(candAlbum) || candAlbum.contains(localAlbum)) -> 8
                else -> 0
            }
        }

        return AmllMatch(
            song = song,
            score = titleScore + artistScore + albumScore,
            titleScore = titleScore,
            artistScore = artistScore,
            albumScore = albumScore,
        )
    }

    /** 在多个候选里挑选最佳匹配；最高分领先第二名不足 4 分返回 null（歧义放弃）。 */
    fun match(query: LyricsQuery, songs: List<NcmSearchSong>): AmllMatch? {
        val scored = songs.mapNotNull { song -> score(query, song) }
            .sortedWith(compareByDescending<AmllMatch> { it.score }.thenBy { it.song.id })
        if (scored.isNotEmpty()) {
            val best = scored.first()
            val second = scored.getOrNull(1)
            val margin = if (second == null) 999 else best.score - second.score
            return if (margin >= 4) best else null
        }
        // 严格匹配没有任何命中时，再走一次「标签残缺」的宽松匹配（Q6 规则）：
        // 歌名（或去括号后的核心歌名）精确相等 + 时长差 ≤ 2% + 版本标记一致，
        // 且只接受同一组主歌手的唯一候选。本地歌手字段有效时仍要求与候选有重合。
        return relaxedMatch(query, songs)
    }

    /** 宽松匹配候选：只用于严格匹配完全无命中时兜底，且必须满足 Q6 的全部限制。 */
    private fun relaxedMatch(query: LyricsQuery, songs: List<NcmSearchSong>): AmllMatch? {
        if (query.durationMs <= 0L) return null
        val rawTitle = normalize(query.title)
        val cleanTitle = normalize(cleanedTitle(query.title))
        val corruptArtist = artistLooksCorrupt(query)
        val localEditions = editions("${query.title} ${query.artist}")
        val candidates = ArrayList<AmllMatch>()
        for (song in songs) {
            val candTitle = normalize(song.name)
            if (candTitle.isEmpty()) continue
            val titleExact = candTitle == rawTitle || (cleanTitle.isNotEmpty() && candTitle == cleanTitle)
            if (!titleExact) continue
            if (song.durationMs <= 0L) continue
            val delta = abs(query.durationMs - song.durationMs)
            if (delta * 50L > query.durationMs) continue // 超过 2%

            val candEditions = editions(song.name)
            var editionsOk = true
            for ((key, _) in EDITION_PATTERNS) {
                if (key == "cover") continue
                if ((key in localEditions) != (key in candEditions)) {
                    editionsOk = false
                    break
                }
            }
            if (!editionsOk) continue

            val candArtists = song.artists.map { normalize(it) }.filter { it.isNotEmpty() }.distinct()
            if (candArtists.isEmpty()) continue
            var artistScore = 0
            if (!corruptArtist) {
                val localArtists = splitArtists(query.artist).map { normalize(it) }.filter { it.isNotEmpty() }
                var matched = 0
                for (la in localArtists) {
                    var best = 0
                    for (ca in candArtists) {
                        if (la == ca) {
                            best = 50
                            break
                        } else if (la.length >= 2 && ca.length >= 2 &&
                            (la.contains(ca) || ca.contains(la))
                        ) {
                            best = maxOf(best, 25)
                        }
                    }
                    matched += best
                }
                if (matched == 0) continue
                artistScore = matched
            }

            var albumScore = 0
            val localAlbum = normalize(query.album.orEmpty())
            val candAlbum = normalize(song.album)
            if (localAlbum.isNotEmpty() && candAlbum.isNotEmpty()) {
                albumScore = when {
                    localAlbum == candAlbum -> 15
                    localAlbum.length >= 2 && candAlbum.length >= 2 &&
                        (localAlbum.contains(candAlbum) || candAlbum.contains(localAlbum)) -> 8
                    else -> 0
                }
            }

            candidates += AmllMatch(
                song = song,
                score = 100 + artistScore + albumScore,
                titleScore = 100,
                artistScore = artistScore,
                albumScore = albumScore,
            )
        }
        if (candidates.isEmpty()) return null

        // 按「候选主歌手」分组：不同歌手演绎的候选不算唯一，直接放弃，避免把翻唱套到原版上。
        val groups = candidates.groupBy { match ->
            val artists = match.song.artists.map { normalize(it) }.filter { it.isNotEmpty() }
            if (artists.isEmpty()) "" else artists.first()
        }
        if (groups.size != 1) return null
        val group = groups.values.first()

        // 同一主歌手的多条记录（同曲不同专辑/平台）按与本地时长最接近选一条。
        val best = group.sortedWith(
            compareByDescending<AmllMatch> { it.artistScore }
                .thenByDescending { it.albumScore }
                .thenBy { abs(query.durationMs - it.song.durationMs) }
                .thenBy { it.song.id },
        ).first()
        val second = group.sortedWith(
            compareByDescending<AmllMatch> { it.artistScore }
                .thenByDescending { it.albumScore }
                .thenBy { abs(query.durationMs - it.song.durationMs) }
                .thenBy { it.song.id },
        ).getOrNull(1)
        // 同一主歌手组内若出现互相矛盾的版本（时长差 > 2% 的早已被过滤），
        // 剩余候选只要主歌手/歌名一致就视为同一首歌的不同条目；
        // 为了避免在同分且时长差很大时随意选，要求最优与次优的时长差足够小或在专辑上明显胜出。
        if (second != null) {
            val bestDelta = abs(query.durationMs - best.song.durationMs)
            val secondDelta = abs(query.durationMs - second.song.durationMs)
            if (best.artistScore == second.artistScore && best.albumScore == second.albumScore &&
                abs(bestDelta - secondDelta) > 500L && bestDelta > secondDelta
            ) {
                return null
            }
        }
        return best
    }

    /**
     * 本地歌手标签是否明显残缺/写错：为空，或只是把歌名（含去掉括号后的核心歌名）原样抄到了歌手字段。
     * 典型例子：本地文件把「倒带 - 蔡依林」写成「倒带 - 倒带」。
     */
    private fun artistLooksCorrupt(query: LyricsQuery): Boolean {
        val artist = normalize(query.artist)
        if (artist.isEmpty()) return true
        val rawTitle = normalize(query.title)
        val cleanTitle = normalize(cleanedTitle(query.title))
        return artist == rawTitle || (cleanTitle.isNotEmpty() && artist == cleanTitle)
    }
}

/**
 * AMLL TTML 逐字歌词数据源（amll-dev/amll-ttml-db）。
 *
 * 流程参考 MeiloX 的实现：
 * 1. 用标题 / 歌手生成最多 4 组搜索词，并发请求网易云搜索接口，合并去重候选；
 * 2. 用 [AmllMatcher] 严格匹配，歧义或没有合格候选直接放弃（调用方回退 QQ / LRCLIB）；
 * 3. 按网易云数字 ID 依次尝试 Hub API → 镜像（302 跟随重定向）→ GitHub Raw 获取 `ncm-lyrics/<id>.ttml`；
 * 4. 限制 1 MiB、校验能解析出至少一行逐字音节才算命中，其它情况按未命中/网络失败返回。
 */
object AmllTtmlClient {

    const val LABEL = "AMLL 逐字歌词"

    private const val NCM_SEARCH_URL = "https://interface.music.163.com/api/search/get/"
    private const val SEARCH_LIMIT = 30
    private const val MAX_TTML_BYTES = 1 shl 20
    private const val REQUEST_TIMEOUT_MS = 5_000
    private const val SEARCH_BUDGET_MS = 8_000L
    private const val TOTAL_BUDGET_MS = 14_000L
    private const val HUB_API_BASE = "https://api.amllhub.bikonoo.com/api/v1"

    private val TTML_URLS = listOf(
        "https://api.amllhub.bikonoo.com/api/v1/lyrics/ncm-lyrics/%d.ttml",
        "https://amlldb.bikonoo.com/ncm-lyrics/%d.ttml",
        "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main/ncm-lyrics/%d.ttml",
    )

    /** 对一个本地曲目尝试获取逐字歌词；在线请求，调用方需在 IO 协程中调用。 */
    suspend fun fetch(query: LyricsQuery): AmllFetchResult {
        if (query.title.isBlank() || query.durationMs <= 0L) return AmllFetchResult.NotFound
        return try {
            val outcome = withTimeoutOrNull(TOTAL_BUDGET_MS) {
                val songs = withTimeoutOrNull(SEARCH_BUDGET_MS) { searchAllQueries(query) }
                    ?: return@withTimeoutOrNull AmllFetchResult.Failed("网易云音乐搜索超时", isNetwork = true)
                val match = AmllMatcher.match(query, songs)
                    ?: return@withTimeoutOrNull AmllFetchResult.NotFound
                fetchTtml(match)
            }
            outcome ?: AmllFetchResult.Failed("AMLL 逐字歌词请求超时", isNetwork = true)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: LyricsException) {
            AmllFetchResult.Failed(
                message = exception.message ?: "网络请求失败，请检查网络后重试",
                isNetwork = exception.isNetwork,
            )
        } catch (throwable: Exception) {
            AmllFetchResult.Failed(
                message = "AMLL 逐字歌词请求失败：${throwable.javaClass.simpleName}",
                isNetwork = false,
            )
        }
    }

    private suspend fun searchAllQueries(query: LyricsQuery): List<NcmSearchSong> = coroutineScope {
        val queries = AmllMatcher.buildQueries(query.title, query.artist)
        val results = queries.map { keyword ->
            async(Dispatchers.IO) { runCatching { searchNcm(keyword) } }
        }.awaitAll()
        val pool = LinkedHashMap<Long, NcmSearchSong>()
        var firstError: Throwable? = null
        for (result in results) {
            result.getOrNull()?.forEach { song -> pool.putIfAbsent(song.id, song) }
            if (result.isFailure && firstError == null) firstError = result.exceptionOrNull()
        }
        if (pool.isEmpty()) {
            firstError?.let { error ->
                if (error is LyricsException) throw error
                throw LyricsException("网络请求失败，请检查网络后重试", isNetwork = true, cause = error)
            }
        }
        pool.values.toList()
    }

    private fun searchNcm(keyword: String): List<NcmSearchSong> {
        val body = "s=" + URLEncoder.encode(keyword, "UTF-8") + "&type=1&limit=$SEARCH_LIMIT&offset=0"
        var connection: HttpURLConnection? = null
        try {
            connection = (URI.create(NCM_SEARCH_URL).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = REQUEST_TIMEOUT_MS
                readTimeout = REQUEST_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0")
                setRequestProperty("Referer", "https://music.163.com/")
                setRequestProperty("Origin", "https://music.163.com")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) throw LyricsException("网易云音乐搜索异常（HTTP $code）")
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return AmllMatcher.parseSearchResponse(text)
        } catch (exception: LyricsException) {
            throw exception
        } catch (exception: Exception) {
            throw LyricsException("网络请求失败，请检查网络后重试", isNetwork = true, cause = exception)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private suspend fun fetchTtml(match: AmllMatch): AmllFetchResult {
        var lastNetworkMessage: String? = null
        var parsedAnySource = false
        for (source in TTML_URLS) {
            val url = source.format(match.song.id)
            val result = withContext(Dispatchers.IO) { getTtml(url) }
            when (result) {
                is TtmlFetch.Ok -> {
                    val lyrics = TtmlParser.parse(result.text)
                    if (lyrics != null && lyrics.lines.any { it.words.isNotEmpty() }) {
                        val matched = buildString {
                            append(match.song.name)
                            if (match.song.artists.isNotEmpty()) {
                                append(" - ").append(match.song.artists.joinToString("/"))
                            }
                        }
                        return AmllFetchResult.Found(
                            lyrics = lyrics,
                            matched = matched,
                            rawText = result.text,
                        )
                    }
                    parsedAnySource = true
                }
                is TtmlFetch.NotFound -> Unit
                is TtmlFetch.Network -> lastNetworkMessage = result.message
            }
        }
        // 直连 `ncm-lyrics/<id>.ttml` 没找到时，再通过 AMLL Hub 检索 raw-lyrics / 其它平台目录。
        // 例如本地标签把「倒带 - 蔡依林」写成「倒带 - 倒带」时，网易云 ID 仍可匹配到，
        // 但该 ID 的 TTML 只存在于 Hub 索引的 raw-lyrics 文件里。
        val hub = withContext(Dispatchers.IO) { fetchViaHub(match) }
        when (hub) {
            is AmllFetchResult.Found -> return hub
            is AmllFetchResult.Failed -> if (lastNetworkMessage == null) lastNetworkMessage = hub.message
            AmllFetchResult.NotFound -> Unit
        }
        return if (lastNetworkMessage != null && !parsedAnySource) {
            AmllFetchResult.Failed(lastNetworkMessage, isNetwork = true)
        } else {
            AmllFetchResult.NotFound
        }
    }

    /** AMLL Hub 搜索命中结构（只保留本模块需要的字段）。 */
    internal data class HubHit(
        val id: String,
        val musicNames: List<String>,
        val artists: List<String>,
        val albums: List<String>,
        val platformIds: Map<String, List<String>>,
        val rawLyricFile: String,
        val wordCount: Int,
    )

    /** 解析 AMLL Hub `/api/v1/search` 的 JSON 响应（纯 JVM，便于单测）。 */
    internal fun parseHubSearch(json: String): List<HubHit> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        if (root.optInt("code", -1) != 200) return emptyList()
        val hits = root.optJSONObject("data")?.optJSONArray("hits") ?: return emptyList()
        val out = ArrayList<HubHit>(hits.length())
        for (i in 0 until hits.length()) {
            val hit = hits.optJSONObject(i) ?: continue
            fun strings(name: String): List<String> {
                val arr = hit.optJSONArray(name) ?: return emptyList()
                val list = ArrayList<String>(arr.length())
                for (j in 0 until arr.length()) {
                    val value = arr.optString(j).trim()
                    if (value.isNotEmpty()) list += value
                }
                return list
            }

            val platformIds = LinkedHashMap<String, List<String>>()
            hit.optJSONObject("platformIds")?.let { map ->
                val keys = map.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = map.optJSONArray(key) ?: continue
                    val ids = ArrayList<String>(arr.length())
                    for (j in 0 until arr.length()) {
                        val value = arr.optString(j).trim()
                        if (value.isNotEmpty()) ids += value
                    }
                    if (ids.isNotEmpty()) platformIds[key] = ids
                }
            }
            val id = hit.optString("id").trim()
            val rawFile = hit.optString("rawLyricFile").trim()
            if (rawFile.isEmpty() && platformIds.isEmpty()) continue
            out += HubHit(
                id = id,
                musicNames = strings("musicNames"),
                artists = strings("artists"),
                albums = strings("albums"),
                platformIds = platformIds,
                rawLyricFile = rawFile,
                wordCount = hit.optInt("wordCount", 0),
            )
        }
        return out
    }

    private fun fetchViaHub(match: AmllMatch): AmllFetchResult {
        val keyword = buildString {
            append(match.song.name)
            match.song.artists.firstOrNull()?.takeIf { it.isNotBlank() }?.let {
                append(' ').append(it)
            }
        }.trim()
        if (keyword.isEmpty()) return AmllFetchResult.NotFound
        val searchUrl = "$HUB_API_BASE/search?q=${URLEncoder.encode(keyword, "UTF-8")}&field=song&limit=20"
        val response = when (val search = getTtml(searchUrl)) {
            is TtmlFetch.Ok -> search.text
            is TtmlFetch.Network -> return AmllFetchResult.Failed(search.message, isNetwork = true)
            is TtmlFetch.NotFound -> return AmllFetchResult.NotFound
        }
        val hits = parseHubSearch(response)
        if (hits.isEmpty()) return AmllFetchResult.NotFound
        val ncmId = match.song.id.toString()
        val byPlatform = hits.firstOrNull { hit -> hit.platformIds["ncm"]?.contains(ncmId) == true }
        val titleNorm = AmllMatcher.normalize(match.song.name)
        val artistNorms = match.song.artists.map { AmllMatcher.normalize(it) }.filter { it.isNotEmpty() }
        val byMeta = hits.firstOrNull { hit ->
            hit.musicNames.any { AmllMatcher.normalize(it) == titleNorm } &&
                hit.artists.any { artist ->
                    val norm = AmllMatcher.normalize(artist)
                    norm.isNotEmpty() && artistNorms.any { it == norm || it.contains(norm) || norm.contains(it) }
                }
        }
        val hit = byPlatform ?: byMeta ?: return AmllFetchResult.NotFound

        val urls = hubHitUrls(hit)
        var lastNetwork: String? = null
        for (url in urls.distinct()) {
            when (val result = getTtml(url)) {
                is TtmlFetch.Ok -> {
                    val lyrics = TtmlParser.parse(result.text)
                    if (lyrics != null && lyrics.lines.any { it.words.isNotEmpty() }) {
                        val matchedSong = buildString {
                            append(match.song.name)
                            if (match.song.artists.isNotEmpty()) {
                                append(" - ").append(match.song.artists.joinToString("/"))
                            }
                        }
                        return AmllFetchResult.Found(
                            lyrics = lyrics,
                            matched = matchedSong,
                            rawText = result.text,
                        )
                    }
                }
                is TtmlFetch.NotFound -> Unit
                is TtmlFetch.Network -> lastNetwork = result.message
            }
        }
        return if (lastNetwork != null) {
            AmllFetchResult.Failed(lastNetwork, isNetwork = true)
        } else {
            AmllFetchResult.NotFound
        }
    }

    private fun hubHitUrls(hit: HubHit): List<String> {
        val urls = ArrayList<String>()
        if (hit.rawLyricFile.isNotBlank()) {
            val file = URLEncoder.encode(hit.rawLyricFile, "UTF-8").replace("+", "%20")
            urls += "$HUB_API_BASE/lyrics/raw-lyrics/$file"
        }
        val folderToPlatform = listOf(
            "ncm-lyrics" to "ncm",
            "qq-lyrics" to "qq",
            "am-lyrics" to "apple",
            "spotify-lyrics" to "spotify",
        )
        for ((folder, platform) in folderToPlatform) {
            for (id in hit.platformIds[platform].orEmpty()) {
                urls += "$HUB_API_BASE/lyrics/$folder/${URLEncoder.encode(id, "UTF-8")}.ttml"
            }
        }
        if (hit.rawLyricFile.isNotBlank()) {
            val file = URLEncoder.encode(hit.rawLyricFile, "UTF-8").replace("+", "%20")
            urls += "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main/raw-lyrics/$file"
        }
        return urls.distinct()
    }

    /**
     * 手动搜索：通过 AMLL Hub 搜索歌曲并抓取可用的 TTML，返回带逐字的候选（最多 8 条）。
     * 仅搜索失败 / 网络异常时返回空列表，不抛异常。
     */
    suspend fun searchCandidates(query: LyricsQuery): List<WordLyricCandidate> {
        val keyword = listOf(query.title.trim(), query.artist.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        if (keyword.isEmpty()) return emptyList()
        val searchUrl = "$HUB_API_BASE/search?q=${URLEncoder.encode(keyword, "UTF-8")}&field=song&limit=12"
        val outcome = withContext(Dispatchers.IO) { getTtml(searchUrl) }
        val body = (outcome as? TtmlFetch.Ok)?.text ?: return emptyList()
        val hits = parseHubSearch(body)
        if (hits.isEmpty()) return emptyList()
        return coroutineScope {
            val jobs = hits.take(8).map { hit ->
                async(Dispatchers.IO) {
                    runCatching {
                        withTimeoutOrNull(8_000L) {
                            for (url in hubHitUrls(hit)) {
                                val result = getTtml(url)
                                if (result is TtmlFetch.Ok) {
                                    val lyrics = TtmlParser.parse(result.text)
                                    if (lyrics != null && lyrics.hasWordTiming) {
                                        return@withTimeoutOrNull WordLyricCandidate(
                                            id = "amll:" + hit.id.ifBlank { hit.rawLyricFile },
                                            provider = LABEL,
                                            title = hit.musicNames.firstOrNull() ?: query.title,
                                            artist = hit.artists.joinToString("/"),
                                            album = hit.albums.firstOrNull(),
                                            durationSec = 0,
                                            text = result.text,
                                            lyrics = lyrics,
                                        )
                                    }
                                }
                            }
                            null
                        }
                    }.getOrNull()
                }
            }
            jobs.awaitAll().filterNotNull().distinctBy { it.id }
        }
    }

    private sealed interface TtmlFetch {
        data class Ok(val text: String) : TtmlFetch
        data object NotFound : TtmlFetch
        data class Network(val message: String) : TtmlFetch
    }

    private fun getTtml(url: String): TtmlFetch {
        var connection: HttpURLConnection? = null
        try {
            connection = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = REQUEST_TIMEOUT_MS
                readTimeout = REQUEST_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", LyricsHttp.BROWSER_UA)
                setRequestProperty("Accept", "application/ttml+xml, application/xml, text/xml, */*")
            }
            val code = connection.responseCode
            if (code == 404 || code == 410) return TtmlFetch.NotFound
            if (code !in 200..299) return TtmlFetch.Network("歌词服务返回异常（HTTP $code）")
            val bytes = readLimited(connection, MAX_TTML_BYTES) ?: return TtmlFetch.NotFound
            val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
            return TtmlFetch.Ok(text)
        } catch (exception: Exception) {
            return TtmlFetch.Network("网络请求失败，请检查网络后重试")
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun readLimited(connection: HttpURLConnection, limit: Int): ByteArray? {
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
            return out.toByteArray()
        }
    }
}
