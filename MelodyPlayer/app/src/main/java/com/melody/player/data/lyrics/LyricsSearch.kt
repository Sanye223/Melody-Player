package com.melody.player.data.lyrics

import com.melody.player.data.LyricRepository
import com.melody.player.data.model.LyricsQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs

/** 歌词搜索弹层里的一条候选。 */
data class LyricsCandidate(
    val id: String,
    val provider: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationSec: Int,
    val hasSync: Boolean,
    val text: String,
    /** 是否带真实逐字时间轴（TTML / YRC / QRC / KRC / 增强 LRC）。 */
    val hasWordTiming: Boolean = false,
)

data class LyricsSearchOutcome(
    val candidates: List<LyricsCandidate>,
    val qqError: String? = null,
    val lrclibError: String? = null,
    val otherErrors: List<String> = emptyList(),
) {
    val message: String?
        get() = when {
            candidates.isNotEmpty() -> null
            otherErrors.isNotEmpty() -> otherErrors.joinToString("；")
            qqError != null && lrclibError != null -> "在线歌词搜索失败，请检查网络后重试"
            qqError != null -> qqError
            lrclibError != null -> lrclibError
            else -> "没有找到匹配的歌词"
        }
}

/**
 * 手动搜索歌词：并行查询逐字源（AMLL / 网易云 YRC / QQ QRC / 酷狗 KRC）与行级源（QQ 音乐 / LRCLIB），
 * 把各方结果整理成统一候选列表（逐字候选排在前面）。手动搜索是明确的联网操作，不受“在线歌词”开关限制。
 */
object LyricsSearch {

    private const val QQ_LIMIT = 6
    private const val LRCLIB_LIMIT = 8

    suspend fun search(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
    ): LyricsSearchOutcome = coroutineScope {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val durationSec = (durationMs / 1000L).toInt()
        val query = LyricsQuery(
            id = 0L,
            path = null,
            title = cleanTitle,
            artist = cleanArtist,
            album = album,
            durationMs = durationMs,
        )

        val qqJob = async {
            runCatching {
                val songs = QqMusicClient.searchByMeta(
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = album.orEmpty(),
                    limit = QQ_LIMIT,
                    withDetails = true,
                )
                val lyrics = coroutineScope {
                    songs.map { song ->
                        async {
                            runCatching { QqMusicClient.fetchLyric(song.mid) }.getOrNull()
                        }
                    }.awaitAll()
                }
                songs.mapIndexedNotNull { index, song ->
                    val text = lyrics.getOrNull(index)?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                    val parsed = LyricRepository.parseAny(text) ?: return@mapIndexedNotNull null
                    LyricsCandidate(
                        id = "qq:${song.mid}",
                        provider = QqMusicClient.label,
                        title = song.name,
                        artist = song.singers,
                        album = song.album,
                        durationSec = song.intervalSec,
                        hasSync = parsed.synced,
                        text = text,
                        hasWordTiming = parsed.hasWordTiming,
                    )
                }
            }
        }
        val lrclibJob = async {
            runCatching {
                LrclibClient.search(
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = album,
                    durationSec = durationSec,
                ).asSequence()
                    .filter { !it.instrumental }
                    .mapNotNull { record ->
                        val text = record.bestText?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val parsed = LyricRepository.parseAny(text) ?: return@mapNotNull null
                        LyricsCandidate(
                            id = "lrclib:${record.id}",
                            provider = LrclibClient.label,
                            title = record.trackName,
                            artist = record.artistName,
                            album = record.albumName,
                            durationSec = record.durationSec,
                            hasSync = parsed.synced,
                            text = text,
                            hasWordTiming = parsed.hasWordTiming,
                        )
                    }
                    .take(LRCLIB_LIMIT)
                    .toList()
            }
        }
        val amllJob = async { runCatching { AmllTtmlClient.searchCandidates(query) } }
        val yrcJob = async { runCatching { NeteaseYrcClient.searchCandidates(query) } }
        val qrcJob = async { runCatching { QqQrcClient.searchCandidates(query) } }
        val krcJob = async { runCatching { KugouKrcClient.searchCandidates(query) } }

        val qqResult = qqJob.await()
        val lrclibResult = lrclibJob.await()
        val wordResults = listOf(
            amllJob.await() to "AMLL",
            yrcJob.await() to "网易云",
            qrcJob.await() to "QQ QRC",
            krcJob.await() to "酷狗",
        )
        val qqCandidates = qqResult.getOrNull().orEmpty()
        val lrclibCandidates = lrclibResult.getOrNull().orEmpty()
        val wordCandidates = wordResults.flatMap { (result, _) ->
            result.getOrNull().orEmpty().mapNotNull { candidate ->
                val lyrics = candidate.lyrics
                if (!lyrics.hasWordTiming) return@mapNotNull null
                LyricsCandidate(
                    id = candidate.id,
                    provider = candidate.provider,
                    title = candidate.title,
                    artist = candidate.artist,
                    album = candidate.album,
                    durationSec = candidate.durationSec,
                    hasSync = true,
                    text = candidate.text,
                    hasWordTiming = true,
                )
            }
        }
        val combined = (wordCandidates + qqCandidates + lrclibCandidates)
            .distinctBy { it.provider to it.id }
        val otherErrors = wordResults.mapNotNull { (result, name) ->
            result.exceptionOrNull()?.let { "$name 逐字歌词搜索失败" }
        }
        LyricsSearchOutcome(
            candidates = LyricsSearchLogic.rank(combined, cleanTitle, cleanArtist, durationSec),
            qqError = qqResult.exceptionOrNull()?.let { it.message ?: "QQ音乐搜索失败" },
            lrclibError = lrclibResult.exceptionOrNull()?.let { it.message ?: "LRCLIB 搜索失败" },
            otherErrors = otherErrors,
        )
    }
}

