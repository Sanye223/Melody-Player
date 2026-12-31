package com.melody.player.data.lyrics

import android.util.Base64
import com.melody.player.data.QueryText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.abs

/** QQ 音乐搜索结果里的一首歌。 */
data class QqSong(
    val mid: String,
    val name: String,
    val singers: String,
    val album: String?,
    val intervalSec: Int,
    /** 专辑封面用的 albummid，形如 002Neh8l0uciQZ；部分单曲没有，为空串。 */
    val albumMid: String = "",
    /** QQ 音乐数字歌曲 ID（QRC 逐字歌词 `lyric_download.fcg?musicid=` 需要）；解析不到时为 0。 */
    val songId: Long = 0L,
)

/**
 * QQ 音乐歌词来源（均为 QQ 音乐网页版使用的公开 CGI，无需登录、无需密钥）。
 *
 * 搜索在 2026-12 之后失效过两次：旧版 `search_for_qq_cp` / `client_search_cp` 返回 HTTP 500，
 * 新版 `musicu.fcg` 的搜索按 IP 风控、只返回空列表。当前主链路是：
 *
 * 1. 联想搜索：`GET /splcloud/fcgi-bin/smartbox_new.fcg?key=<关键词>&format=json&g_tk=5381`
 *    → `data.song.itemlist[]`，含 `mid` / `name` / `singer`（最多 4 首；不含专辑与时长）。
 * 2. 单曲详情：`GET /v8/fcg-bin/fcg_play_single_song.fcg?songmid=<mid>&platform=yqq&format=json`
 *    → `data[0]`，补全 `album.mid`（封面）、`album.name`、`interval`、`singer[]`。
 * 3. 歌词：`GET /lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=<mid>&format=json&nobase64=1&g_tk=5381`
 *    → `lyric` 字段即标准 LRC 文本；`retcode != 0` 表示无歌词。
 *
 * 旧版全量搜索仍留作联想接口失败时的兜底。歌词只需要 songmid，因此走 `withDetails = false`
 * 省掉详情请求；封面需要 albummid，默认补详情。补详情失败时保留基础信息，封面会退到 iTunes。
 *
 * 这些都不是 QQ 音乐官方开放平台接口，字段与可用性可能变化；
 * 上层仍会降级到 LRCLIB，并在全部失败时给出可读提示。
 */
object QqMusicClient {

    private const val SEARCH_URL = "https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg"
    private const val LEGACY_SEARCH_URL = "https://c.y.qq.com/soso/fcgi-bin/search_for_qq_cp"
    private const val SONG_DETAIL_URL = "https://c.y.qq.com/v8/fcg-bin/fcg_play_single_song.fcg"
    private const val LYRIC_URL = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg"
    private const val MAX_KEYWORD_TRIES = 4

    private val headers = mapOf(
        "Referer" to "https://y.qq.com/",
        "Origin" to "https://y.qq.com",
    )

    val label: String = "QQ音乐"

    /**
     * 搜索歌曲。
     *
     * @param withDetails 是否补全专辑名 / albummid / 时长。歌词只按 songmid 取词，可传 false 省请求；
     *        在线封面需要 albummid，保持默认 true。
     */
    suspend fun search(
        keyword: String,
        limit: Int = 10,
        withDetails: Boolean = true,
    ): List<QqSong> = withContext(Dispatchers.IO) {
        if (keyword.isBlank()) return@withContext emptyList()

        // 1) 联想搜索：目前唯一稳定可用的 QQ 音乐搜索入口。
        val suggestions = try {
            parseSuggest(LyricsHttp.get(searchSuggestUrl(keyword), headers))
        } catch (_: LyricsException) {
            null
        }
        // 联想接口正常返回（哪怕 0 条）就以它为准；只有接口本身不可用时才碰旧接口，
        // 否则每个“0 结果”的关键词都会再撞一次已经 500 的旧地址。
        if (suggestions != null) {
            val songs = suggestions.take(limit)
            return@withContext if (withDetails) {
                coroutineScope { songs.map { async { enrich(it) } }.awaitAll() }
            } else {
                songs
            }
        }

        // 2) 联想接口本身不可用时，再试一次旧的全量搜索接口。
        val url = buildString {
            append(LEGACY_SEARCH_URL)
            append("?w=").append(encode(keyword))
            append("&format=json&n=").append(limit)
            append("&p=1&g_tk=5381&t=0&cr=1&new_json=1")
        }
        val songs = parseSearch(LyricsHttp.get(url, headers))
        if (withDetails) {
            coroutineScope { songs.map { async { enrich(it) } }.awaitAll() }
        } else {
            songs
        }
    }

