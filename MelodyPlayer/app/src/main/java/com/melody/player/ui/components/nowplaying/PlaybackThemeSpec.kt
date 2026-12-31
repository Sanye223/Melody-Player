package com.melody.player.ui.components.nowplaying

import com.melody.player.playback.QueueItem
import kotlin.math.sin

/**
 * 播放页外观的「参数表 + 纯逻辑」。
 *
 * 12 套播放页主题共用一套骨架，差异全部收敛成 [PlaybackThemeSpec] 的参数；
 * 切换动效（8 种）、轮播邻居、雪花、模糊强度也都在这里做纯计算，
 * 方便 JVM 单测直接验证（不依赖 Compose / Android 运行时）。
 */

/** 播放页布局家族：13 个主题按骨架分组，具体参数由 [PlaybackThemeSpec] 给出。 */
enum class PlaybackFamily {
    /** 默认 10 Adaptive：完整保留 2.13.3 的布局与按钮位置。 */
    Adaptive,
    /** 封面居中 + 信息在封面页内，底部 PageDots / 进度条 / 控制区。 */
    Stacked,
    /** 扁平：无圆角封面、左对齐标签、方形播放键。 */
    Flat,
    /** 圆形：圆形封面 + 进度环，标题在封面之上。 */
    Circle,
    /** 简约：纯 surface 背景，大标题在顶部，全宽方形封面。 */
    Plain,
    /** 全出血：封面铺满背景，信息/控制叠在封面上（Fit / Gradient）。 */
    FullBleed,
}

/** 最外层背景的画法。 */
enum class PlaybackBackdropKind {
    /** 原来的封面取色三段渐变（Adaptive 默认）。 */
    Gradient,
    /** 更轻的渐变（MD3）。 */
    GradientSoft,
    /** 封面模糊铺底 + 主题色遮罩。 */
    Blur,
    /** 封面取色纯色底（Color）。 */
    SolidAccent,
    /** 纯 surface 底色（Plain）。 */
    Plain,
    /** 封面铺满全屏（Fit / Gradient）。 */
    ArtFull,
}

/** 顶栏形态。 */
enum class PlaybackHeaderKind {
    /** 返回 + 居中歌名/歌手（Adaptive 原样）。 */
    CenteredTitle,
    /** 返回 + 左对齐歌名/歌手。 */
    LeadingTitle,
    /** 只有返回箭头。 */
    MinimalBack,
    /** 只有返回箭头，叠在封面上（白字）。 */
    OverlayBack,
}

/** 封面页内信息块的内容。 */
enum class PageInfoStyle {
    None,

    /** 只有歌曲信息小字（歌名/歌手在顶栏里）。 */
    TrackInfoOnly,

    /** 歌名 + 歌手 + 歌曲信息（Adaptive 原样）。 */
    TitleArtistTrackInfo,
}

/** 底部播放控制的形态。 */
enum class TransportStyle {
    /** 强调色圆形播放键（Adaptive 原样）。 */
    Fab,
    /** 白色圆形播放键（Color / Simple）。 */
    WhiteFab,
    /** 小一号的圆形播放键（Classic）。 */
    SmallFab,
    /** 无底色的图标播放键，播放键用强调色（Gradient）。 */
    IconOnly,
    /** 无底色的图标播放键，播放键用主文字色（Material / Plain）。 */
    Material,
    /** 扁平方形播放键 + 图标按钮一排（Flat）。 */
    FlatSquare,
}

/** 进度条配色倾向。 */
enum class SeekTone {
    /** 强调色（Adaptive 及多数主题）。 */
    Accent,
    /** 主文字色（Flat 等）。 */
    Ink,
    /** 封面上的白色（全出血主题）。 */
    OnArt,
}

/** Pager 下方控制区的特殊承载。 */
enum class BottomPanelKind {
    None,

    /** MD3：圆角底板包住进度条与控制区。 */
    TonalSheet,

    /** Fit：surface 面板（顶部圆角）包住信息与全部控制。 */
    SurfaceSheet,
}

/** 主题的封面槽位。 */
enum class CoverSlotKind {
    Stacked,
    FullBleed,
    Circle,
}

/** 封面外形。 */
enum class CoverShape { Rounded, Square, Circle }