/** 歌词候选排序的纯逻辑，便于 JVM 单测。 */
object LyricsSearchLogic {

    fun rank(
        candidates: List<LyricsCandidate>,
        queryTitle: String,
        queryArtist: String,
        durationSec: Int,
    ): List<LyricsCandidate> {
        val normTitle = normalize(queryTitle)
        val normArtist = normalize(queryArtist)
        return candidates.sortedWith(
            compareBy<LyricsCandidate> {
                when {
                    it.hasWordTiming -> 0
                    it.hasSync -> 1
                    else -> 2
                }
            }
                .thenBy { matchScore(it, normTitle, normArtist) }
                // 逐字候选先按来源优先级（AMLL → 网易云 → QQ → 酷狗）排，再按时长接近度；
                // AMLL Hub 候选不带时长（0），不能因此被排到最后。行级候选仍按时长接近度优先。
                .thenBy { if (it.hasWordTiming) providerPriority(it) else 0 }
                .thenBy {
                    if (durationSec > 0 && it.durationSec > 0) {
                        abs(it.durationSec - durationSec)
                    } else {
                        Int.MAX_VALUE
                    }
                }
                .thenBy { providerPriority(it) }
                .thenBy { it.title.lowercase() },
        )
    }

    private fun providerPriority(candidate: LyricsCandidate): Int = when {
        candidate.hasWordTiming -> when {
            candidate.provider.contains("AMLL") -> 0
            candidate.provider.contains("网易云") -> 1
            candidate.provider.contains("QQ QRC") -> 2
            candidate.provider.contains("酷狗") -> 3
            else -> 4
        }
        candidate.provider == QqMusicClient.label -> 0
        candidate.provider == LrclibClient.label -> 1
        else -> 2
    }

    private fun matchScore(candidate: LyricsCandidate, normTitle: String, normArtist: String): Int {
        val title = normalize(candidate.title)
        val artist = normalize(candidate.artist)
        var score = 0
        if (normTitle.isNotEmpty()) {
            if (title == normTitle) score -= 2 else if (title.contains(normTitle) || normTitle.contains(title)) score -= 1
        }
        if (normArtist.isNotEmpty()) {
            if (artist == normArtist) score -= 2 else if (artist.contains(normArtist) || normArtist.contains(artist)) score -= 1
        }
        return score
    }

    private fun normalize(value: String): String =
        value.trim().lowercase()
            .replace(Regex("[\\s\\p{Punct}·・、，。（）()\\[\\]【】《》!?.,'\"-]"), "")
}
