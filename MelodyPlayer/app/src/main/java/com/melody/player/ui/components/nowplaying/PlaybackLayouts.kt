@file:OptIn(ExperimentalMaterial3Api::class)

package com.melody.player.ui.components.nowplaying

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import com.melody.player.ui.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melody.player.playback.NowPlaying
import com.melody.player.playback.PlayerUiState
import com.melody.player.data.PlayerActionButton
import com.melody.player.ui.DisplayPreferences
import com.melody.player.ui.NoInsets
import com.melody.player.ui.PlayerActions
import com.melody.player.ui.components.AlbumArt
import com.melody.player.ui.theme.RetroColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 播放页的 12 套主题骨架。
 *
 * 每个主题只负责「怎么摆」：顶栏、Pager 区域、信息块、睡眠/收藏操作行、
 * PageDots、进度条、播放控制都复用 [PlaybackControls] 里的同一套控件；
 * 封面（样式 / 动效 / 轮播）复用 [PlaybackCover]；背景、遮罩、模糊按
 * [PlaybackThemeSpec] 的参数统一绘制。
 */

/** 播放页布局需要的全部运行时环境，由 [NowPlayingScreen] 组装。 */
class PlaybackUi(
    val theme: PlaybackThemeSpec,
    val cover: ResolvedCover,
    val transition: CoverTransitionSpec,
    val prefs: DisplayPreferences,
    val state: PlayerUiState,
    val current: NowPlaying,
    val actions: PlayerActions,
    val retro: RetroColors,
    val palette: PlaybackPalette,
    val pagerState: PagerState,
    val neighbors: CarouselNeighbors,
    val gradientTop: Color,
    val gradientMiddle: Color,
    val gradientBottom: Color,
    val solidBase: Color,
    val darkSurface: Boolean,
    val lyricsPage: @Composable () -> Unit,
    val onBack: () -> Unit,
    val actionButtons: List<PlayerActionButton> = emptyList(),
    val onPlayerAction: (PlayerActionButton) -> Unit = {},
    val equalizerEnabled: Boolean = false,
    val onOpenQueue: () -> Unit,
    val onSelectPage: (Int) -> Unit,
) {
    /** 轮播开关打开且有前后邻居时才真正露出两侧封面。 */
    val carouselActive: Boolean get() = prefs.carouselEffect && neighbors.hasAny
    /** 操作行是否有按钮；0 个时各主题不渲染操作行，并回收原本预留的间距。 */
    val hasActionButtons: Boolean get() = actionButtons.isNotEmpty()
}

/** 根背景 + 按主题家族分发到对应骨架。 */
@Composable
fun PlaybackThemedScreen(ui: PlaybackUi) {
    val theme = ui.theme
    val surface = MaterialTheme.colorScheme.surface
    val brush: Brush = when (theme.backdrop) {
        PlaybackBackdropKind.Gradient, PlaybackBackdropKind.Blur, PlaybackBackdropKind.ArtFull -> Brush.verticalGradient(
            colorStops = arrayOf(
                0f to ui.gradientTop,
                0.42f to ui.gradientMiddle,
                1f to ui.gradientBottom,
            ),
        )
        PlaybackBackdropKind.GradientSoft -> Brush.verticalGradient(
            colorStops = arrayOf(
                0f to lerp(surface, ui.retro.accent, 0.28f),
                0.24f to lerp(surface, ui.retro.accent, 0.12f),
                0.55f to surface,
                1f to surface,
            ),
        )
        PlaybackBackdropKind.SolidAccent -> Brush.verticalGradient(
            colorStops = arrayOf(
                0f to ui.solidBase,
                1f to lerp(ui.solidBase, surface, 0.14f),
            ),
        )
        PlaybackBackdropKind.Plain -> SolidColor(surface)
    }
    Box(modifier = Modifier.fillMaxSize().background(brush)) {
        PlaybackArtBackdrop(ui)
        CompositionLocalProvider(
            LocalContentColor provides ui.palette.ink,
        ) {
            // 背景（渐变 / 封面）仍铺满到屏幕底，内容区避开系统导航栏 / 手势条。
            // 没有底部面板的主题再额外留 10dp 余量，避免进度条 / 控制按钮贴边；
            // 带面板的主题（贴合 / MD3）面板底边贴住导航栏，余量加在面板内容底部。
            val hasBottomPanel =
                theme.panel == BottomPanelKind.SurfaceSheet || theme.panel == BottomPanelKind.TonalSheet
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(bottom = if (hasBottomPanel) 0.dp else 10.dp),
            ) {
                when (theme.family) {
                    PlaybackFamily.Adaptive -> AdaptivePlaybackLayout(ui)
                    PlaybackFamily.Stacked -> StackedPlaybackLayout(ui)
                    PlaybackFamily.Flat -> FlatPlaybackLayout(ui)
                    PlaybackFamily.Circle -> CirclePlaybackLayout(ui)
                    PlaybackFamily.Plain -> PlainPlaybackLayout(ui)
                    PlaybackFamily.FullBleed -> FullBleedPlaybackLayout(ui)
                }
            }
        }
    }
}