/** 封面最终的摆放方式。 */
enum class CoverPlacement {
    /** 居中方形/圆形封面（尺寸由布局按可用空间算）。 */
    Centered,
    /** 圆形唱片位（Circle 主题，带进度环）。 */
    Circle,
    /** 不画封面部件，背景就是封面。 */
    FullBleed,
}

/** 根背景上的封面画法。 */
enum class ArtBackdropMode {
    None,

    /** 模糊封面铺底（模糊主题）。 */
    Blurred,

    /** 清晰封面铺满全屏（全出血家族）。 */
    FullBleed,
}

/** 全出血主题的封面遮罩。 */
enum class ArtScrim {
    None,

    /** Fit：上部浅、下部稍深，底部有面板托底。 */
    Soft,

    /** Gradient：从透明渐变到封面取色的深色。 */
    GradientFade,
}

/** 主题对封面槽位的默认要求。 */
data class CoverSlotSpec(
    val kind: CoverSlotKind,
    val cornerDp: Float = 24f,
    val shadowDp: Float = 18f,
    val horizontalPaddingDp: Float = 32f,
    val maxWidthDp: Float = 400f,
)

/** 解析后的封面外观参数。 */
data class CoverVisualSpec(
    val shape: CoverShape = CoverShape.Rounded,
    val cornerDp: Float = 24f,
    val shadowDp: Float = 18f,
    /** 是否套一层卡片容器（Card / FullCard 样式）。 */
    val card: Boolean = false,
    val cardCornerDp: Float = 22f,
    val cardPaddingDp: Float = 10f,
    val horizontalPaddingDp: Float = 32f,
    /** >= 1000 表示「铺满可用宽度」（Full / FullCard）。 */
    val maxWidthDp: Float = 400f,
    val iconFraction: Float = 0.26f,
)

/** 主题解析后的最终封面方案。 */
data class ResolvedCover(
    val placement: CoverPlacement,
    val visual: CoverVisualSpec,
    val artworkBackdrop: ArtBackdropMode = ArtBackdropMode.None,
)

/** 一套播放页主题的完整参数。 */
data class PlaybackThemeSpec(
    val id: Int,
    val name: String,
    val family: PlaybackFamily,
    val backdrop: PlaybackBackdropKind,
    val header: PlaybackHeaderKind,
    val transport: TransportStyle = TransportStyle.Fab,
    val pageInfo: PageInfoStyle = PageInfoStyle.TitleArtistTrackInfo,
    val coverSlot: CoverSlotSpec = CoverSlotSpec(CoverSlotKind.Stacked),
    val seekTone: SeekTone = SeekTone.Accent,
    val panel: BottomPanelKind = BottomPanelKind.None,
    val artScrim: ArtScrim = ArtScrim.None,
    /** 文字/图标用封面上的白色（全出血主题）。 */
    val onArtInk: Boolean = false,
    /** 纯色主题：按底色亮度自动取深/浅文字。 */
    val solidAccentInk: Boolean = false,
    /** 作品信息放在 Pager 下方（Card / Fit）。 */
    val infoBelowPager: Boolean = false,
    /** Simple：时间摘要 → 圆点 → 控制区 → 进度条 的底部排列。 */
    val simpleBottom: Boolean = false,
    /** 睡眠/收藏叠在 Pager 底部（Adaptive 原样）；false 时单独成行。 */
    val actionOverlay: Boolean = true,
    /** 封面与信息之间的间距。 */
    val coverSpacingDp: Float = 24f,
    /** 歌手行拼接专辑名（Blur 的「歌手 · 专辑」）。 */
    val showAlbumInPageInfo: Boolean = false,
)

/** 12 套主题的参数表。id 与上游 RetroMusicPlayer 的枚举编号一致（已移除 2 / 6 / 7 / 9 / 14 / 16，另缺上游空号 13）。 */
object PlaybackThemes {

    const val DEFAULT_ID = 10
    const val ADAPTIVE_ID = 10

