package com.melody.player.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.melody.player.ui.i18n.Text
import com.melody.player.ui.i18n.AppLanguage
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.melody.player.data.model.LyricTiming
import com.melody.player.data.model.Lyrics
import com.melody.player.data.model.LyricsQuery
import com.melody.player.data.model.LyricsResult
import com.melody.player.data.model.LyricsSource
import com.melody.player.data.model.Track
import com.melody.player.data.AppSettings
import com.melody.player.data.PlayerActionButton
import com.melody.player.data.PlayerActionButtons
import com.melody.player.playback.NowPlaying
import com.melody.player.playback.PlayerUiState
import com.melody.player.ui.LocalToggleFavorite
import com.melody.player.ui.components.AddToPlaylistDialog
import com.melody.player.ui.components.EqualizerDialog
import com.melody.player.ui.components.KaraokeLyricText
import com.melody.player.ui.components.LyricLayout
import com.melody.player.ui.components.rememberSmoothPositionMs
import com.melody.player.ui.components.SongDetailsDialog
import com.melody.player.ui.components.shareTrackAudio
import com.melody.player.ui.components.shareTrackInfo
import com.melody.player.ui.components.showAppToast
import com.melody.player.ui.LocalDisplayPreferences
import com.melody.player.ui.LocalLyricFontScale
import com.melody.player.ui.LocalLyricOffsetMs
import com.melody.player.ui.LocalLyricSpacing
import com.melody.player.ui.LocalOnlineLyrics
import com.melody.player.ui.LocalPlayerActions
import com.melody.player.ui.LocalPlayerState
import com.melody.player.ui.LyricsNotice
import com.melody.player.ui.LyricsViewModel
import com.melody.player.ui.components.LYRIC_FOCUS_SCALE
import com.melody.player.ui.components.LYRIC_IDLE_SCALE
import com.melody.player.ui.components.LYRIC_MOTION_MS
import com.melody.player.ui.components.LyricAutoScrollShift
import com.melody.player.ui.components.LyricMotionEasing
import com.melody.player.ui.components.LyricsSearchSheet
import com.melody.player.ui.components.PlaybackSpeedDialog
import com.melody.player.ui.components.SleepTimerDialog
import com.melody.player.ui.components.lyricFocusOffsetPx
import com.melody.player.ui.components.lyricLineAlpha
import com.melody.player.ui.components.lyricLineBlurDp
import com.melody.player.ui.components.lyricRowMotion
import com.melody.player.ui.components.lyricBottomPaddingPx
import com.melody.player.ui.components.lyricEndLiftPx
import com.melody.player.ui.components.lyricEstimatedDeltaPx
import com.melody.player.ui.components.lyricScrollDeltaPx
import com.melody.player.ui.components.isLyricFocusJump
import com.melody.player.ui.components.LYRIC_JUMP_STIFFNESS
import com.melody.player.ui.components.lyricJumpDampingRatio
import com.melody.player.ui.components.nowplaying.CoverTransitions
import com.melody.player.ui.components.nowplaying.PlaybackThemedScreen
import com.melody.player.ui.components.nowplaying.PlaybackThemes
import com.melody.player.ui.components.nowplaying.PlaybackUi
import com.melody.player.ui.components.nowplaying.SnowfallOverlay
import com.melody.player.ui.components.nowplaying.buildPlaybackPalette
import com.melody.player.ui.components.nowplaying.carouselNeighbors
import com.melody.player.ui.components.nowplaying.resolveCover
import com.melody.player.ui.theme.rememberRetroColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 点击歌词行后点亮保持的时长，之后恢复原状。 */
private const val FLASH_DURATION_MS = 420L

/** 歌词内容切换（行级升级为逐字、手动换源）时的淡入淡出时长，对齐 MeiloX 的 Crossfade。 */
private const val LYRICS_CROSSFADE_MS = 300

/** 手动翻歌词后，隔多久自动回到当前行。 */
private const val MANUAL_SCROLL_RECENTER_MS = 2_000L

/** 焦点行与目标位置的差在这个像素以内就不再纠位，避免每帧抖一下。 */
private const val LYRIC_SCROLL_THRESHOLD_PX = 0.75f

/** 纠位最多重试两轮：第一轮移动布局，第二轮确认各行的视觉位置已跟上。 */
private const val LYRIC_SCROLL_CORRECTION_PASSES = 2

/** 非焦点行的模糊强度（%），与上游默认值一致。 */
private const val LYRIC_BLUR_PERCENT = 40

/** 同屏歌词从行级升级到逐字时的状态，避免在一句歌词中间突然切换渲染方式。 */
private class LyricUpgradeState {
    var lastLyrics: Lyrics? = null
    var heldKaraokeIndex: Int = -1
}

/**
 * 进度条 / 歌词行大跨度跳转时的整页弹簧动画。
 *
 * 跳转时布局会被整页滚动，但列表有滚动边界：歌曲末尾滚不动了，普通滚动的过冲会被
 * 边界直接夹掉，看起来就是「到后面跳转一下子停住、没有弹簧」。这里改为自己驱动弹簧：
 * 每一帧把「从跳转开始到现在的总位移」先交给物理滚动，滚到列表边界后剩下的部分由
 * 视觉上抬（endLift）承担 —— 这样过冲和回弹在任何位置都能完整呈现。
 * 整页一起平移，行距全程不变，不会像逐行弹簧那样把多行挤到一起。
 */