/** 叠在主题渐变之上的封面背景：模糊铺底（Blur）或全屏封面（全出血家族）。 */
@Composable
private fun PlaybackArtBackdrop(ui: PlaybackUi) {
    val theme = ui.theme
    val cover = ui.cover
    val sdk = Build.VERSION.SDK_INT
    val fallbackExtra = blurFallbackScrimExtra(theme, cover, sdk)
    when {
        usesBlurredBackdrop(theme, cover) -> {
            val blurDp = effectiveBackdropBlurDp(theme, cover, ui.prefs.blurAmount, sdk)
            Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.92f }) {
                val artModifier = if (blurDp > 0f) {
                    Modifier.fillMaxSize().blur(blurDp.dp, BlurredEdgeTreatment.Unbounded)
                } else {
                    Modifier.fillMaxSize()
                }
                AlbumArt(
                    albumId = ui.current.albumId,
                    modifier = artModifier,
                    shape = RectangleShape,
                    iconFraction = 0.5f,
                )
            }
            val surface = MaterialTheme.colorScheme.surface
            val base = if (theme.onArtInk) Color.Black else surface
            val stops = if (theme.onArtInk) {
                arrayOf(
                    0f to base.copy(alpha = (0.28f + fallbackExtra).coerceAtMost(1f)),
                    0.5f to base.copy(alpha = (0.46f + fallbackExtra).coerceAtMost(1f)),
                    1f to base.copy(alpha = (0.74f + fallbackExtra).coerceAtMost(1f)),
                )
            } else {
                // 普通墨色主题：用 surface 压住模糊底图，保证浅色/深色下歌词与文字都够清楚
                arrayOf(
                    0f to base.copy(alpha = (0.38f + fallbackExtra).coerceAtMost(1f)),
                    0.5f to base.copy(alpha = (0.54f + fallbackExtra).coerceAtMost(1f)),
                    1f to base.copy(alpha = (0.92f + fallbackExtra).coerceAtMost(1f)),
                )
            }
            Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(colorStops = stops)))
        }

        theme.backdrop == PlaybackBackdropKind.ArtFull && cover.artworkBackdrop == ArtBackdropMode.FullBleed -> {
            AnimatedCoverSurface(
                albumId = ui.current.albumId,
                transition = ui.transition,
                visual = FullBleedBackdropVisual,
                modifier = Modifier.fillMaxSize(),
                trackKey = ui.current.id,
            )
            Box(modifier = Modifier.fillMaxSize().background(artScrimBrush(theme.artScrim, ui.retro)))
        }
    }
}

private fun artScrimBrush(scrim: ArtScrim, retro: RetroColors): Brush = when (scrim) {
    ArtScrim.Soft -> Brush.verticalGradient(
        colorStops = arrayOf(
            0f to Color.Black.copy(alpha = 0.32f),
            0.40f to Color.Black.copy(alpha = 0.48f),
            0.64f to Color.Black.copy(alpha = 0.68f),
            0.82f to Color.Black.copy(alpha = 0.80f),
            1f to Color.Black.copy(alpha = 0.88f),
        ),
    )
    ArtScrim.GradientFade -> Brush.verticalGradient(
        colorStops = arrayOf(
            0f to Color.Black.copy(alpha = 0.26f),
            0.40f to Color.Black.copy(alpha = 0.38f),
            0.62f to Color.Black.copy(alpha = 0.55f),
            0.82f to lerp(retro.accent, Color.Black, 0.62f).copy(alpha = 0.94f),
            1f to lerp(retro.accent, Color.Black, 0.74f),
        ),
    )
    ArtScrim.None -> SolidColor(Color.Transparent)
}

// ------------------------------------------------------------------ 顶栏

/**
 * 顶栏是否显示歌名/歌手：
 * - 歌词页（第 1 页）显示，方便在歌词页确认当前歌曲；
 * - 封面页只有主题本身不显示歌名时才由顶栏承担（标准 / MD3 的 TrackInfoOnly）；
 * - Card / Fit（infoBelowPager）的歌名常驻在 Pager 下方的卡片 / 面板里，顶栏始终不显示。
 */
internal fun shouldShowTopBarTitle(theme: PlaybackThemeSpec, currentPage: Int): Boolean {
    if (theme.infoBelowPager) return false
    return currentPage == 1 || theme.pageInfo == PageInfoStyle.TrackInfoOnly
}