    val all: List<PlaybackThemeSpec> = listOf(
        // 0 标准：顶栏左对齐歌名/歌手，封面下只有歌曲信息，底部 FAB 控制区。
        PlaybackThemeSpec(
            id = 0,
            name = "标准",
            family = PlaybackFamily.Stacked,
            backdrop = PlaybackBackdropKind.Gradient,
            header = PlaybackHeaderKind.LeadingTitle,
            transport = TransportStyle.Fab,
            pageInfo = PageInfoStyle.TrackInfoOnly,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 24f, shadowDp = 18f, horizontalPaddingDp = 32f, maxWidthDp = 400f),
            coverSpacingDp = 22f,
        ),
        // 1 扁平：无圆角无阴影封面，左对齐「信息 / 歌手 / 歌名」，方形播放键。
        PlaybackThemeSpec(
            id = 1,
            name = "扁平",
            family = PlaybackFamily.Flat,
            backdrop = PlaybackBackdropKind.Gradient,
            header = PlaybackHeaderKind.MinimalBack,
            transport = TransportStyle.FlatSquare,
            pageInfo = PageInfoStyle.None,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 0f, shadowDp = 0f, horizontalPaddingDp = 20f, maxWidthDp = 400f),
            seekTone = SeekTone.Ink,
            coverSpacingDp = 14f,
        ),
        // 3 简约：surface 纯底，大标题在左上，全宽方形封面，独立操作行。
        PlaybackThemeSpec(
            id = 3,
            name = "简约",
            family = PlaybackFamily.Plain,
            backdrop = PlaybackBackdropKind.Plain,
            header = PlaybackHeaderKind.MinimalBack,
            transport = TransportStyle.Fab,
            pageInfo = PageInfoStyle.None,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 0f, shadowDp = 0f, horizontalPaddingDp = 20f, maxWidthDp = 400f),
            actionOverlay = false,
            coverSpacingDp = 12f,
        ),
        // 4 模糊：封面模糊铺底，标题/歌手/「歌手 · 专辑」在封面下方。
        PlaybackThemeSpec(
            id = 4,
            name = "模糊",
            family = PlaybackFamily.Stacked,
            backdrop = PlaybackBackdropKind.Blur,
            header = PlaybackHeaderKind.LeadingTitle,
            transport = TransportStyle.Fab,
            pageInfo = PageInfoStyle.TitleArtistTrackInfo,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 24f, shadowDp = 18f, horizontalPaddingDp = 32f, maxWidthDp = 400f),
            showAlbumInPageInfo = true,
        ),
        // 5 纯色：封面取色纯底 + 白字，白色 FAB。
        PlaybackThemeSpec(
            id = 5,
            name = "纯色",
            family = PlaybackFamily.Stacked,
            backdrop = PlaybackBackdropKind.SolidAccent,
            header = PlaybackHeaderKind.LeadingTitle,
            transport = TransportStyle.WhiteFab,
            pageInfo = PageInfoStyle.TitleArtistTrackInfo,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 24f, shadowDp = 14f, horizontalPaddingDp = 32f, maxWidthDp = 400f),
            solidAccentInk = true,
        ),
        // 8 极简：顶栏左对齐，封面页内信息，时间摘要大字 + 白色 FAB，进度条收在最底。
        PlaybackThemeSpec(
            id = 8,
            name = "极简",
            family = PlaybackFamily.Stacked,
            backdrop = PlaybackBackdropKind.Gradient,
            header = PlaybackHeaderKind.LeadingTitle,
            transport = TransportStyle.WhiteFab,
            pageInfo = PageInfoStyle.TitleArtistTrackInfo,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 24f, shadowDp = 14f, horizontalPaddingDp = 32f, maxWidthDp = 400f),
            simpleBottom = true,
        ),
        // 10 自适应：默认；完整保留 2.13.3 的布局与按钮位置。
        PlaybackThemeSpec(
            id = 10,
            name = "自适应",
            family = PlaybackFamily.Adaptive,
            backdrop = PlaybackBackdropKind.Gradient,
            header = PlaybackHeaderKind.CenteredTitle,
            transport = TransportStyle.Fab,
            pageInfo = PageInfoStyle.TitleArtistTrackInfo,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 24f, shadowDp = 18f, horizontalPaddingDp = 32f, maxWidthDp = 400f),
            coverSpacingDp = 30f,
        ),
        // 11 Material：顶栏只有返回，无阴影 20dp 圆角封面，图标式播放键。
        PlaybackThemeSpec(
            id = 11,
            name = "Material",
            family = PlaybackFamily.Stacked,
            backdrop = PlaybackBackdropKind.Gradient,
            header = PlaybackHeaderKind.MinimalBack,
            transport = TransportStyle.Material,
            pageInfo = PageInfoStyle.TitleArtistTrackInfo,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 20f, shadowDp = 0f, horizontalPaddingDp = 32f, maxWidthDp = 400f),
            coverSpacingDp = 22f,
        ),
        // 12 贴合：封面铺满 Pager 区域，下方 surface 面板装信息与全部控制。
        PlaybackThemeSpec(
            id = 12,
            name = "贴合",
            family = PlaybackFamily.FullBleed,
            backdrop = PlaybackBackdropKind.ArtFull,
            header = PlaybackHeaderKind.OverlayBack,
            transport = TransportStyle.Fab,
            pageInfo = PageInfoStyle.None,
            coverSlot = CoverSlotSpec(CoverSlotKind.FullBleed),
            panel = BottomPanelKind.SurfaceSheet,
            artScrim = ArtScrim.Soft,
            onArtInk = true,
            infoBelowPager = true,
            actionOverlay = false,
            coverSpacingDp = 8f,
        ),
        // 15 圆形：标题/歌手在圆形封面之上，封面带播放进度环。
        PlaybackThemeSpec(
            id = 15,
            name = "圆形",
            family = PlaybackFamily.Circle,
            backdrop = PlaybackBackdropKind.Gradient,
            header = PlaybackHeaderKind.MinimalBack,
            transport = TransportStyle.Fab,
            pageInfo = PageInfoStyle.TitleArtistTrackInfo,
            coverSlot = CoverSlotSpec(CoverSlotKind.Circle, cornerDp = 20f, shadowDp = 12f, horizontalPaddingDp = 20f, maxWidthDp = 300f),
            coverSpacingDp = 16f,
        ),
        // 17 渐变：封面铺满，向下渐变成封面取色的深色，左对齐信息 + 图标式控制区。
        PlaybackThemeSpec(
            id = 17,
            name = "渐变",
            family = PlaybackFamily.FullBleed,
            backdrop = PlaybackBackdropKind.ArtFull,
            header = PlaybackHeaderKind.OverlayBack,
            transport = TransportStyle.IconOnly,
            pageInfo = PageInfoStyle.TitleArtistTrackInfo,
            coverSlot = CoverSlotSpec(CoverSlotKind.FullBleed),
            seekTone = SeekTone.OnArt,
            artScrim = ArtScrim.GradientFade,
            onArtInk = true,
        ),
        // 18 MD3：Material You 风；大圆角封面，底部圆角底板包住进度条与控制区。
        PlaybackThemeSpec(
            id = 18,
            name = "MD3",
            family = PlaybackFamily.Stacked,
            backdrop = PlaybackBackdropKind.GradientSoft,
            header = PlaybackHeaderKind.LeadingTitle,
            transport = TransportStyle.Fab,
            pageInfo = PageInfoStyle.TrackInfoOnly,
            coverSlot = CoverSlotSpec(CoverSlotKind.Stacked, cornerDp = 28f, shadowDp = 6f, horizontalPaddingDp = 32f, maxWidthDp = 400f),
            panel = BottomPanelKind.TonalSheet,
            coverSpacingDp = 20f,
        ),
    )

    private val byId: Map<Int, PlaybackThemeSpec> = all.associateBy { it.id }

    /** 未知 id（包括上游空号 13）回退到默认自适应主题。 */
    fun forId(id: Int): PlaybackThemeSpec = byId[id] ?: byId.getValue(DEFAULT_ID)

    val ids: List<Int> get() = all.map { it.id }
}