private const val LYRIC_JUMP_CORRECTION_PASSES = 2
private const val LYRIC_JUMP_CORRECTION_MS = 240

/**
 * 歌曲尾部可用滚动距离不够时，为了让当前行仍能停在焦点位，整页需要额外向上抬高的像素数。
 *
 * 尾部内边距保持最小值（2.14.3 的既定行为），所以最后十几行歌词滚到列表最底后，
 * 当前行到不了 24% 焦点位。以前遇到这种情况就停住不动，用户反馈「点到 2:40 以后
 * 歌词不会往上滚」。这里不改滚动边界，只在自动定位完成后，把整张歌词列表做一次
 * 视觉位移补偿：既让晚段歌词也能抬到焦点位，又不会让手动甩动再次冲进大片空白。
 */
private fun endLiftForState(
    state: LazyListState,
    focusIndex: Int,
    focusOffsetPx: Float,
    desiredFocusOffsetPx: Float,
): Float {
    val target = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == focusIndex } ?: return 0f
    val residual = lyricScrollDeltaPx(target.offset, focusOffsetPx, desiredFocusOffsetPx)
    return lyricEndLiftPx(state.canScrollForward, residual)
}

/** 视口顶部至少留出这么多，矮屏上焦点比例才不至于贴顶。 */
private val LYRIC_MIN_TOP_PADDING = 56.dp

/** 视口底部至少留出这么多。 */
private val LYRIC_MIN_BOTTOM_PADDING = 56.dp

// ------------------------------------------------------------------ 进度条尺寸

/**
 * 进度条两端给圆点留的余量，等于圆点最大半径。
 *
 * 不留余量的话，播到 0% / 100% 时圆点会有一半被裁掉，看起来像「圆点跑出轨道」。
 */
internal val SeekThumbInset = 8.dp

/** 圆点半径：静息 / 拖动时。 */
internal val SeekThumbRadius = 6.dp
internal val SeekThumbRadiusActive = 8.dp

/** 触点 x → 进度。扣掉两端余量，边缘附近才拖得到 0 / 1。 */
internal fun seekProgressAtX(x: Float, widthPx: Float, insetPx: Float): Float {
    val usable = (widthPx - insetPx * 2f).coerceAtLeast(1f)
    return ((x - insetPx) / usable).coerceIn(0f, 1f)
}

