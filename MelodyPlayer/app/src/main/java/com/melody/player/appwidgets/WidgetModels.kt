package com.melody.player.appwidgets

/**
 * 桌面小组件展示所需的最后一帧播放快照。
 *
 * 纯 Kotlin 数据对象（不依赖 Android），可以在 JVM 单元测试里直接构造与比较。
 * [hasTrack] 为 false 或快照为 null 时，小组件显示「未在播放」占位。
 */
data class WidgetSnapshot(
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val isPlaying: Boolean,
    val hasTrack: Boolean = true,
) {
    /** 只有存在曲目且专辑 id 有效时才尝试加载封面。 */
    val hasArtwork: Boolean get() = hasTrack && albumId != 0L
}

/**
 * 一次「状态变更」：给出新快照，或要求清空持久化快照（显示占位）。
 * 用于合并后台任务里排队中的多次刷新请求：较新的状态变更覆盖旧的；
 * 若新请求只是要求强制重绘（既无新快照也不清空），则保留旧的待生效状态变更。
 */
data class WidgetStateChange(
    val snapshot: WidgetSnapshot? = null,
    val clearSaved: Boolean = false,
) {
    val hasChange: Boolean get() = snapshot != null || clearSaved

    fun mergedWith(newer: WidgetStateChange): WidgetStateChange =
        if (newer.hasChange) newer else this
}

/**
 * 小组件的纯逻辑辅助：文案拼接、刷新去重 key、圆形样式的尺寸取舍。
 * 不涉及 RemoteViews / Android 资源，方便单独做单元测试。
 */
object WidgetLogic {

    const val SUBTITLE_SEPARATOR = " · "
    const val EMPTY_STATE_KEY = "empty"

    /** 圆形样式高度达到该值（dp）才显示标题/艺术家，默认 2x2 尺寸不显示。 */
    const val CIRCLE_TITLE_MIN_HEIGHT_DP = 160

    /** 显示标题时给文字预留的高度（dp）。 */
    const val CIRCLE_TITLE_RESERVED_DP = 46

    /** 圆形封面的内边距（dp）。 */
    const val CIRCLE_PADDING_DP = 12
    const val CIRCLE_MIN_ART_DP = 48

    /** 副标题：`艺术家 · 专辑`，任一为空时自动省略分隔符。 */
    fun subtitle(artist: String, album: String): String =
        listOf(artist.trim(), album.trim())
            .filter { it.isNotEmpty() }
            .joinToString(SUBTITLE_SEPARATOR)

    /** 标题为空（标签缺失）时退回 [fallback]。 */
    fun displayTitle(title: String, fallback: String): String = title.trim().ifEmpty { fallback }

    /** 副标题为空时退回 [fallback]；为空字符串则保持为空（不显示）。 */
    fun displaySubtitle(artist: String, album: String, fallback: String): String =
        subtitle(artist, album).ifEmpty { fallback }

    /**
     * 刷新去重 key：标题/艺术家/专辑/专辑 id/播放态任意变化都会换 key。
     * 进度位置、连接状态等不参与 key，避免 250ms ticker 触发无意义的小组件刷新。
     */
    fun stateKey(snapshot: WidgetSnapshot?): String {
        if (snapshot == null || !snapshot.hasTrack) return EMPTY_STATE_KEY
        return buildString {
            append(snapshot.title)
            append('\u0000')
            append(snapshot.artist)
            append('\u0000')
            append(snapshot.album)
            append('\u0000')
            append(snapshot.albumId)
            append('\u0000')
            append(if (snapshot.isPlaying) "1" else "0")
        }
    }

    /**
     * 只有「控制器已连接」且「确实有当前曲目」时，小组件按钮才执行播放控制。
     * 进程被杀后只剩持久化快照（未连接 / 无当前曲）时，按钮改为打开 App。
     */
    fun isLivePlayback(connected: Boolean, hasCurrentTrack: Boolean): Boolean =
        connected && hasCurrentTrack

    /** 圆形小组件是否显示标题/艺术家（拉高到 160dp 以上才显示）。 */
    fun shouldShowCircleTitle(heightDp: Int): Boolean = heightDp >= CIRCLE_TITLE_MIN_HEIGHT_DP

    /** 圆形封面目标直径（dp）：扣掉外边距；显示标题时再给文字区留出高度。 */
    fun circleArtworkSizeDp(widthDp: Int, heightDp: Int): Int {
        val reserve = if (shouldShowCircleTitle(heightDp)) CIRCLE_TITLE_RESERVED_DP else 0
        return (minOf(widthDp, heightDp - reserve) - CIRCLE_PADDING_DP)
            .coerceAtLeast(CIRCLE_MIN_ART_DP)
    }
}