@Composable
private fun PlaybackTopBar(ui: PlaybackUi) {
    val palette = ui.palette
    val current = ui.current
    // 封面页的歌名/歌手已经显示在封面下方（或 Pager 下方卡片里），顶栏只在歌词页补上，
    // 避免封面页顶栏与内容区重复显示同一首歌；TopAppBar 高度固定，不会引起布局跳动。
    val showTitle = shouldShowTopBarTitle(ui.theme, ui.pagerState.currentPage)
    when (ui.theme.header) {
        PlaybackHeaderKind.CenteredTitle -> CenterAlignedTopAppBar(
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = palette.ink,
                navigationIconContentColor = palette.ink,
                actionIconContentColor = palette.ink,
            ),
            navigationIcon = {
                IconButton(onClick = ui.onBack) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起")
                }
            },
            title = {
                if (showTitle) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = current.artist.ifBlank { current.album },
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.mutedInk,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        )

        PlaybackHeaderKind.LeadingTitle -> TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = palette.ink,
                navigationIconContentColor = palette.ink,
                actionIconContentColor = palette.ink,
            ),
            navigationIcon = {
                IconButton(onClick = ui.onBack) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起")
                }
            },
            title = {
                if (showTitle) {
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = current.artist.ifBlank { current.album },
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.mutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        )

        PlaybackHeaderKind.MinimalBack, PlaybackHeaderKind.OverlayBack -> {
            // 封面页按主题保持极简顶栏（只留返回）；切到歌词页时把歌名/歌手补回顶栏，
            // 避免极简顶栏主题在歌词页丢掉歌名信息。
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = palette.ink,
                    navigationIconContentColor = palette.ink,
                    actionIconContentColor = palette.ink,
                ),
                navigationIcon = {
                    IconButton(onClick = ui.onBack) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起")
                    }
                },
                title = {
                    if (showTitle) {
                        Column(verticalArrangement = Arrangement.Center) {
                            Text(
                                text = current.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = current.artist.ifBlank { current.album },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.mutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
            )
        }
    }
}

// ------------------------------------------------------------------ 歌词页兼容

/**
 * 把歌词页按主题的墨色套一层：全出血主题的封面遮罩是深色的，
 * 歌词页沿用主题的 onSurface 会在浅色应用主题下变成深字压深底 —— 这里临时换成白字方案。
 */
@Composable
private fun PlaybackLyrics(ui: PlaybackUi) {
    if (ui.theme.onArtInk) {
        val scheme = MaterialTheme.colorScheme
        MaterialTheme(
            colorScheme = scheme.copy(
                onSurface = Color.White,
                onSurfaceVariant = Color.White.copy(alpha = 0.80f),
                onBackground = Color.White,
                background = Color(0xFF121014),
                surface = Color(0xFF121014),
                surfaceVariant = Color(0xFF2B2830),
            ),
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                ui.lyricsPage()
            }
        }
    } else {
        ui.lyricsPage()
    }
}

// ------------------------------------------------------------------ 共用小部件

/** 进度条：默认配色 / 粗细与原版 SeekBar 一致；`showLabels = false` 时不显示两侧时间。 */
@Composable
private fun StandardSeekBar(
    ui: PlaybackUi,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
    squareThumb: Boolean = false,
    trackThicknessDp: Float = 4f,
    palette: PlaybackPalette = ui.palette,
) {
    PlaybackSeekBar(
        state = ui.state,
        actions = ui.actions,
        playedColor = palette.seekPlayed,
        trackColor = palette.seekTrack,
        thumbColor = palette.seekThumb,
        labelColor = palette.mutedInk,
        modifier = modifier,
        showLabels = showLabels,
        squareThumb = squareThumb,
        trackThicknessDp = trackThicknessDp,
    )
}

/** 可点击的分页圆点（普通主题用 28dp 触控区，点一下切页）。 */
@Composable
private fun SelectableDots(
    ui: PlaybackUi,
    modifier: Modifier = Modifier,
    palette: PlaybackPalette = ui.palette,
) {
    PlaybackDots(
        count = 2,
        current = ui.pagerState.currentPage,
        palette = palette,
        modifier = modifier,
        onSelect = ui.onSelectPage,
    )
}

/** 非 Adaptive 主题的分页圆点整行高度：上下各 2dp 内边距 + 24dp 触控区。 */
private val CoverDotsSlotHeight = 28.dp

/** 睡眠/收藏操作行高度：48dp 触控区 + 上下各 2dp 内边距。 */
private val CoverActionRowSlotHeight = 52.dp

/**
 * 封面页骨架：把睡眠/收藏操作行和分页圆点放进 Pager 的第 0 页，
 * 这样左右滑去歌词页时它们会和封面一起滑出屏幕，滑回封面时再一起滑入。
 *
 * - [actionOverlay]：操作行叠在封面页底部（多数主题的默认做法）。
 * - [inlineAction]：操作行在封面内容下面单独占一行（简约、贴合主题）。
 * - [dotsAlignStart]：圆点靠左（扁平主题）。
 *
 * 页 1 必须用 [LyricsPageWithSpacer] 留出等高的空位，这样切页时封面、歌词与
 * 下方进度条/控制区的纵向位置都不变。
 */