/** 进度 → 圆点圆心 x。与 [seekProgressAtX] 互为逆运算，缩放/拖动才对得上。 */
internal fun seekThumbCenterX(progress: Float, widthPx: Float, insetPx: Float): Float {
    val usable = (widthPx - insetPx * 2f).coerceAtLeast(0f)
    return insetPx + progress.coerceIn(0f, 1f) * usable
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    onBack: () -> Unit,
    onOpenQueue: () -> Unit = {},
    settings: AppSettings = AppSettings(),
    currentTrack: Track? = null,
    onEqualizerEnabled: (Boolean) -> Unit = {},
    onEqualizerPreset: (String) -> Unit = {},
    onEqualizerBands: (List<Int>) -> Unit = {},
) {
    val state = LocalPlayerState.current
    val actions = LocalPlayerActions.current
    val context = LocalContext.current
    val toggleFavorite = LocalToggleFavorite.current
    val current = state.current

    if (current == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "还没有正在播放的歌曲",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var showSleepTimer by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var playlistTrack by remember { mutableStateOf<Track?>(null) }
    var detailsTrack by remember { mutableStateOf<Track?>(null) }
    val actionButtons = remember(settings.playerActionButtons) {
        PlayerActionButtons.sanitize(settings.playerActionButtons)
    }
    val onPlayerAction: (PlayerActionButton) -> Unit = { action ->
        when (action) {
            PlayerActionButton.SleepTimer -> showSleepTimer = true
            PlayerActionButton.SpeedPitch -> showSpeedDialog = true
            PlayerActionButton.Equalizer -> showEqualizerDialog = true
            PlayerActionButton.Favorite -> toggleFavorite(current.id)
            PlayerActionButton.AddToPlaylist -> currentTrack?.let { playlistTrack = it }
            PlayerActionButton.TrackDetails -> currentTrack?.let { detailsTrack = it }
            PlayerActionButton.ShareAudioFile -> currentTrack?.let { shareTrackAudio(context, it) }
            PlayerActionButton.ShareSongInfo -> currentTrack?.let { shareTrackInfo(context, it) }
            PlayerActionButton.PlayNext -> currentTrack?.let {
                actions.playNext(it)
                showAppToast(context, "已设为下一首播放")
            }
            PlayerActionButton.AddToQueue -> currentTrack?.let {
                actions.addToQueue(it)
                showAppToast(context, "已加入播放队列")
            }
        }
    }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val lyricsViewModel: LyricsViewModel = viewModel()
    val lyricsSearchState by lyricsViewModel.searchState.collectAsStateWithLifecycle()

    // 播放页外观全部由设置里的「显示偏好」驱动（主题 / 换歌动效 / 轮播 / 雪花 / 模糊）。
    val prefs = LocalDisplayPreferences.current
    val theme = remember(prefs.playbackTheme) { PlaybackThemes.forId(prefs.playbackTheme) }
    val cover = remember(theme) { resolveCover(theme) }
    val transition = remember(prefs.albumCoverTransform) {
        CoverTransitions.forId(prefs.albumCoverTransform)
    }

    val retro = rememberRetroColors(current.albumId)
    val gradientTop by animateColorAsState(retro.gradientTop, tween(560), label = "gradientTop")
    val gradientMiddle by animateColorAsState(retro.gradientMiddle, tween(560), label = "gradientMiddle")
    val gradientBottom by animateColorAsState(retro.gradientBottom, tween(560), label = "gradientBottom")

    // 轮播只取队列里紧邻的前后两首，不循环；当前曲不在队列里时不显示邻居。
    val neighbors = remember(state.queue, current.id) { carouselNeighbors(state.queue, current.id) }

    val scheme = MaterialTheme.colorScheme
    val darkSurface = scheme.surface.luminance() < 0.35f
    val solidBase = lerp(scheme.surface, retro.accent, 0.72f)
    val palette = remember(theme, retro, scheme, darkSurface, solidBase) {
        buildPlaybackPalette(theme, retro, scheme, darkSurface, solidBase)
    }
    val scope = rememberCoroutineScope()

    val ui = PlaybackUi(
        theme = theme,
        cover = cover,
        transition = transition,
        prefs = prefs,
        state = state,
        current = current,
        actions = actions,
        retro = retro,
        palette = palette,
        pagerState = pagerState,
        neighbors = neighbors,
        gradientTop = gradientTop,
        gradientMiddle = gradientMiddle,
        gradientBottom = gradientBottom,
        solidBase = solidBase,
        darkSurface = darkSurface,
        lyricsPage = { LyricsPage(state, accent = retro.accent, viewModel = lyricsViewModel) },
        onBack = onBack,
        actionButtons = actionButtons,
        onPlayerAction = onPlayerAction,
        equalizerEnabled = settings.equalizerEnabled,
        onOpenQueue = onOpenQueue,
        onSelectPage = { page -> scope.launch { pagerState.animateScrollToPage(page) } },
    )

    Box(modifier = Modifier.fillMaxSize()) {
        PlaybackThemedScreen(ui)
        // 雪花画在所有内容之上，但不带任何 pointerInput/clickable，不会拦住点击或翻页
        if (prefs.snowfall) {
            SnowfallOverlay(
                modifier = Modifier.fillMaxSize(),
                flakeColor = if (darkSurface) Color.White else Color(0xFF9DC3F0),
            )
        }
        // 搜索歌词弹层画在播放页根布局最上层，才能盖住底部播放控制区
        if (lyricsSearchState.visible) {
            LyricsSearchSheet(
                state = lyricsSearchState,
                onDismiss = lyricsViewModel::closeLyricsSearch,
                onTitleChange = lyricsViewModel::updateSearchTitle,
                onArtistChange = lyricsViewModel::updateSearchArtist,
                onSearch = lyricsViewModel::submitLyricsSearch,
                onApply = lyricsViewModel::applyLyricsCandidate,
            )
        }
    }

    if (showSleepTimer) {
        SleepTimerDialog(
            state = state.sleepTimer,
            onSelect = actions.setSleepTimer,
            onSelectCustom = actions.setSleepTimerCustom,
            onDismiss = { showSleepTimer = false },
        )
    }

    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            speed = state.playbackSpeed,
            pitchSemitones = state.playbackPitchSemitones,
            onSpeedChange = actions.setPlaybackSpeed,
            onPitchChange = actions.setPlaybackPitchSemitones,
            onDismiss = { showSpeedDialog = false },
        )
    }

    if (showEqualizerDialog) {
        EqualizerDialog(
            enabled = settings.equalizerEnabled,
            preset = settings.equalizerPreset,
            bandLevels = settings.equalizerBandLevels,
            onEnabledChange = onEqualizerEnabled,
            onPresetChange = onEqualizerPreset,
            onBandsChange = onEqualizerBands,
            onDismiss = { showEqualizerDialog = false },
        )
    }

    playlistTrack?.let { track ->
        AddToPlaylistDialog(
            track = track,
            onDismiss = { playlistTrack = null },
        )
    }

    detailsTrack?.let { track ->
        SongDetailsDialog(
            track = track,
            onDismiss = { detailsTrack = null },
        )
    }
}

// ------------------------------------------------------------------ 歌词页