/** 按主题自带的封面槽位解析最终封面方案（不再叠加封面样式覆盖）。 */
fun resolveCover(theme: PlaybackThemeSpec): ResolvedCover {
    val slot = theme.coverSlot
    return when (slot.kind) {
        CoverSlotKind.Stacked -> ResolvedCover(
            placement = CoverPlacement.Centered,
            visual = CoverVisualSpec(
                shape = CoverShape.Rounded,
                cornerDp = slot.cornerDp,
                shadowDp = slot.shadowDp,
                horizontalPaddingDp = slot.horizontalPaddingDp,
                maxWidthDp = slot.maxWidthDp,
            ),
            artworkBackdrop = ArtBackdropMode.None,
        )
        CoverSlotKind.FullBleed -> ResolvedCover(
            placement = CoverPlacement.FullBleed,
            visual = CoverVisualSpec(
                shape = CoverShape.Square,
                cornerDp = 0f,
                shadowDp = 0f,
                horizontalPaddingDp = 0f,
                maxWidthDp = 2000f,
            ),
            artworkBackdrop = ArtBackdropMode.FullBleed,
        )
        CoverSlotKind.Circle -> ResolvedCover(
            placement = CoverPlacement.Circle,
            visual = CoverVisualSpec(
                shape = CoverShape.Circle,
                cornerDp = slot.cornerDp,
                shadowDp = slot.shadowDp,
                horizontalPaddingDp = slot.horizontalPaddingDp,
                maxWidthDp = slot.maxWidthDp,
            ),
        )
    }
}

