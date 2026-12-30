package com.melody.player.data.lyrics

import com.melody.player.data.LyricRepository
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
)

data class LyricsSearchOutcome(
    val candidates: List<LyricsCandidate>,
    val qqError: String? = null,
    val lrclibError: String? = null,
) {
    val message: String?
        get() = when {
            candidates.isNotEmpty() -> null
            qqError != null && lrclibError != null -> "在线歌词搜索失败，请检查网络后重试"
            qqError != null -> qqError
            lrclibError != null -> lrclibError
            else -> "没有找到匹配的歌词"
        }
}

/**
 * 手动搜索歌词：同时查询 QQ 音乐与 LRCLIB，把两边结果整理成统一候选列表。
 * 手动搜索是明确的联网操作，不受“在线歌词”开关限制。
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
                    val parsed = LyricRepository.parseLrc(text) ?: return@mapIndexedNotNull null
                    LyricsCandidate(
                        id = "qq:${song.mid}",
                        provider = QqMusicClient.label,
                        title = song.name,
                        artist = song.singers,
                        album = song.album,
                        durationSec = song.intervalSec,
                        hasSync = parsed.synced,
                        text = text,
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
                        val parsed = LyricRepository.parseLrc(text) ?: return@mapNotNull null
                        LyricsCandidate(
                            id = "lrclib:${record.id}",
                            provider = LrclibClient.label,
                            title = record.trackName,
                            artist = record.artistName,
                            album = record.albumName,
                            durationSec = record.durationSec,
                            hasSync = parsed.synced,
                            text = text,
                        )
                    }
                    .take(LRCLIB_LIMIT)
                    .toList()
            }
        }

        val qqResult = qqJob.await()
        val lrclibResult = lrclibJob.await()
        val qqCandidates = qqResult.getOrNull().orEmpty()
        val lrclibCandidates = lrclibResult.getOrNull().orEmpty()
        val combined = (qqCandidates + lrclibCandidates)
            .distinctBy { it.provider to it.id }
        LyricsSearchOutcome(
            candidates = LyricsSearchLogic.rank(combined, cleanTitle, cleanArtist, durationSec),
            qqError = qqResult.exceptionOrNull()?.let { it.message ?: "QQ音乐搜索失败" },
            lrclibError = lrclibResult.exceptionOrNull()?.let { it.message ?: "LRCLIB 搜索失败" },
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
            compareBy<LyricsCandidate> { if (it.hasSync) 0 else 1 }
                .thenBy { matchScore(it, normTitle, normArtist) }
                .thenBy {
                    if (durationSec > 0 && it.durationSec > 0) {
                        abs(it.durationSec - durationSec)
                    } else {
                        Int.MAX_VALUE
                    }
                }
                .thenBy { if (it.provider == QqMusicClient.label) 0 else 1 }
                .thenBy { it.title.lowercase() },
        )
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
