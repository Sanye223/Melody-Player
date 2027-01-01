package com.melody.player.data.model

import android.content.Context
import android.net.Uri

/**
 * 一首本地歌曲。全部字段来自 MediaStore，不依赖任何网络接口。
 */
data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val artistId: Long,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val path: String?,
    val uriString: String,
    val dateAdded: Long,
) {
    val uri: Uri get() = Uri.parse(uriString)
    val artworkUri: Uri get() = ArtworkUris.forAlbum(albumId)
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val year: Int,
    val tracks: List<Track>,
) {
    val artworkUri: Uri get() = ArtworkUris.forAlbum(id)
}

data class Artist(
    val id: Long,
    val name: String,
    val tracks: List<Track>,
    val albumCount: Int,
) {
    /**
     * 艺术家图片（自定义图 > 在线缓存 > 专辑封面兜底由界面层的 ArtistArt 处理）。
     * 这里返回的是艺术家图片专用 Uri，不再固定指向第一首曲目的专辑封面。
     */
    val artworkUri: Uri?
        get() = ArtworkUris.forArtist(
            com.melody.player.data.artists.ArtistImageKey.forName(name),
        )
}

/** 一个逐字 / 逐词的音节（AMLL TTML 里的 span），时间单位毫秒。 */
data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

/** 背景和声（TTML `ttm:role="x-bg"`）：可以是整行，也可以逐字。 */
data class LyricBackground(
    val startMs: Long = -1L,
    val endMs: Long = -1L,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val translation: String? = null,
    val roman: String? = null,
)

/**
 * 一行歌词。[timeMs] 为 -1 表示没有时间轴（纯文本歌词）。
 *
 * 只有 AMLL TTML 逐字歌词才会填 [endMs] / [words] / [translation] 等扩展字段；
 * 现有 LRC 解析仍只填 [timeMs] 与 [text]，默认值保证旧逻辑与旧测试不受影响。
 */
data class LyricLine(
    val timeMs: Long,
    val text: String,
    /** 行结束时间（毫秒），未知为 -1。 */
    val endMs: Long = -1L,
    /** 逐字 / 逐词音节；为空表示只有行级时间轴。 */
    val words: List<LyricWord> = emptyList(),
    /** 翻译（优先中文）。 */
    val translation: String? = null,
    /** 音译 / 罗马音。 */
    val roman: String? = null,
    /** 背景和声。 */
    val backgrounds: List<LyricBackground> = emptyList(),
    /** 演唱者标识（TTML 的 `ttm:agent`，例如 v1 / v2）。 */
    val agent: String? = null,
) {
    /** 这一行是否带逐字（逐词）时间轴。 */
    val hasWordTiming: Boolean get() = words.isNotEmpty()
}