@Composable
private fun LyricsPage(state: PlayerUiState, accent: Color, viewModel: LyricsViewModel) {
    val current = state.current ?: return
    val onlineEnabled = LocalOnlineLyrics.current
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 记下点击「导入歌词」时正在播放的曲目：文件选择器打开期间即使用户切了歌，
    // 返回后也只会导入到当初那首歌，不会把别的歌的歌词写错位置。
    var importTrackId by remember { mutableStateOf<Long?>(null) }
    val lrcPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = importTrackId
        if (uri != null && target != null) {
            // 导入 + 强制刷新都交给 ViewModel 的 viewModelScope：滑走歌词页也不会把 IO 取消。
            viewModel.importManualLyrics(trackId = target, uri = uri)
        }
    }
    val launchImport: () -> Unit = {
        importTrackId = current.id
        // .lrc 没有统一的 MIME 类型（常见 text/plain、application/octet-stream 或空），
        // 所以只能用 */*，再靠内容解码 + LRC 解析校验。
        lrcPicker.launch(arrayOf("*/*"))
    }

    LaunchedEffect(current.id, current.title, onlineEnabled) {
        viewModel.load(
            query = LyricsQuery(
                id = current.id,
                path = current.path,
                title = current.title,
                artist = current.artist,
                album = current.album,
                durationMs = current.durationMs,
            ),
            onlineEnabled = onlineEnabled,
        )
    }

    // 手动导入 / 移除的一次性结果提示：弹 Toast 后清掉，避免页面重建时重复弹。
    LaunchedEffect(notice) {
        val currentNotice = notice ?: return@LaunchedEffect
        val text = when (currentNotice) {
            is LyricsNotice.Imported -> "已导入手动歌词"
            is LyricsNotice.ImportFailed -> "导入歌词失败：${currentNotice.message}"
            is LyricsNotice.Removed -> "已移除手动歌词"
            is LyricsNotice.RemoveFailed -> "移除手动歌词失败：${currentNotice.message}"
            is LyricsNotice.Applied -> "已应用所选歌词"
            is LyricsNotice.ApplyFailed -> "应用歌词失败：${currentNotice.message}"
        }
        Toast.makeText(context.applicationContext, AppLanguage.translate(text), Toast.LENGTH_SHORT).show()
        viewModel.consumeNotice()
    }

    val result = ui.result
    when {
        ui.loading -> LyricsLoading(onlineEnabled)

        result.isEmpty -> NoLyrics(
            onlineEnabled = onlineEnabled,
            message = result.message,
            onRetry = viewModel::retry,
            onImport = launchImport,
            onSearch = viewModel::openLyricsSearch,
        )

        else -> key(current.id) {
            LyricsContent(
                result = result,
                positionMs = state.positionMs,
                isPlaying = state.isPlaying,
                playbackSpeed = state.playbackSpeed,
                accent = accent,
                onRemoveManual = { viewModel.removeManualLyrics(current.id) },
                onSearch = viewModel::openLyricsSearch,
            )
        }
    }
}