@Composable
private fun CoverPageFrame(
    ui: PlaybackUi,
    actionOverlay: Boolean = true,
    inlineAction: Boolean = false,
    dotsAlignStart: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = ui.palette
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            content()
            if (actionOverlay && ui.hasActionButtons) {
                PlaybackActionRow(
                    state = ui.state,
                    current = ui.current,
                    palette = palette,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    buttons = ui.actionButtons,
                    equalizerEnabled = ui.equalizerEnabled,
                    onAction = ui.onPlayerAction,
                )
            }
        }
        if (inlineAction && ui.hasActionButtons) {
            PlaybackActionRow(
                state = ui.state,
                current = ui.current,
                palette = palette,
                buttons = ui.actionButtons,
                equalizerEnabled = ui.equalizerEnabled,
                onAction = ui.onPlayerAction,
            )
        }
        if (dotsAlignStart) {
            PlaybackDots(
                count = 2,
                current = ui.pagerState.currentPage,
                palette = palette,
                alignStart = true,
                onSelect = ui.onSelectPage,
            )
        } else {
            SelectableDots(ui)
        }
    }
}

/** 封面页内容里的睡眠 / 收藏操作行：跟在歌曲信息下方，而不是压在页面底部。 */
@Composable
private fun PageActionRow(ui: PlaybackUi, palette: PlaybackPalette = ui.palette) {
    PlaybackActionRow(
        state = ui.state,
        current = ui.current,
        palette = palette,
        buttons = ui.actionButtons,
        equalizerEnabled = ui.equalizerEnabled,
        onAction = ui.onPlayerAction,
    )
}

/** 歌词页：歌词视口保持原高度，底部留出与封面页控件等高的空位。 */
@Composable
private fun LyricsPageWithSpacer(ui: PlaybackUi, bottomReserve: Dp) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            PlaybackLyrics(ui)
        }
        Spacer(modifier = Modifier.height(bottomReserve))
    }
}

/**
 * 全出血主题（Card / Fit）下方的卡片 / 面板用的是 Material surface 而不是封面，
 * 前景色要按 surface 重新算（否则浅色主题下白字压白卡片看不见）。
 */
@Composable
private fun surfacePanelPalette(ui: PlaybackUi): PlaybackPalette =
    buildPlaybackPalette(
        theme = ui.theme.copy(onArtInk = false, solidAccentInk = false),
        retro = ui.retro,
        scheme = MaterialTheme.colorScheme,
        darkSurface = ui.darkSurface,
        solidBase = ui.solidBase,
    )

// ------------------------------------------------------------------ 10 Adaptive（2.13.3 原样）

/** 默认主题的分页圆点行高（上下各 6dp 内边距 + 8dp 圆点）；歌词页留同高空位，切页不上下跳。 */
private val AdaptiveDotsSlotHeight = 20.dp

@Composable
private fun AdaptivePlaybackLayout(ui: PlaybackUi) {
    val palette = ui.palette
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = NoInsets,
        topBar = { PlaybackTopBar(ui) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            // 睡眠/收藏操作行与分页圆点都属于封面页：放进 Pager 的第 0 页，
            // 这样左右滑切页时它们会跟封面一起滑走 / 滑回来，而不是定在原地。
            // Pager 高度比旧版多 20dp（原圆点行的高度）：第 0 页底部放圆点，
            // 第 1 页用同高 Spacer 占位，封面、歌词与进度条的纵向位置保持不变。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                HorizontalPager(
                    state = ui.pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                AdaptiveArtworkPage(ui)
                            }
                            PlaybackDots(
                                count = 2,
                                current = ui.pagerState.currentPage,
                                palette = palette,
                                compact = true,
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                PlaybackLyrics(ui)
                            }
                            Spacer(Modifier.height(AdaptiveDotsSlotHeight))
                        }
                    }
                }
            }
            StandardSeekBar(ui)
            PlaybackTransport(
                state = ui.state,
                actions = ui.actions,
                palette = palette,
                style = TransportStyle.Fab,
                onOpenQueue = ui.onOpenQueue,
            )
        }
    }
}

/**
 * 封面页：默认封面（关闭轮播）下与 2.13.3 的 ArtworkPage 完全一致；
 * 打开轮播时只调整封面的尺寸与摆放，标题与歌曲信息保持原位。
 */