data class Lyrics(
    val lines: List<LyricLine>,
    val synced: Boolean,
) {
    /** 是否有任意一行带逐字时间轴。 */
    val hasWordTiming: Boolean get() = lines.any { it.words.isNotEmpty() }

    /** 二分查找当前播放时间对应的歌词行下标，找不到返回 -1。 */
    fun indexAt(positionMs: Long): Int {
        if (!synced || lines.isEmpty()) return -1
        var low = 0
        var high = lines.size - 1
        var result = -1
        while (low <= high) {
            val mid = (low + high) / 2
            if (lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}

/** 歌词来源：手动导入 / 同名 .lrc 文件 / 内嵌歌词 / 在线歌词库 / 没有找到。 */
enum class LyricsSource(val label: String?) {
    /** 用户在歌词页通过系统文件选择器手动导入的歌词（显式导入，优先级最高）。 */
    MANUAL("手动导入的歌词"),

    /** 用户在歌词搜索弹层里手动选中的歌词（同样按曲目保存为覆盖）。 */
    MANUAL_SELECTED("手动选择的歌词"),

    /** 与音频同目录、同名的 .lrc。 */
    LOCAL_FILE("本地歌词文件"),

    /** 音频文件内嵌的歌词标签。 */
    EMBEDDED("内嵌歌词"),

    /** 在线歌词库（QQ 音乐 / LRCLIB）。 */
    ONLINE("在线歌词"),

    NONE(null),
}

data class LyricsResult(
    val lyrics: Lyrics?,
    val source: LyricsSource,
    /** 在线歌词命中的曲目信息，例如 "稻香 - 周杰伦"，用于界面提示。 */
    val matched: String? = null,
    /** 命中该歌词的数据源，例如 "QQ音乐" / "LRCLIB"。 */
    val provider: String? = null,
    /** 失败原因（网络异常等），仅在 [lyrics] 为空时有意义。 */
    val message: String? = null,
) {
    val isEmpty: Boolean get() = lyrics == null || lyrics.lines.isEmpty()

    /**
     * 歌词来源行展示的文案：
     * - 手动导入 / 本地 / 内嵌直接使用枚举文案；
     * - 在线来源附带命中的数据源与命中的曲目（如 `QQ音乐 · 稻香 - 周杰伦`）；
     * - [LyricsSource.NONE] 返回 null（不展示来源行）。
     */
    val sourceLabel: String?
        get() = when (source) {
            LyricsSource.NONE -> null
            LyricsSource.ONLINE -> buildString {
                append(provider?.takeIf { it.isNotBlank() } ?: "在线歌词")
                matched?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
            }
            else -> source.label
        }
}

/**
 * 歌词时间偏移的纯计算：正数 = 歌词延后（同一进度下标得更晚的歌词行）。
 *
 * - 有效播放位置 = 当前进度 + offsetMs，用来定位当前行、决定滚动焦点；
 * - 点击某行歌词时 seek 到 `line.timeMs - offsetMs`（夹取 >= 0），
 *   这样 seek 完成后按 `progress + offsetMs` 计算，正好回到被点击的那一行。
 *
 * 不依赖 Android，可在 JVM 单元测试里直接覆盖。
 */
object LyricTiming {

    /** 有效播放位置：进度 + 偏移（偏移为负时结果可以为负，表示还没到第一句歌词）。 */
    fun effectivePositionMs(positionMs: Long, offsetMs: Int): Long = positionMs + offsetMs

    /** 点击某行歌词时要 seek 到的播放进度：行时间 - 偏移，夹取不小于 0。 */
    fun seekTargetMs(lineTimeMs: Long, offsetMs: Int): Long =
        (lineTimeMs - offsetMs).coerceAtLeast(0L)

    /** 当前播放进度对应的歌词行下标（纯文本 / 未到第一句时返回 -1）。 */
    fun activeIndexAt(lyrics: Lyrics, positionMs: Long, offsetMs: Int): Int =
        lyrics.indexAt(effectivePositionMs(positionMs, offsetMs))

    /**
     * 来源行里的偏移提示：偏移为 0 时返回 null（不显示），否则返回带符号的秒数，
     * 例如 `+0.5s` / `-1s` / `+1.5s`。界面显示为 `偏移 +0.5s`。
     */
    fun formatOffset(offsetMs: Int): String? {
        if (offsetMs == 0) return null
        val sign = if (offsetMs > 0) "+" else "-"
        val total = kotlin.math.abs(offsetMs.toLong())
        val seconds = total / 1000L
        val millis = total % 1000L
        val fraction = when {
            millis == 0L -> ""
            millis % 100L == 0L -> ".${millis / 100L}"
            else -> "." + millis.toString().padStart(3, '0').trimEnd('0')
        }
        return "$sign$seconds${fraction}s"
    }
}

/** 查询一次歌词所需的上下文信息。 */
data class LyricsQuery(
    val id: Long,
    val path: String?,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
)

/**
 * 专辑封面统一走应用自己的 ContentProvider（content://<package>.artwork/album/<albumId>），
 * 这样 Coil 与 Media3 的播放通知都能用同一个 Uri 取到封面。
 */
object ArtworkUris {
    private var authority: String = ""

    fun init(context: Context) {
        authority = "${context.packageName}.artwork"
    }

    /**
     * @param version 在线补全成功后递增，用 query 参数把 Coil 的缓存 key 换掉，
     *                否则它会一直返回上一轮"没有封面"的结果。
     */
    fun forAlbum(albumId: Long, version: Int = 0): Uri = Uri.parse(
        if (version <= 0) "content://$authority/album/$albumId"
        else "content://$authority/album/$albumId?v=$version"
    )

    /**
     * 艺术家图片：content://<package>.artwork/artist/<key>。
     *
     * @param key [com.melody.player.data.artists.ArtistImageKey.forName] 生成的稳定键
     * @param version 图片文件修改时间（毫秒）；图片变化后换掉 Coil 的缓存 key。
     */
    fun forArtist(key: String, version: Long = 0L): Uri = Uri.parse(
        if (version <= 0L) "content://$authority/artist/$key"
        else "content://$authority/artist/$key?v=$version"
    )
}