@Composable
private fun LyricsContent(
    result: LyricsResult,
    positionMs: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    accent: Color,
    onRemoveManual: () -> Unit,
    onSearch: () -> Unit,
) {
    val lyrics = result.lyrics ?: return
    val fontScale = LocalLyricFontScale.current
    val spacing = LocalLyricSpacing.current.dp
    // 歌词时间偏移（正数 = 歌词延后）：有效位置 = 进度 + 偏移，所有定位/滚动都基于它。
    val offsetMs = LocalLyricOffsetMs.current
    // 默认版式：16sp 正文基准 × 1.2 = 19.2sp、行高 1.2em、字重 700。
    // base.fontSize 理论上恒为 16sp；若被主题改成未指定则回退到 16sp 常量。
    val baseFontSp = MaterialTheme.typography.bodyLarge.fontSize.value
        .takeIf { it.isFinite() && it > 0f } ?: LyricLayout.BASE_FONT_SP
    val mainFontSp = LyricLayout.mainFontSp(baseFontSp, fontScale)
    val lyricStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = mainFontSp.sp,
        lineHeight = LyricLayout.lineHeightSp(mainFontSp).sp,
        fontWeight = FontWeight.Bold,
    )
    val actions = LocalPlayerActions.current
    val density = LocalDensity.current

    // 纯文本歌词没有时间轴：不做焦点动效，整篇一样亮。
    val hasTimeline = lyrics.synced
    // 有逐字时间轴时按帧外推播放进度，逐字高亮才能连续推进（行级歌词不需要多跑帧循环）。
    val karaokePosition = rememberSmoothPositionMs(
        positionMs = positionMs,
        isPlaying = isPlaying && hasTimeline && lyrics.hasWordTiming,
        playbackSpeed = playbackSpeed,
    )
    // 偏移变化会触发重组，这里立即按新偏移重算当前行；下方 LaunchedEffect 也会重新定位。
    val activeIndex = if (hasTimeline) {
        LyricTiming.activeIndexAt(lyrics, positionMs, offsetMs)
    } else {
        -1
    }
    // 还没唱到第一句时，布局先锚在第一行
    val focusIndex = if (activeIndex >= 0) activeIndex else 0

    // 行级 → 逐字升级时，如果正好在一句歌词中间，原先这一行是整行强调色；
    // 若立刻改用逐字渲染，就只剩已唱的字是强调色，看起来像突然闪了一下。
    // 把当前这句继续按行级渲染（整行强调），等播放自然换到下一句后再启用逐字，
    // 这样升级对用户完全无感；列表、滚动和逐行动画的状态也都保留不重置。
    val upgradeState = remember { LyricUpgradeState() }
    val previousLyrics = upgradeState.lastLyrics
    if (previousLyrics !== lyrics) {
        val previousActive = previousLyrics?.let {
            if (it.synced) LyricTiming.activeIndexAt(it, positionMs, offsetMs) else -1
        } ?: -1
        val upgradedInPlace = previousLyrics != null && previousLyrics.synced &&
            !previousLyrics.hasWordTiming && lyrics.hasWordTiming &&
            activeIndex >= 0 && previousActive == activeIndex
        upgradeState.heldKaraokeIndex = if (upgradedInPlace) activeIndex else -1
        upgradeState.lastLyrics = lyrics
    } else if (upgradeState.heldKaraokeIndex >= 0 &&
        activeIndex != upgradeState.heldKaraokeIndex
    ) {
        upgradeState.heldKaraokeIndex = -1
    }
    val holdLineLevelHighlight = activeIndex >= 0 &&
        activeIndex == upgradeState.heldKaraokeIndex

    // 点击瞬间短暂点亮的行；tick 用于每次点击都重新计时
    var flashIndex by remember { mutableIntStateOf(-1) }
    var flashTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(flashTick) {
        if (flashTick > 0) {
            delay(FLASH_DURATION_MS)
            flashIndex = -1
        }
    }

    val listState = rememberLazyListState()
    val userDragging by listState.interactionSource.collectIsDraggedAsState()
    // 手指松开后的惯性滑动也属于「用户正在翻歌词」：这段时间布局每帧都在动，
    // 若还让每行弹簧去追上一帧的位置，行会被画到彼此重叠、错位的地方，看起来像
    // 歌词整片糊掉/消失。等滚动真正停下后再恢复弹簧动效。
    val isScrollInProgress = listState.isScrollInProgress
    val autoScrollShift = remember(listState) { LyricAutoScrollShift() }
    // 换歌后重新做一次「不带动画的定位」，否则会从上一首的位置滑过去。
    // 外层按 trackId 做 key，同一首歌内行级歌词升级成逐字歌词时不会重置这些状态。
    var hasPositioned by remember { mutableStateOf(false) }
    // 上一次已经对齐完成的焦点行。当前焦点与它相隔超过一行时说明这次是跳转，
    // 期间停用逐行弹簧、改由整张列表做带过冲的弹簧滚动；连续快速点进度条时
    // 旧值一直保留到真正对齐完成，所以整段跳转都走同一套整页动画。
    var settledFocusIndex by remember { mutableIntStateOf(-1) }
    // 整张歌词列表的视觉上抬量（像素）：尾部滚动不够时的补偿，以及跳转时越过列表边界
    // 的过冲/回弹都在这里。只影响绘制位置，不扩大列表滚动范围，所以手动翻歌词不会
    // 再次滚进空白。由下面的自动定位协程统一驱动，取消时停在当前值、下一次接着动。
    var endLift by remember { mutableFloatStateOf(0f) }
    // 手动翻歌词时先让人读完，松手 2 秒后才回到当前行
    var deferAutoScroll by remember { mutableStateOf(false) }
    LaunchedEffect(userDragging) {
        if (userDragging) {
            deferAutoScroll = true
        } else if (deferAutoScroll) {
            delay(MANUAL_SCROLL_RECENTER_MS)
            deferAutoScroll = false
        }
    }
    suspend fun animateLyricLift(target: Float) {
        val start = endLift
        if (abs(target - start) < 0.01f) {
            endLift = target
            return
        }
        animate(
            initialValue = start,
            targetValue = target,
            animationSpec = tween(durationMillis = LYRIC_MOTION_MS, easing = LyricMotionEasing),
        ) { value, _ -> endLift = value }
        endLift = target
    }

    Column(Modifier.fillMaxSize()) {
        LyricsSourceBadge(
            result = result,
            offsetMs = offsetMs,
            onRemoveManual = onRemoveManual,
            onSearch = onSearch,
        )
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            val viewportPx = with(density) { maxHeight.toPx() }
            val minTopPx = with(density) { LYRIC_MIN_TOP_PADDING.toPx() }
            val focusOffsetPx = lyricFocusOffsetPx(viewportPx, minTopPx)
            val focusOffsetDp = with(density) { focusOffsetPx.toDp() }
            // 尾部只保留最小留白：不再预留足以让末行顶到焦点位的四分之三屏空白，
            // 否则大幅上滑/甩动会滚进空白区，看起来像歌词整屏消失、两秒后回正才回来。
            val bottomPaddingDp = with(density) {
                lyricBottomPaddingPx(LYRIC_MIN_BOTTOM_PADDING.toPx()).toDp()
            }
            val focusJump = isLyricFocusJump(settledFocusIndex, focusIndex)

            // 焦点行停在视口 24% 处，不是正中。
            //
            // 正常换行（相邻焦点行）：布局直接 dispatchRawDelta 跳到目标位置，再由每一行
            // 自己的弹簧把「视觉位置」从旧处追回来，按行距错峰启动 —— 自上而下的波浪。
            // 大跨度跳转（进度条 / 点歌词行 / 改偏移，跨 >1 行）：整页用带过冲回弹的慢弹簧
            // 滚到新位置，行距全程不变、不会挤压重叠；跳转期间逐行弹簧停用（focusJump）。
            // 滚到列表末尾后还没走完的位移交给 endLift，过冲不会被滚动边界夹掉。
            // offsetMs 也作为 key：改偏移后即使当前行没变，也会重新对齐焦点行。
            LaunchedEffect(focusIndex, activeIndex, hasTimeline, userDragging, deferAutoScroll, focusOffsetPx, offsetMs) {
                if (!hasTimeline) {
                    endLift = 0f
                    return@LaunchedEffect
                }
                if (userDragging || deferAutoScroll) {
                    animateLyricLift(0f)
                    return@LaunchedEffect
                }
                // 视口还没测量出来时不要定位，否则焦点行会先落到页头顶部再弹回来
                val viewport = snapshotFlow {
                    listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
                }.filter { it > 0 }.first()
                val desired = lyricFocusOffsetPx(viewport.toFloat(), minTopPx)
                if (!hasPositioned) {
                    listState.scrollToItem(focusIndex, 0)
                    hasPositioned = true
                    withFrameNanos { }
                    endLift = endLiftForState(listState, focusIndex, focusOffsetPx, desired)
                    settledFocusIndex = focusIndex
                    return@LaunchedEffect
                }
                // 焦点行当前距离焦点位还差多少像素（正数 = 还要继续向上滚）。
                // 目标行还在屏幕外时用可见行的平均高度估算，和 Compose 内部同一套思路。
                fun currentDelta(): Float? {
                    val info = listState.layoutInfo
                    val visible = info.visibleItemsInfo
                    val target = visible.firstOrNull { it.index == focusIndex }
                    if (target != null) {
                        return lyricScrollDeltaPx(target.offset, focusOffsetPx, desired)
                    }
                    val first = visible.firstOrNull() ?: return null
                    val averageSize = visible.sumOf { it.size }.toFloat() / visible.size +
                        info.mainAxisItemSpacing
                    return lyricEstimatedDeltaPx(
                        firstVisibleIndex = first.index,
                        firstVisibleOffsetPx = first.offset,
                        averageItemSizePx = averageSize,
                        targetIndex = focusIndex,
                    )
                }
                if (isLyricFocusJump(settledFocusIndex, focusIndex)) {
                    // 从当前视觉位置出发：已有上抬量算进起始状态，避免新跳转时画面突然掉下去。
                    val startLift = endLift
                    var appliedScroll = 0f
                    var appliedLift = startLift

                    // 把「从跳转开始到现在的总位移」落实到物理滚动；滚到边界后剩下的部分
                    // 记到 appliedLift（视觉上抬/下移）。反向回弹时先收回上抬量，再往回滚。
                    fun applyTotal(total: Float) {
                        val realized = appliedScroll + appliedLift - startLift
                        val remaining = total - realized
                        if (remaining > 0f) {
                            val consumed = listState.dispatchRawDelta(remaining)
                            appliedScroll += consumed
                            val rest = remaining - consumed
                            if (rest > 0f) appliedLift += rest
                        } else if (remaining < 0f) {
                            var back = -remaining
                            if (appliedLift > 0f) {
                                val lowered = minOf(appliedLift, back)
                                appliedLift -= lowered
                                back -= lowered
                            }
                            if (back > 0f) {
                                appliedScroll += listState.dispatchRawDelta(-back)
                            }
                        }
                        endLift = appliedLift
                    }

                    val startDelta = currentDelta()
                    if (startDelta == null) {
                        settledFocusIndex = focusIndex
                        return@LaunchedEffect
                    }
                    val displacement = startDelta - startLift
                    if (abs(displacement) > LYRIC_SCROLL_THRESHOLD_PX) {
                        animate(
                            initialValue = 0f,
                            targetValue = displacement,
                            animationSpec = spring(
                                dampingRatio = lyricJumpDampingRatio(displacement),
                                stiffness = LYRIC_JUMP_STIFFNESS,
                                visibilityThreshold = LYRIC_SCROLL_THRESHOLD_PX,
                            ),
                        ) { value, _ -> applyTotal(value) }
                        applyTotal(displacement)
                    }
                    withFrameNanos { }
                    // 估算距离带来的少量误差用不弹的短缓动精确收尾；正常两轮内到位。
                    // 被新的点击取消时会在这里抛出取消、不会把 settledFocusIndex 标成已完成，
                    // 下一次继续走跳转分支，连续快点也能顺畅追上。
                    var total = displacement
                    repeat(LYRIC_JUMP_CORRECTION_PASSES) {
                        val delta = currentDelta() ?: return@repeat
                        // 尾部滚不动时 delta 不为 0，但 endLift 正好补偿同样的量，
                        // 真正还要修正的视觉误差是两者之差。
                        val visualError = delta - endLift
                        if (abs(visualError) <= LYRIC_SCROLL_THRESHOLD_PX) return@repeat
                        val next = total + visualError
                        animate(
                            initialValue = total,
                            targetValue = next,
                            animationSpec = tween(
                                durationMillis = LYRIC_JUMP_CORRECTION_MS,
                                easing = LyricMotionEasing,
                            ),
                        ) { value, _ -> applyTotal(value) }
                        applyTotal(next)
                        total = next
                        withFrameNanos { }
                    }
                    withFrameNanos { }
                    settledFocusIndex = focusIndex
                    return@LaunchedEffect
                }
                for (pass in 0 until LYRIC_SCROLL_CORRECTION_PASSES) {
                    val items = listState.layoutInfo.visibleItemsInfo
                    if (items.isEmpty()) continue
                    val target = items.firstOrNull { it.index == focusIndex }
                    if (target == null) {
                        // 目标行不在视口内（跳转跨度大）：直接落位，下一轮确认
                        listState.scrollToItem(focusIndex, 0)
                    } else {
                        // item.offset 不含顶部 contentPadding，实际位置还要加上焦点位这段内边距
                        val delta = lyricScrollDeltaPx(target.offset, focusOffsetPx, desired)
                        if (abs(delta) <= LYRIC_SCROLL_THRESHOLD_PX) break
                        if (!listState.isScrollInProgress) {
                            autoScrollShift.record(delta)
                            listState.dispatchRawDelta(delta)
                        }
                    }
                    withFrameNanos { }
                }
                // 再等一帧，让各行在弹簧停用期间把位置对齐到最终布局，然后才恢复弹簧
                withFrameNanos { }
                val liftTarget = endLiftForState(listState, focusIndex, focusOffsetPx, desired)
                settledFocusIndex = focusIndex
                animateLyricLift(liftTarget)
            }

            // 歌词内容变化（例如行级歌词后台升级为逐字歌词）时与 MeiloX 一样做淡入淡出，
            // 不直接硬切整块歌词；两层共用同一个 listState，滚动位置保持在当前播放行。
            Crossfade(
                targetState = lyrics,
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, -endLift.roundToInt()) },
                animationSpec = tween(durationMillis = LYRICS_CROSSFADE_MS),
                label = "lyricsContent",
            ) { shownLyrics ->
                val shownHasTimeline = shownLyrics.synced
                val shownActiveIndex = if (shownHasTimeline) {
                    LyricTiming.activeIndexAt(shownLyrics, positionMs, offsetMs)
                } else {
                    -1
                }
                val shownFocusIndex = if (shownActiveIndex >= 0) shownActiveIndex else 0
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        // MeiloX 的歌词视觉左边距 28dp = 列表外侧 12dp + 行内 16dp。
                        start = LyricLayout.LIST_HORIZONTAL_DP.dp,
                        end = LyricLayout.LIST_HORIZONTAL_DP.dp,
                        top = focusOffsetDp,
                        bottom = bottomPaddingDp,
                    ),
                ) {
                    itemsIndexed(
                        items = shownLyrics.lines,
                        // 只按行号做 key：同一首歌行级升级为逐字时行状态（缩放/颜色动画）原地保留，
                        // 不重建整行节点，避免切换瞬间的闪烁。
                        key = { index, _ -> "lyric-$index" },
                    ) { index, line ->
                        val active = shownHasTimeline && index == shownActiveIndex
                        val flashing = index == flashIndex
                        val distance = if (shownHasTimeline) {
                            (index - shownFocusIndex).coerceIn(-4, 4)
                        } else {
                            0
                        }
                        // 焦点行不放大，只把其它行缩小 —— 与参考实现一致：
                        // 放大焦点行会改变这一行的测量高度，LazyColumn 必须重新排版，滚动就顿了。
                        val scale by animateFloatAsState(
                            targetValue = if (!shownHasTimeline || active) LYRIC_FOCUS_SCALE else LYRIC_IDLE_SCALE,
                            animationSpec = tween(durationMillis = LYRIC_MOTION_MS, easing = LyricMotionEasing),
                            label = "lyricScale",
                        )
                        // 焦点行 1.0，其余按行距递减到 0.13：越远越淡，层次由这一个值统一控制
                        val lineAlpha by animateFloatAsState(
                            targetValue = if (!shownHasTimeline || active) {
                                1f
                            } else {
                                lyricLineAlpha(distance, false)
                            },
                            animationSpec = tween(durationMillis = LYRIC_MOTION_MS, easing = LyricMotionEasing),
                            label = "lyricAlpha",
                        )
                        val color by animateColorAsState(
                            targetValue = when {
                                flashing -> MaterialTheme.colorScheme.onSurface
                                active -> accent
                                shownHasTimeline -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(durationMillis = if (flashing) 80 else LYRIC_MOTION_MS),
                            label = "lyricColor",
                        )
                        // 点击时短暂亮起的一层柔光，随后淡出恢复原状
                        val flashAlpha by animateFloatAsState(
                            targetValue = if (flashing) 1f else 0f,
                            animationSpec = tween(durationMillis = if (flashing) 70 else 380),
                            label = "lyricFlash",
                        )
                        // 只有离焦点行两行开外的行才模糊；手动拖动时全部保持清晰
                        val blurDp = if (shownHasTimeline && !active && !userDragging) {
                            lyricLineBlurDp(distance, LYRIC_BLUR_PERCENT)
                        } else {
                            0f
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                // 每行自己追布局位置：布局瞬移，视觉滑过去
                                .lyricRowMotion(
                                    targetY = {
                                        listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.key == "lyric-$index" }
                                            ?.offset?.toFloat()
                                    },
                                    enabled = shownHasTimeline && !userDragging && !isScrollInProgress && !focusJump,
                                    distance = distance,
                                    maxTravelPx = viewportPx,
                                    enterShift = autoScrollShift,
                                )
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.copy(alpha = 0.16f * flashAlpha))
                                // 关掉默认水波纹（整行的涟漪看起来就像一块大色块），
                                // 点击反馈统一由上面的短暂点亮承担
                                .clickable(
                                    enabled = shownHasTimeline,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    flashIndex = index
                                    flashTick++
                                    // 有效位置 = 进度 + 偏移，所以要落到这一行，seek 目标 = 行时间 - 偏移（>=0）。
                                    if (line.timeMs >= 0) {
                                        actions.seekTo(LyricTiming.seekTargetMs(line.timeMs, offsetMs))
                                    }
                                }
                                // 对齐 MeiloX：行内边距上下 spacing(默认 8dp) / 左右 16dp，
                                // 行底再多 1dp 行间隔（相邻两行视觉间距 8 + 1 + 8 = 17dp）。
                                .padding(
                                    horizontal = LyricLayout.ROW_HORIZONTAL_DP.dp,
                                    vertical = spacing,
                                )
                                .padding(bottom = LyricLayout.ROW_SEPARATION_DP.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (active && line.hasWordTiming && !holdLineLevelHighlight) {
                                // 逐字歌词：当前行按进度从底色字扫到强调色（高亮色沿用主题强调色）。
                                KaraokeLyricText(
                                    line = line,
                                    progressMs = karaokePosition.value + offsetMs,
                                    baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                    highlightColor = color,
                                    style = lyricStyle,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                            alpha = lineAlpha
                                            // 左对齐：以左边缘中点为中心缩放，视线不会被往右推
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .then(if (blurDp > 0f) Modifier.blur(blurDp.dp) else Modifier),
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    color = color,
                                    style = lyricStyle,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                            alpha = lineAlpha
                                            // 左对齐：以左边缘中点为中心缩放，视线不会被往右推
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .then(if (blurDp > 0f) Modifier.blur(blurDp.dp) else Modifier),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsSourceBadge(
    result: LyricsResult,
    offsetMs: Int,
    onRemoveManual: () -> Unit,
    onSearch: () -> Unit,
) {
    val lyrics = result.lyrics
    val label = result.sourceLabel ?: return
    // 纯文本歌词没有时间轴，不会跟着播放滚动 —— 这里直接说明，免得以为是坏了
    val hint = if (lyrics != null && !lyrics.synced) " · 无时间轴" else ""
    // 偏移非 0 时在来源行给出提示，例如「偏移 +0.5s」（正数 = 歌词延后）
    val offsetHint = LyricTiming.formatOffset(offsetMs)?.let { " · 偏移 $it" }.orEmpty()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        // 原来是个灰底胶囊，在深色渐变上发脏、又比歌词本身更抢眼；
        // 改成一行 11sp 的轻量说明，信息还在，但退回背景层。
        // 文本居中，两侧对称留白，长文案自动省略不重叠。
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 78.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (result.source == LyricsSource.ONLINE) Icons.Rounded.Cloud else Icons.Rounded.Notes,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label + hint + offsetHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 已有歌词时仍可重新搜索 / 手动换源；仅手动来源保留一个移除按钮，方便撤销。
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onSearch,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "搜索歌词",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp),
                )
            }
            if (result.source == LyricsSource.MANUAL || result.source == LyricsSource.MANUAL_SELECTED) {
                IconButton(
                    onClick = onRemoveManual,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "移除手动歌词",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsLoading(onlineEnabled: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(18.dp))
        Text(
            text = if (onlineEnabled) "正在获取在线歌词…" else "正在读取歌词…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NoLyrics(
    onlineEnabled: Boolean,
    message: String?,
    onRetry: () -> Unit,
    onImport: () -> Unit,
    onSearch: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Notes,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(text = "暂无歌词", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            text = buildString {
                if (!message.isNullOrBlank()) {
                    append(message)
                    append("\n")
                }
                append("可以手动导入 .lrc / .ttml / .yrc / .qrc / .krc 歌词文件")
                if (onlineEnabled) {
                    append("，也可以重新搜索在线歌词。")
                } else {
                    append("；在线歌词已在设置中关闭，\n可在设置里开启后自动搜索。")
                }
                append("\n（Android 13 起，放在歌曲同目录的 .lrc 可能无法读取）")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        // 无歌词时最直接的补救方式：系统文件选择器选一个本地歌词文件导入
        Button(onClick = onImport) {
            Icon(
                imageVector = Icons.Rounded.FileOpen,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("导入歌词")
        }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onSearch) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("搜索歌词")
        }
        if (onlineEnabled) {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onRetry) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("重新搜索在线歌词")
            }
        }
    }
}
