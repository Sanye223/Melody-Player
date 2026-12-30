package com.melody.player.data

import com.melody.player.data.model.Track
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlin.math.abs

/** M3U 里的一条歌曲记录：播放位置 + 可选的 #EXTINF 元数据。 */
data class M3uEntry(
    val location: String,
    val title: String? = null,
    val artist: String? = null,
    val durationSec: Int? = null,
)

data class M3uPlaylist(
    val name: String? = null,
    val entries: List<M3uEntry> = emptyList(),
)

data class M3uMatchResult(
    val trackIds: List<Long>,
    val totalEntries: Int,
    val matchedCount: Int,
    val duplicateCount: Int,
    val unmatchedCount: Int,
) {
    val skippedCount: Int get() = duplicateCount + unmatchedCount
}

/**
 * M3U / M3U8 歌单的解析、匹配与导出纯逻辑。
 *
 * 不依赖 Android Context，JVM 单测直接覆盖；文件读写见 [M3uRepository]。
 */
object M3uCodec {

    const val MAX_BYTES = 2 * 1024 * 1024

    /** 解码 M3U 文本：UTF-8 严格解码，失败回退 GB18030，去掉 BOM。 */
    fun decodeBytes(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        val utf8 = runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        }.getOrNull()
        val fallback = if (utf8 == null) {
            runCatching { String(bytes, Charset.forName("GB18030")) }.getOrNull()
        } else {
            null
        }
        val text = utf8 ?: fallback ?: return null
        return text.removePrefix("\uFEFF")
    }

    fun parse(text: String): M3uPlaylist {
        var playlistName: String? = null
        val entries = ArrayList<M3uEntry>()
        var pendingTitle: String? = null
        var pendingArtist: String? = null
        var pendingDuration: Int? = null

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                val upper = line.uppercase()
                when {
                    upper.startsWith("#PLAYLIST:") -> {
                        playlistName = line.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                    }

                    upper.startsWith("#EXTINF:") -> {
                        val parsed = parseExtInf(line.substringAfter(':'))
                        pendingDuration = parsed?.durationSec
                        pendingTitle = parsed?.title
                        pendingArtist = parsed?.artist
                    }
                }
                continue
            }
            entries += M3uEntry(
                location = line,
                title = pendingTitle,
                artist = pendingArtist,
                durationSec = pendingDuration,
            )
            pendingTitle = null
            pendingArtist = null
            pendingDuration = null
        }
        return M3uPlaylist(name = playlistName, entries = entries)
    }

    internal data class ExtInf(
        val durationSec: Int?,
        val title: String?,
        val artist: String?,
    )

    internal fun parseExtInf(raw: String): ExtInf? {
        val comma = raw.indexOf(',')
        val head = if (comma >= 0) raw.substring(0, comma) else raw
        val display = if (comma >= 0) raw.substring(comma + 1).trim() else ""
        val duration = head.trim().split(Regex("\\s+")).firstOrNull()?.toIntOrNull()
        if (display.isEmpty()) return ExtInf(duration, null, null)
        val separator = display.indexOf(" - ")
        return if (separator > 0) {
            val artist = display.substring(0, separator).trim().takeIf { it.isNotEmpty() }
            val title = display.substring(separator + 3).trim().takeIf { it.isNotEmpty() }
            ExtInf(duration, title, artist)
        } else {
            ExtInf(duration, display, null)
        }
    }

    /**
     * 把 M3U 条目匹配到本地媒体库。
     *
     * 匹配顺序：绝对路径（规范化）→ content URI → 文件名唯一 → #EXTINF 标题 + 艺术家
     * （必要时用时长 ±2 秒消歧）。重复曲目只保留第一次出现；未匹配条目跳过并计数。
     */
    fun match(playlist: M3uPlaylist, tracks: List<Track>): M3uMatchResult {
        val byPath = HashMap<String, Track>()
        val byPathLower = HashMap<String, Track>()
        val byUri = HashMap<String, Track>()
        val byFileName = HashMap<String, MutableList<Track>>()

        tracks.forEach { track ->
            track.path?.takeIf { it.isNotBlank() }?.let { path ->
                val normalized = normalizePath(path)
                byPath.putIfAbsent(normalized, track)
                byPathLower.putIfAbsent(normalized.lowercase(), track)
                fileNameOf(path)?.let { name ->
                    byFileName.getOrPut(name.lowercase()) { ArrayList() }.add(track)
                }
            }
            track.uriString.takeIf { it.isNotBlank() }?.let { uri ->
                byUri.putIfAbsent(uri.trim(), track)
            }
        }

        val matchedIds = ArrayList<Long>()
        val seen = HashSet<Long>()
        var duplicates = 0
        var unmatched = 0

        playlist.entries.forEach { entry ->
            val track = matchEntry(entry, byPath, byPathLower, byUri, byFileName, tracks)
            if (track == null) {
                unmatched++
            } else if (seen.add(track.id)) {
                matchedIds += track.id
            } else {
                duplicates++
            }
        }

        return M3uMatchResult(
            trackIds = matchedIds,
            totalEntries = playlist.entries.size,
            matchedCount = matchedIds.size,
            duplicateCount = duplicates,
            unmatchedCount = unmatched,
        )
    }

    private fun matchEntry(
        entry: M3uEntry,
        byPath: Map<String, Track>,
        byPathLower: Map<String, Track>,
        byUri: Map<String, Track>,
        byFileName: Map<String, List<Track>>,
        tracks: List<Track>,
    ): Track? {
        val location = entry.location.trim()
        if (location.isEmpty()) return null

        if (location.startsWith("content://", ignoreCase = true)) {
            byUri[location]?.let { return it }
        }

        val normalized = normalizePath(location)
        byPath[normalized]?.let { return it }
        byPathLower[normalized.lowercase()]?.let { return it }

        fileNameOf(location)?.lowercase()?.let { name ->
            val candidates = byFileName[name].orEmpty()
            if (candidates.size == 1) return candidates[0]
        }

        val wantedTitle = entry.title?.let(::normalizeText)?.takeIf { it.isNotEmpty() } ?: return null
        val wantedArtist = entry.artist?.let(::normalizeText)?.takeIf { it.isNotEmpty() }
        var candidates = tracks.filter { track ->
            normalizeText(track.title) == wantedTitle &&
                (wantedArtist == null || normalizeText(track.artist) == wantedArtist)
        }
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates[0]

        val durationSec = entry.durationSec
        if (durationSec != null && durationSec >= 0) {
            val byDuration = candidates.filter { track ->
                track.durationMs > 0L &&
                    abs(track.durationMs / 1000L - durationSec.toLong()) <= 2L
            }
            if (byDuration.size == 1) return byDuration[0]
            if (byDuration.isNotEmpty()) candidates = byDuration
        }
        return candidates.singleOrNull()
    }

    fun encode(playlistName: String, tracks: List<Track>): String = buildString {
        append("#EXTM3U\n")
        append("#PLAYLIST:").append(sanitizeLine(playlistName).ifBlank { "Melody Player" }).append('\n')
        tracks.forEach { track ->
            val seconds = if (track.durationMs > 0L) track.durationMs / 1000L else -1L
            val artist = sanitizeLine(track.artist)
            val title = sanitizeLine(track.title)
            append("#EXTINF:").append(seconds).append(',')
            if (artist.isNotBlank()) append(artist).append(" - ")
            append(title).append('\n')
            val location = track.path?.takeIf { it.isNotBlank() } ?: track.uriString
            append(sanitizeLine(location)).append('\n')
        }
    }

    fun exportFileName(playlistName: String): String {
        val trimmed = playlistName.trim()
        val withoutExtension = when {
            trimmed.endsWith(".m3u8", ignoreCase = true) -> trimmed.dropLast(5)
            trimmed.endsWith(".m3u", ignoreCase = true) -> trimmed.dropLast(4)
            else -> trimmed
        }
        val base = withoutExtension
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim('.', ' ')
            .ifBlank { "playlist" }
        return "$base.m3u"
    }

    fun uniquePlaylistName(baseName: String, existingNames: Collection<String>): String {
        val base = baseName.trim().ifBlank { "导入的歌单" }
        val used = existingNames.map { it.trim().lowercase() }.toSet()
        if (base.lowercase() !in used) return base
        var index = 2
        while (true) {
            val candidate = "$base ($index)"
            if (candidate.lowercase() !in used) return candidate
            index++
        }
    }

    private fun normalizePath(path: String): String =
        path.trim().replace('\\', '/').replace(Regex("/+"), "/").removeSuffix("/")

    private fun normalizeText(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun fileNameOf(location: String): String? {
        val trimmed = location.trim().substringBefore('?').substringBefore('#')
        val raw = trimmed.substringAfterLast('/').takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(raw)
    }

    private fun sanitizeLine(value: String): String =
        value.replace('\r', ' ').replace('\n', ' ').trim()
}