// ------------------------------------------------------------------ 封面切换动效

/** 8 种换歌封面动效。 */
enum class CoverTransitionKind {
    Normal,
    Cascading,
    Depth,
    VerticalFlip,
    HorizontalFlip,
    Hinge,
    Stack,
    Simple,
}

data class CoverTransitionSpec(
    val id: Int,
    val kind: CoverTransitionKind,
    val label: String,
    val durationMs: Int,
)

/** id 与 AppearanceOptions.coverTransforms 对齐：0 标准 … 7 简单。 */
object CoverTransitions {
    val all: List<CoverTransitionSpec> = listOf(
        CoverTransitionSpec(0, CoverTransitionKind.Normal, "标准", 200),
        CoverTransitionSpec(1, CoverTransitionKind.Cascading, "层叠", 360),
        CoverTransitionSpec(2, CoverTransitionKind.Depth, "景深", 340),
        CoverTransitionSpec(3, CoverTransitionKind.VerticalFlip, "垂直翻转", 420),
        CoverTransitionSpec(4, CoverTransitionKind.HorizontalFlip, "水平翻转", 420),
        CoverTransitionSpec(5, CoverTransitionKind.Hinge, "铰链", 460),
        CoverTransitionSpec(6, CoverTransitionKind.Stack, "堆叠", 380),
        CoverTransitionSpec(7, CoverTransitionKind.Simple, "简单", 240),
    )

    fun clamp(id: Int): Int = id.coerceIn(0, all.size - 1)

    fun forId(id: Int): CoverTransitionSpec = all.firstOrNull { it.id == clamp(id) } ?: all.first()
}

// ------------------------------------------------------------------ 轮播邻居

/** 当前曲前后两首的专辑封面（轮播两侧露出的内容）。 */
data class CarouselNeighbors(
    val prevAlbumId: Long? = null,
    val nextAlbumId: Long? = null,
) {
    val hasAny: Boolean get() = prevAlbumId != null || nextAlbumId != null
}

/**
 * 从真实播放队列里找当前曲的前后邻居。
 *
 * 优先使用队列里的 [QueueItem.isCurrent]（随机播放时队列顺序就是实际播放顺序），
 * 找不到再按 trackId 匹配；找不到当前曲或没有邻居时返回空 [CarouselNeighbors]。
 * 专辑 id 为 0（未知封面）的邻居不展示，避免露出一张占位图。
 */
fun carouselNeighbors(queue: List<QueueItem>, currentTrackId: Long): CarouselNeighbors {
    if (queue.isEmpty()) return CarouselNeighbors()
    var index = queue.indexOfFirst { it.isCurrent }
    if (index < 0) index = queue.indexOfFirst { it.trackId == currentTrackId }
    if (index < 0) return CarouselNeighbors()
    val prev = queue.getOrNull(index - 1)?.albumId?.takeIf { it != 0L }
    val next = queue.getOrNull(index + 1)?.albumId?.takeIf { it != 0L }
    return CarouselNeighbors(prevAlbumId = prev, nextAlbumId = next)
}

// ------------------------------------------------------------------ 模糊强度

/** Android 12（API 31）起才有 RenderEffect 硬件模糊。 */
const val BLUR_ANDROID_S = 31

const val BLUR_AMOUNT_MIN = 0
const val BLUR_AMOUNT_MAX = 25