@Composable
private fun AdaptiveArtworkPage(ui: PlaybackUi) {
    val current = ui.current
    val palette = ui.palette
    val visual = ui.cover.visual
    if (isDefaultAdaptiveVisual(visual) && !ui.carouselActive) {
        // 默认封面 + 关闭轮播：布局、尺寸、圆角、阴影与 2.13.3 的 ArtworkPage 完全一致
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedCoverSurface(
                albumId = current.albumId,
                transition = ui.transition,
                visual = visual,
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .aspectRatio(1f),
                trackKey = current.id,
            )
            Spacer(Modifier.height(30.dp))
            CoverInfoBlock(
                current = current,
                style = PageInfoStyle.TitleArtistTrackInfo,
                palette = palette,
                titleStyle = MaterialTheme.typography.titleLarge,
                titleWeight = FontWeight.Bold,
            )
            if (ui.hasActionButtons) {
                Spacer(Modifier.height(18.dp))
                PageActionRow(ui, palette)
            }
        }
        return
    }
    // 打开轮播：只调整封面尺寸与摆放，标题与歌曲信息仍在封面页内、避开底部操作行
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val hPad = if (ui.carouselActive) 12.dp else visual.horizontalPaddingDp.dp
        val availableW = (maxWidth - hPad * 2).coerceAtLeast(120.dp)
        val maxW = if (visual.maxWidthDp >= 1000f) availableW else minOf(availableW, visual.maxWidthDp.dp)
        // 30dp 间距 + 信息块 + 操作行，矮屏上封面自动缩小；操作行隐藏时把它的 70dp 还给封面
        val heightLimit = (maxHeight - 224.dp + if (ui.hasActionButtons) 0.dp else 70.dp)
            .coerceAtLeast(120.dp)
        val base = minOf(maxW, heightLimit).coerceAtLeast(96.dp)
        val central = if (ui.carouselActive) base * 0.68f else base
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CarouselPeek(
                prevAlbumId = ui.neighbors.prevAlbumId,
                nextAlbumId = ui.neighbors.nextAlbumId,
                enabled = ui.carouselActive,
                centralWidth = central,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedCoverSurface(current.albumId, ui.transition, visual, Modifier.size(central), trackKey = current.id)
            }
            Spacer(Modifier.height(30.dp))
            CoverInfoBlock(
                current = current,
                style = PageInfoStyle.TitleArtistTrackInfo,
                palette = palette,
                titleStyle = MaterialTheme.typography.titleLarge,
                titleWeight = FontWeight.Bold,
            )
            if (ui.hasActionButtons) {
                Spacer(Modifier.height(18.dp))
                PageActionRow(ui, palette)
            }
        }
    }
}

/** 2.13.3 Adaptive 封面页的默认封面参数（标准样式、关闭轮播时的封面）。 */
private fun isDefaultAdaptiveVisual(visual: CoverVisualSpec): Boolean =
    visual.shape == CoverShape.Rounded &&
        visual.cornerDp == 24f &&
        visual.shadowDp == 18f &&
        !visual.card &&
        visual.cardCornerDp == 22f &&
        visual.cardPaddingDp == 10f &&
        visual.horizontalPaddingDp == 32f &&
        visual.maxWidthDp == 400f &&
        visual.iconFraction == 0.26f

// ------------------------------------------------------------------ 通用 Stacked（0/4/5/8/11/18）

@Composable
private fun StackedPagerArea(ui: PlaybackUi, modifier: Modifier = Modifier) {
    val theme = ui.theme
    Box(modifier = modifier) {
        HorizontalPager(
            state = ui.pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            if (page == 0) {
                CoverPageFrame(ui, actionOverlay = false) {
                    StackedCoverPage(ui)
                }
            } else {
                LyricsPageWithSpacer(ui, CoverDotsSlotHeight)
            }
        }
    }
}

@Composable
private fun StackedCoverPage(ui: PlaybackUi) {
    val theme = ui.theme
    val palette = ui.palette
    val current = ui.current
    val visual = ui.cover.visual
    val actionReserve = if (theme.actionOverlay && ui.hasActionButtons) 68.dp else 0.dp
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val hPad = if (ui.carouselActive) 12.dp else visual.horizontalPaddingDp.dp
        val availableW = (maxWidth - hPad * 2).coerceAtLeast(120.dp)
        val maxW = if (visual.maxWidthDp >= 1000f) availableW else minOf(availableW, visual.maxWidthDp.dp)
        // 预留信息块 + 间距 + 底部操作行的空间，矮屏上封面自动缩小而不是把内容顶出屏幕
        val heightLimit = (maxHeight - (120.dp + actionReserve + theme.coverSpacingDp.dp))
            .coerceAtLeast(120.dp)
        val base = minOf(maxW, heightLimit).coerceAtLeast(96.dp)
        val central = if (ui.carouselActive) base * 0.68f else base
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CarouselPeek(
                prevAlbumId = ui.neighbors.prevAlbumId,
                nextAlbumId = ui.neighbors.nextAlbumId,
                enabled = ui.carouselActive,
                centralWidth = central,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedCoverSurface(current.albumId, ui.transition, visual, Modifier.size(central), trackKey = current.id)
            }
            Spacer(Modifier.height(theme.coverSpacingDp.dp))
            CoverInfoBlock(
                current = current,
                style = theme.pageInfo,
                palette = palette,
                titleStyle = MaterialTheme.typography.titleLarge,
                titleWeight = FontWeight.Bold,
                showAlbum = theme.showAlbumInPageInfo,
            )
            if (theme.actionOverlay && ui.hasActionButtons) {
                Spacer(Modifier.height(20.dp))
                PageActionRow(ui, palette)
            }
        }
    }
}