    /**
     * 按歌曲的标题 / 艺术家搜索，自动尝试从「原样」到「精简」的关键词候选。
     *
     * 标签里常见 `(Live)`、`(cover: 原唱)`、`（微亮的瞬间）` 等括号说明；原样搜索经常 0 条，
     * 去掉括号后只搜核心歌名就能命中。最多尝试 [MAX_KEYWORD_TRIES] 个候选，优先保留最贴近原值的组合。
     */
    suspend fun searchByMeta(
        title: String,
        artist: String,
        album: String = "",
        limit: Int = 10,
        withDetails: Boolean = true,
    ): List<QqSong> = withContext(Dispatchers.IO) {
        val keywords = QueryText.pairs(title, artist, album)
            .map { (t, a) -> QueryText.keyword(t, a) }
            .filter { it.isNotBlank() }
            .take(MAX_KEYWORD_TRIES)
        var lastError: LyricsException? = null
        for (keyword in keywords) {
            val songs = try {
                search(keyword, limit = limit, withDetails = withDetails)
            } catch (exception: LyricsException) {
                lastError = exception
                // 整个网络都不通时，换关键词也没有意义，不再多等几次超时。
                if (exception.isNetwork) throw exception
                continue
            }
            if (songs.isNotEmpty()) return@withContext songs
        }
        if (lastError != null) throw lastError
        emptyList()
    }

    private fun searchSuggestUrl(keyword: String): String = buildString {
        append(SEARCH_URL)
        append("?key=").append(encode(keyword))
        append("&format=json&g_tk=5381")
    }

    /**
     * 联想接口只返回基础信息，这里用单曲详情补全专辑与时长。
     * 详情失败时保留基础信息：歌词仍能按 songmid 取，封面会自然退到 iTunes。
     */
    private fun enrich(song: QqSong): QqSong {
        if (song.albumMid.isNotBlank() && song.songId > 0L) return song
        val body = try {
            LyricsHttp.get(
                "$SONG_DETAIL_URL?songmid=${encode(song.mid)}&platform=yqq&format=json",
                headers,
                connectTimeoutMs = 4_000,
                readTimeoutMs = 6_000,
            )
        } catch (_: LyricsException) {
            return song
        }
        val detail = parseSongDetail(body) ?: return song
        return song.copy(
            name = detail.name.ifBlank { song.name },
            singers = detail.singers.ifBlank { song.singers },
            album = detail.album ?: song.album,
            intervalSec = detail.intervalSec.takeIf { it > 0 } ?: song.intervalSec,
            albumMid = detail.albumMid.ifBlank { song.albumMid },
            songId = detail.songId.takeIf { it > 0L } ?: song.songId,
        )
    }

    /** 返回 LRC 原文；没有歌词时返回 null。网络/接口异常会抛出 [LyricsException]。 */
    suspend fun fetchLyric(mid: String): String? = withContext(Dispatchers.IO) {
        val url = buildString {
            append(LYRIC_URL)
            append("?songmid=").append(encode(mid))
            append("&format=json&nobase64=1&g_tk=5381")
        }
        parseLyric(LyricsHttp.get(url, headers))
    }

    // ------------------------------------------------------------------ 解析