fun clampBlurAmount(amount: Int): Int = amount.coerceIn(BLUR_AMOUNT_MIN, BLUR_AMOUNT_MAX)

/** 该主题 / 封面方案是否使用模糊封面铺底（Blur、BlurCard、以及全出血主题的圆形/卡片样式）。 */
fun usesBlurredBackdrop(theme: PlaybackThemeSpec, cover: ResolvedCover): Boolean =
    theme.backdrop == PlaybackBackdropKind.Blur || cover.artworkBackdrop == ArtBackdropMode.Blurred

/**
 * 实际生效的模糊半径（dp）。
 *
 * 只有模糊铺底会被 blurAmount 影响；Android 12 以下没有硬件模糊，返回 0，
 * 由 [blurFallbackScrimExtra] 加重遮罩做降级。
 */
fun effectiveBackdropBlurDp(
    theme: PlaybackThemeSpec,
    cover: ResolvedCover,
    blurAmount: Int,
    sdkInt: Int,
): Float {
    if (!usesBlurredBackdrop(theme, cover)) return 0f
    if (sdkInt < BLUR_ANDROID_S) return 0f
    return clampBlurAmount(blurAmount).toFloat()
}

/** 旧系统无法模糊时额外增加的主题遮罩透明度（让底图更「糊」、前景更可读）。 */
fun blurFallbackScrimExtra(
    theme: PlaybackThemeSpec,
    cover: ResolvedCover,
    sdkInt: Int,
): Float {
    if (!usesBlurredBackdrop(theme, cover)) return 0f
    return if (sdkInt < BLUR_ANDROID_S) 0.18f else 0f
}

// ------------------------------------------------------------------ 雪花

const val SNOWFLAKE_COUNT = 44

/** 一片雪花的固定参数（由确定性伪随机数生成，避免每次重组换位置）。 */
data class SnowflakeSeed(
    /** 起始水平位置（0..1）。 */
    val x: Float,
    /** 起始垂直位置（0..1）。 */
    val y: Float,
    val radiusDp: Float,
    /** 每个循环下落的屏幕高度倍数；取整数（1 或 2）保证 0→1 循环无缝。 */
    val speed: Float,
    /** 每循环左右摆动的周期数；取整数保证无缝。 */
    val swayCycles: Float,
    /** 左右摆动幅度（dp）。 */
    val swayDp: Float,
    val phase: Float,
    val alpha: Float,
)

/** 生成固定数量、固定种子的雪花参数；相同 count 每次结果完全一致。 */
fun snowflakeSeeds(count: Int = SNOWFLAKE_COUNT): List<SnowflakeSeed> {
    if (count <= 0) return emptyList()
    var state = 0x2545F4914F6CDD1DL
    fun next(): Float {
        state = state * 6364136223846793005L + 1442695040888963407L
        val bits = (state ushr 33).toInt() and 0x7FFFFFFF
        return (bits % 100_000) / 100_000f
    }
    val result = ArrayList<SnowflakeSeed>(count)
    repeat(count) {
        val x = 0.05f + next() * 0.90f
        val y = next()
        val radiusDp = 1.2f + next() * 2.4f
        val speed = if (next() < 0.35f) 2f else 1f
        val swayCycles = if (next() < 0.5f) 1f else 2f
        val swayDp = 6f + next() * 16f
        val phase = next() * 6.2831855f
        val alpha = 0.35f + next() * 0.50f
        result += SnowflakeSeed(x, y, radiusDp, speed, swayCycles, swayDp, phase, alpha)
    }
    return result
}

/** 某时刻雪花的 x 坐标（px）：水平位置 + 正弦摆动。 */
fun snowflakeX(seed: SnowflakeSeed, time: Float, widthPx: Float, swayPx: Float): Float {
    val wave = sin(2.0 * Math.PI * seed.swayCycles * time + seed.phase)
    return seed.x * widthPx + (wave * swayPx).toFloat()
}

/**
 * 某时刻雪花的 y 坐标（px）。
 *
 * time 在 0..1 循环、speed 为整数，所以 t=1 与 t=0 的位置一致，循环处不会跳。
 */
fun snowflakeY(seed: SnowflakeSeed, time: Float, heightPx: Float): Float {
    val wrapped = (seed.y + time * seed.speed) % 1f
    return wrapped * heightPx
}