@Composable
private fun StackedPlaybackLayout(ui: PlaybackUi) {
    val theme = ui.theme
    val palette = ui.palette
    val state = ui.state
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = NoInsets,
        topBar = { PlaybackTopBar(ui) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when (theme.panel) {
                BottomPanelKind.TonalSheet -> {
                    // 18 MD3：圆角底板包住进度条与控制区
                    StackedPagerArea(ui, Modifier.fillMaxWidth().weight(1f))
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 10.dp),
                        ) {
                            StandardSeekBar(ui)
                            PlaybackTransport(
                                state = state,
                                actions = ui.actions,
                                palette = palette,
                                style = theme.transport,
                                onOpenQueue = ui.onOpenQueue,
                            )
                        }
                    }
                }

                else -> {
                    StackedPagerArea(ui, Modifier.fillMaxWidth().weight(1f))
                    if (theme.simpleBottom) {
                        // 8 Simple：时间摘要 → 圆点 → 控制区 → 进度条收在最底
                        PlaybackTimeSummary(
                            state = state,
                            palette = palette,
                            textStyle = MaterialTheme.typography.titleMedium,
                        )
                        PlaybackTransport(
                            state = state,
                            actions = ui.actions,
                            palette = palette,
                            style = theme.transport,
                            onOpenQueue = ui.onOpenQueue,
                        )
                        Box(modifier = Modifier.padding(bottom = 10.dp)) {
                            StandardSeekBar(ui, showLabels = false)
                        }
                    } else {
                        StandardSeekBar(ui)
                        PlaybackTransport(
                            state = state,
                            actions = ui.actions,
                            palette = palette,
                            style = theme.transport,
                            onOpenQueue = ui.onOpenQueue,
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 1 Flat

@Composable
private fun FlatPlaybackLayout(ui: PlaybackUi) {
    val palette = ui.palette
    val state = ui.state
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = NoInsets,
        topBar = { PlaybackTopBar(ui) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                HorizontalPager(
                    state = ui.pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) {
                        CoverPageFrame(
                            ui,
                            actionOverlay = true,
                            dotsAlignStart = true,
                        ) {
                            FlatCoverPage(ui)
                        }
                    } else {
                        LyricsPageWithSpacer(ui, CoverDotsSlotHeight)
                    }
                }
            }
            StandardSeekBar(ui, squareThumb = true, trackThicknessDp = 3f)
            PlaybackTransport(
                state = state,
                actions = ui.actions,
                palette = palette,
                style = TransportStyle.FlatSquare,
                onOpenQueue = ui.onOpenQueue,
            )
        }
    }
}

@Composable
private fun FlatCoverPage(ui: PlaybackUi) {
    val current = ui.current
    val palette = ui.palette
    val visual = ui.cover.visual
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val hPad = if (ui.carouselActive) 12.dp else visual.horizontalPaddingDp.dp
        val availableW = (maxWidth - hPad * 2).coerceAtLeast(120.dp)
        val maxW = if (visual.maxWidthDp >= 1000f) availableW else minOf(availableW, visual.maxWidthDp.dp)
        val base = minOf(
            maxW,
            (maxHeight - 236.dp + if (ui.hasActionButtons) 0.dp else 56.dp)
                .coerceAtLeast(120.dp),
        ).coerceAtLeast(96.dp)
        val central = if (ui.carouselActive) base * 0.68f else base
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (ui.hasActionButtons) 56.dp else 0.dp)
                .padding(horizontal = hPad),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center,
        ) {
            CarouselPeek(
                prevAlbumId = ui.neighbors.prevAlbumId,
                nextAlbumId = ui.neighbors.nextAlbumId,
                enabled = ui.carouselActive,
                centralWidth = central,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedCoverSurface(current.albumId, ui.transition, visual, Modifier.size(central), trackKey = current.id)
            }
            Spacer(Modifier.height(14.dp))
            // 扁平主题的标签组：歌曲信息 → 歌手 → 歌名（全部左对齐）
            PlaybackTrackInfo(
                current = current,
                color = palette.mutedInk,
                textAlign = TextAlign.Start,
                horizontalPadding = 0.dp,
                verticalPadding = 2.dp,
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 0.6.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            Text(
                text = current.artist.ifBlank { current.album },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = current.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = palette.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ 3 Plain

@Composable
private fun PlainPlaybackLayout(ui: PlaybackUi) {
    val palette = ui.palette
    val state = ui.state
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = NoInsets,
        topBar = { PlaybackTopBar(ui) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                HorizontalPager(
                    state = ui.pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) {
                        CoverPageFrame(ui, actionOverlay = false) {
                            PlainCoverPage(ui)
                        }
                    } else {
                        LyricsPageWithSpacer(ui, CoverDotsSlotHeight)
                    }
                }
            }
            StandardSeekBar(ui)
            PlaybackTransport(
                state = state,
                actions = ui.actions,
                palette = palette,
                style = TransportStyle.Fab,
                onOpenQueue = ui.onOpenQueue,
            )
        }
    }
}