    /** 解析联想搜索：`data.song.itemlist[]`，字段为 `mid` / `name` / `singer`（字符串）。 */
    internal fun parseSuggest(body: String): List<QqSong> {
        val root = runCatching { JSONObject(body) }.getOrElse {
            throw LyricsException("QQ音乐搜索返回内容无法解析")
        }
        val code = root.optInt("code", -1)
        if (code != 0) {
            throw LyricsException("QQ音乐搜索返回异常（code=$code）")
        }
        val list = root.optJSONObject("data")
            ?.optJSONObject("song")
            ?.optJSONArray("itemlist")
            ?: return emptyList()

        val songs = ArrayList<QqSong>(list.length())
        for (index in 0 until list.length()) {
            val item = list.optJSONObject(index) ?: continue
            val mid = item.optString("mid").takeIf { it.isNotBlank() } ?: continue
            val name = item.optString("name").takeIf { it.isNotBlank() } ?: continue
            songs += QqSong(
                mid = mid,
                name = name,
                singers = item.optString("singer").takeIf { it.isNotBlank() } ?: "",
                album = null,
                intervalSec = 0,
                albumMid = "",
                songId = readSongId(item),
            )
        }
        return songs
    }

    /** 解析单曲详情：`data[0]`，含 `album.mid` / `album.name` / `interval` / `singer[].name`。 */
    internal fun parseSongDetail(body: String): QqSong? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (root.optInt("code", -1) != 0) return null
        val item = root.optJSONArray("data")?.optJSONObject(0) ?: return null
        val mid = item.optString("mid").takeIf { it.isNotBlank() } ?: return null
        val name = item.optString("name").takeIf { it.isNotBlank() } ?: return null
        val album = item.optJSONObject("album")
        val singerArray = item.optJSONArray("singer")
        val singers = buildString {
            if (singerArray != null) {
                for (i in 0 until singerArray.length()) {
                    val singer = singerArray.optJSONObject(i)?.optString("name") ?: continue
                    if (singer.isBlank()) continue
                    if (isNotEmpty()) append('/')
                    append(singer)
                }
            }
        }
        return QqSong(
            mid = mid,
            name = name,
            singers = singers,
            album = album?.optString("name")?.takeIf { it.isNotBlank() && it != "null" },
            intervalSec = item.optInt("interval", 0),
            albumMid = album?.optString("mid")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
            songId = readSongId(item),
        )
    }

    internal fun parseSearch(body: String): List<QqSong> {
        val root = runCatching { JSONObject(body) }.getOrElse {
            throw LyricsException("QQ音乐返回内容无法解析")
        }
        val code = root.optInt("code", -1)
        if (code != 0) {
            throw LyricsException("QQ音乐搜索返回异常（code=$code）")
        }
        val list = root.optJSONObject("data")
            ?.optJSONObject("song")
            ?.optJSONArray("list")
            ?: return emptyList()

        val songs = ArrayList<QqSong>(list.length())
        for (index in 0 until list.length()) {
            val item = list.optJSONObject(index) ?: continue
            val mid = item.optString("songmid").takeIf { it.isNotBlank() } ?: continue
            val name = item.optString("songname").takeIf { it.isNotBlank() } ?: continue

            val singerArray = item.optJSONArray("singer")
            val singers = buildString {
                if (singerArray != null) {
                    for (i in 0 until singerArray.length()) {
                        val singer = singerArray.optJSONObject(i)?.optString("name") ?: continue
                        if (singer.isBlank()) continue
                        if (isNotEmpty()) append('/')
                        append(singer)
                    }
                }
            }

            songs += QqSong(
                mid = mid,
                name = name,
                singers = singers,
                album = item.optString("albumname").takeIf { it.isNotBlank() && it != "null" },
                intervalSec = item.optInt("interval", 0),
                albumMid = item.optString("albummid").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
                songId = readSongId(item),
            )
        }
        return songs
    }

    internal fun parseLyric(body: String): String? {
        val root = runCatching { JSONObject(body) }.getOrElse {
            throw LyricsException("QQ音乐返回内容无法解析")
        }
        val retcode = if (root.has("retcode")) root.optInt("retcode", -1) else root.optInt("code", -1)
        if (retcode != 0) return null // 例如 1101：库里没有这首歌的歌词

        val raw = root.optString("lyric")
        if (raw.isBlank() || raw == "null") return null

        val text = decodeEntities(maybeDecodeBase64(raw)).trim()
        if (text.isEmpty()) return null
        // 有些歌曲只有“纯音乐，请欣赏”之类的一行提示
        if (text.length < 10 && !text.contains('[')) return null
        return text
    }

    /** 在候选里挑最合适的：先严格匹配曲名+歌手，再按时长最接近排序。 */
    internal fun pickBest(
        songs: List<QqSong>,
        title: String,
        artist: String,
        durationSec: Int,
    ): QqSong? = pickCandidates(songs, title, artist, durationSec).firstOrNull()

    /**
     * 按优先级排好全部候选：严格匹配（曲名+歌手）在前，其余在后，同类按时长接近度排序。
     *
     * 之所以要整份列表：搜索结果里常有同名的翻唱/山寨条目，严格匹配反而可能命中它，
     * 而它的歌词往往没有时间轴。上层会逐个取词，挑到第一个带时间轴的就停。
     */
    internal fun pickCandidates(
        songs: List<QqSong>,
        title: String,
        artist: String,
        durationSec: Int,
    ): List<QqSong> {
        if (songs.isEmpty()) return emptyList()
        // 标签里的歌名可能带括号说明，严格匹配时用清洗后的标题候选，
        // 否则「再见深海 (cover: 唐汉霄)」永远匹配不上接口返回的「再见深海」。
        val normTitles = QueryText.titleVariants(title).map(::normalize).filter { it.isNotEmpty() }
        val normArtists = QueryText.artistVariants(artist).map(::normalize).filter { it.isNotEmpty() }

        val strict = songs.filter { song ->
            val songTitle = normalize(song.name)
            normTitles.any { it == songTitle } &&
                (
                    normArtists.isEmpty() ||
                        isUnknown(artist) ||
                        normArtists.any { artistName ->
                            normalize(song.singers).contains(artistName) ||
                                artistName.contains(normalize(song.singers.substringBefore('/')))
                        }
                    )
        }
        val loose = songs.filterNot { it in strict }

        fun byDuration(pool: List<QqSong>): List<QqSong> =
            if (durationSec > 0) pool.sortedBy { abs(it.intervalSec - durationSec) } else pool

        // 去掉 mid 重复（同一首歌可能在两个池子里都出现）
        return (byDuration(strict) + byDuration(loose)).distinctBy { it.mid }
    }

    // ------------------------------------------------------------------ 工具

    /**
     * 取数字歌曲 ID（QRC 取词用）：兼容字符串 / 数字两种字段形态，优先 `songid`，没有再看 `id`。
     * 联想搜索只有 `id` 字符串；旧版全量搜索两种字段都出现过；单曲详情是 `id`。解析不到返回 0。
     */
    private fun readSongId(item: JSONObject): Long {
        for (key in SONG_ID_KEYS) {
            val value = item.opt(key) ?: continue
            val id = when (value) {
                is Number -> value.toLong()
                is String -> value.trim().toLongOrNull()
                else -> null
            }
            if (id != null && id > 0L) return id
        }
        return 0L
    }

    /** QQ 音乐部分接口会把 `[00:12.34]` 转义成 `[00&#58;12.34]`，这里还原。 */
    internal fun decodeEntities(text: String): String {
        if (!text.contains('&')) return text
        var result = numericEntity.replace(text) { match ->
            match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value
        }
        result = result
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
        return result
    }

    /** 少数情况下接口返回 base64 编码的歌词，这里做一次兜底解码。 */
    private fun maybeDecodeBase64(value: String): String {
        val trimmed = value.trim()
        if (trimmed.contains('[')) return trimmed
        if (trimmed.length < 40 || trimmed.any { it.isWhitespace() }) return trimmed
        if (!trimmed.matches(base64Pattern)) return trimmed
        return runCatching {
            String(Base64.decode(trimmed, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrDefault(trimmed)
    }

    private fun isUnknown(value: String): Boolean =
        value.isBlank() || value.contains("未知") || value.equals("unknown", true)

    internal fun normalize(value: String): String =
        value.lowercase().replace(Regex("[\\s\\p{Punct}·・、，。（）()\\[\\]【】《》!?.,'\"-]"), "")

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private val numericEntity = Regex("&#(\\d{1,5});")
    private val base64Pattern = Regex("^[A-Za-z0-9+/=\\r\\n]+$")
    private val SONG_ID_KEYS = arrayOf("songid", "id")
}
