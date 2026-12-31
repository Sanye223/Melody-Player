package com.melody.player.data.lyrics

import com.melody.player.data.model.Lyrics
import com.melody.player.data.model.LyricsQuery

/**
 * 逐字歌词源统一返回结果。
 *
 * [WordLyricHit.rawText] 必须是**明文**且可被再次解析的歌词文本（TTML / YRC / 解密后的 QRC / 解密后的 KRC），
 * 以便写入缓存、手动选择后落盘以及备份恢复时不需要再走一次网络。
 * [WordLyricHit.lyrics] 必须至少有一行带真实逐字时间（`lyrics.hasWordTiming == true`）。
 */
data class WordLyricHit(
    val lyrics: Lyrics,
    val provider: String,
    val matched: String,
    val rawText: String,
)

/** 逐字歌词源（AMLL / 网易云 YRC / QQ QRC / 酷狗 KRC）的统一获取结果。 */
sealed interface WordLyricFetchResult {
    data class Found(val hit: WordLyricHit) : WordLyricFetchResult
    data object NotFound : WordLyricFetchResult
    data class Failed(val message: String, val isNetwork: Boolean = false) : WordLyricFetchResult
}

/** 手动搜索面板里逐字源返回的一条候选（[text] 为可直接落盘并再次解析的明文）。 */
data class WordLyricCandidate(
    val id: String,
    val provider: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationSec: Int,
    val text: String,
    val lyrics: Lyrics,
)

/** 逐字歌词源的统一入口，便于仓库层按固定优先级尝试。 */
interface WordLyricClient {
    /** 自动取词：返回命中（[WordLyricHit.lyrics] 必须带逐字时间）、未找到或失败。 */
    suspend fun fetch(query: LyricsQuery): WordLyricFetchResult

    /** 手动搜索：返回若干带逐字时间的候选。 */
    suspend fun searchCandidates(query: LyricsQuery): List<WordLyricCandidate>
}