@Composable
private fun PlainCoverPage(ui: PlaybackUi) {
    val current = ui.current
    val palette = ui.palette
    val visual = ui.cover.visual
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val hPad = if (ui.carouselActive) 12.dp else visual.horizontalPaddingDp.dp
        val availableW = (maxWidth - hPad * 2).coerceAtLeast(120.dp)
        val maxW = if (visual.maxWidthDp >= 1000f) availableW else minOf(availableW, visual.maxWidthDp.dp)
        val base = minOf(
            maxW,
            (maxHeight - 262.dp + if (ui.hasActionButtons) 0.dp else 70.dp)
                .coerceAtLeast(120.dp),
        ).coerceAtLeast(96.dp)
        val central = if (ui.carouselActive) base * 0.68f else base
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad, vertical = 2.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = current.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = palette.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = current.artist.ifBlank { current.album },
                style = MaterialTheme.typography.bodyLarge,
                color = palette.mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            CarouselPeek(
                prevAlbumId = ui.neighbors.prevAlbumId,
                nextAlbumId = ui.neighbors.nextAlbumId,
                enabled = ui.carouselActive,
                centralWidth = central,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedCoverSurface(current.albumId, ui.transition, visual, Modifier.size(central), trackKey = current.id)
            }
            PlaybackTrackInfo(
                current = current,
                color = palette.mutedInk,
                textAlign = TextAlign.Start,
                horizontalPadding = 0.dp,
                verticalPadding = 8.dp,
            )
            if (ui.hasActionButtons) {
                Spacer(Modifier.height(18.dp))
                PageActionRow(ui, palette)
            }
        }
    }
}

// ------------------------------------------------------------------ 15 Circle

@Composable
private fun CirclePlaybackLayout(ui: PlaybackUi) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = NoInsets,
        topBar = { PlaybackTopBar(ui) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                HorizontalPager(
                    state = ui.pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) {
                        CoverPageFrame(ui, actionOverlay = false) {
                            CircleCoverPage(ui)
                        }
                    } else {
                        LyricsPageWithSpacer(ui, CoverDotsSlotHeight)
                    }
                }
            }
            StandardSeekBar(ui)
            PlaybackTransport(
                state = ui.state,
                actions = ui.actions,
                palette = ui.palette,
                style = TransportStyle.Fab,
                onOpenQueue = ui.onOpenQueue,
            )
        }
    }
}

@Composable
private fun CircleCoverPage(ui: PlaybackUi) {
    val palette = ui.palette
    val current = ui.current
    val cover = ui.cover
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val baseDia = minOf(
            (maxWidth - 64.dp).coerceAtLeast(120.dp),
            cover.visual.maxWidthDp.dp.coerceAtMost(320.dp),
            (maxHeight - 238.dp + if (ui.hasActionButtons) 0.dp else 70.dp)
                .coerceAtLeast(120.dp),
        )
        val centralDia = if (ui.carouselActive) baseDia * 0.68f else baseDia
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 4.dp)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = current.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = palette.ink,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = current.artist.ifBlank { current.album },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.mutedInk,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            if (cover.placement == CoverPlacement.Circle) {
                CarouselPeek(
                    prevAlbumId = ui.neighbors.prevAlbumId,
                    nextAlbumId = ui.neighbors.nextAlbumId,
                    enabled = ui.carouselActive,
                    centralWidth = centralDia,
                    modifier = Modifier.fillMaxWidth(),
                    sideVisual = CoverVisualSpec(
                        shape = CoverShape.Circle,
                        shadowDp = 8f,
                        horizontalPaddingDp = 0f,
                        maxWidthDp = 2000f,
                        iconFraction = 0.45f,
                    ),
                ) {
                    CircleVinyl(ui = ui, diameter = centralDia)
                }
            } else {
                CarouselPeek(
                    prevAlbumId = ui.neighbors.prevAlbumId,
                    nextAlbumId = ui.neighbors.nextAlbumId,
                    enabled = ui.carouselActive,
                    centralWidth = centralDia,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AnimatedCoverSurface(current.albumId, ui.transition, cover.visual, Modifier.size(centralDia), trackKey = current.id)
                }
            }
            Spacer(Modifier.height(14.dp))
            PlaybackTrackInfo(current = current, color = palette.mutedInk.copy(alpha = 0.8f))
            if (ui.hasActionButtons) {
                Spacer(Modifier.height(18.dp))
                PageActionRow(ui, palette)
            }
        }
    }
}

/** 圆形唱片：封面外圈画一条随播放进度增长的强调色进度环。 */
@Composable
private fun CircleVinyl(ui: PlaybackUi, diameter: Dp) {
    val palette = ui.palette
    val state = ui.state
    val actions = ui.actions
    val duration = state.durationMs.coerceAtLeast(1L)
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    // 拖动时用本地值，松手后再交给播放器，避免进度环上的圆点跳回去再过来
    val progress = when {
        dragging -> dragValue
        state.durationMs > 0L -> (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        else -> 0f
    }
    val coverVisual = ui.cover.visual.copy(shape = CoverShape.Circle)
    Box(
        modifier = Modifier
            .size(diameter)
            .pointerInput(duration) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val ringRadius = minOf(size.width, size.height) / 2f - 2.dp.toPx()
                    val touchBand = 32.dp.toPx()
                    if ((down.position - center).getDistance() < ringRadius - touchBand) {
                        // 不在圆环附近：不拦截，交给外层 Pager 翻页
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                        return@awaitEachGesture
                    }
                    down.consume()
                    dragging = true
                    dragValue = ringProgressAt(down.position, center)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        dragValue = ringProgressAt(change.position, center)
                    }
                    dragging = false
                    actions.seekToKeepingPlayState((dragValue * duration).toLong())
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val radius = (size.minDimension - stroke) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = palette.ink.copy(alpha = 0.14f),
                radius = radius,
                center = center,
                style = Stroke(width = stroke),
            )
            if (progress > 0f || dragging) {
                drawArc(
                    color = palette.accent,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                val angle = Math.toRadians((-90.0 + 360.0 * progress))
                val endX = center.x + (radius * cos(angle)).toFloat()
                val endY = center.y + (radius * sin(angle)).toFloat()
                drawCircle(
                    color = palette.accent,
                    radius = stroke * if (dragging) 1.6f else 1.1f,
                    center = Offset(endX, endY),
                )
            }
        }
        AnimatedCoverSurface(
            albumId = ui.current.albumId,
            transition = ui.transition,
            visual = coverVisual,
            modifier = Modifier.size((diameter - 20.dp).coerceAtLeast(48.dp)),
            trackKey = ui.current.id,
        )
    }
}

private fun ringProgressAt(position: Offset, center: Offset): Float =
    ringProgress(position.x - center.x, position.y - center.y)

/** 圆环上某点对应的播放进度：12 点方向为 0，顺时针到 1；dx / dy 为相对圆心的偏移。 */
internal fun ringProgress(dx: Float, dy: Float): Float {
    val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
    val clockwise = ((degrees + 90.0) % 360.0 + 360.0) % 360.0
    return (clockwise / 360.0).toFloat()
}

// ------------------------------------------------------------------ 12 / 17 全出血家族

@Composable
private fun FullBleedPlaybackLayout(ui: PlaybackUi) {
    val theme = ui.theme
    val palette = ui.palette
    val state = ui.state
    // 12 Fit 的操作行与圆点在封面下方、面板上方单独占位；其余全出血主题叠在封面底部。
    val actionsInline = theme.panel == BottomPanelKind.SurfaceSheet
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = NoInsets,
        topBar = { PlaybackTopBar(ui) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                HorizontalPager(
                    state = ui.pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) {
                        CoverPageFrame(
                            ui,
                            actionOverlay = !actionsInline,
                            inlineAction = actionsInline,
                        ) {
                            FullBleedCoverPage(ui)
                        }
                    } else {
                        LyricsPageWithSpacer(
                            ui,
                            if (actionsInline && ui.hasActionButtons) {
                                CoverActionRowSlotHeight + CoverDotsSlotHeight
                            } else {
                                CoverDotsSlotHeight
                            },
                        )
                    }
                }
            }
            if (theme.infoBelowPager) {
                // 12 Fit：surface 面板（顶部圆角）装信息、进度条与控制区
                FullBleedBottomSheet(ui)
            } else {
                StandardSeekBar(ui)
                PlaybackTransport(
                    state = state,
                    actions = ui.actions,
                    palette = palette,
                    style = theme.transport,
                    onOpenQueue = ui.onOpenQueue,
                )
            }
        }
    }
}

@Composable
private fun FullBleedCoverPage(ui: PlaybackUi) {
    val theme = ui.theme
    val cover = ui.cover
    val palette = ui.palette
    val current = ui.current
    Box(modifier = Modifier.fillMaxSize()) {
        if (cover.placement == CoverPlacement.FullBleed && ui.carouselActive) {
            CarouselSideStrips(
                prevAlbumId = ui.neighbors.prevAlbumId,
                nextAlbumId = ui.neighbors.nextAlbumId,
                modifier = Modifier.fillMaxSize(),
                topPaddingDp = 6f,
            )
        }
        when (theme.id) {
            17 -> {
                // Gradient：底部左对齐歌名 / 歌手 / 歌曲信息
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 56.dp),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink,
                        textAlign = TextAlign.Start,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = current.artist.ifBlank { current.album },
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.mutedInk,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PlaybackTrackInfo(
                        current = current,
                        color = palette.mutedInk.copy(alpha = 0.8f),
                        textAlign = TextAlign.Start,
                        horizontalPadding = 0.dp,
                        verticalPadding = 6.dp,
                    )
                }
            }

            else -> Unit
        }
    }
}

/** 12 Fit：底部 surface 面板（顶部圆角），装信息、进度条与控制区；操作行与圆点在封面下方跟随封面滑动。 */
@Composable
private fun FullBleedBottomSheet(ui: PlaybackUi) {
    // 面板是 Material surface 底，不跟封面用白字方案
    val palette = surfacePanelPalette(ui)
    val state = ui.state
    val current = ui.current
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.ink,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = current.artist.ifBlank { current.album },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedInk,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                PlaybackTrackInfo(
                    current = current,
                    color = palette.mutedInk.copy(alpha = 0.8f),
                    horizontalPadding = 0.dp,
                    verticalPadding = 6.dp,
                )
            }
            StandardSeekBar(ui, palette = palette)
            PlaybackTransport(
                state = state,
                actions = ui.actions,
                palette = palette,
                style = ui.theme.transport,
                onOpenQueue = ui.onOpenQueue,
            )
        }
    }
}
