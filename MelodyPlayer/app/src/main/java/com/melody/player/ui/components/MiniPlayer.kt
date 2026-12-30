package com.melody.player.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.melody.player.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.melody.player.playback.PlayerUiState
import com.melody.player.playback.QueueItem
import com.melody.player.ui.LocalFavoriteIds
import com.melody.player.ui.LocalToggleFavorite
import com.melody.player.ui.PlayerActions
import com.melody.player.ui.theme.rememberRetroColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 迷你播放器的高度。抽屉收起时面板退到「底部栏顶边」，面板顶部这一条正好是这么高 ——
 * 两处必须用同一个值，否则收起后会和底栏错开几个像素。
 */
val MiniPlayerHeight = 56.dp

/** 迷你播放器左右滑动：位移超过它、或甩动速度超过 [MINI_SWIPE_FLING_DP_PER_SEC]，松手即切歌。 */
internal const val MINI_SWIPE_THRESHOLD_DP = 56f
internal const val MINI_SWIPE_FLING_DP_PER_SEC = 800f

/** 过阈值后把目标页送到中心的动画时长（毫秒）。 */
internal const val MINI_SWIPE_SETTLE_MS = 220

/** 没过阈值时回弹到原位的动画时长（毫秒）。 */
internal const val MINI_SWIPE_REBOUND_MS = 200

/** 提交跳转后等待播放状态追上的兜底时长（毫秒）：超时就撤掉 pending，不能一直停在目标曲上。 */
internal const val MINI_SWIPE_PENDING_TIMEOUT_MS = 700L

/**
 * 根据拖动位移与松手速度决定迷你播放器要切哪首歌。
 *
 * 返回值：`-1` 上一曲，`1` 下一曲，`0` 回弹（不切歌）。
 * 向左滑（位移/速度为负）是下一曲；没有下一曲时不允许切到不存在的歌。
 * [hasPrevious] 默认 `true`，兼容旧的调用方；没有上一曲时向右滑同样只能回弹。
 */
internal fun miniSwipeAction(
    offsetPx: Float,
    velocityPxPerSecond: Float,
    thresholdPx: Float,
    flingPxPerSecond: Float,
    hasNext: Boolean,
    hasPrevious: Boolean = true,
): Int {
    val wantsNext = offsetPx <= -thresholdPx || velocityPxPerSecond <= -flingPxPerSecond
    if (wantsNext) return if (hasNext) 1 else 0
    val wantsPrevious = offsetPx >= thresholdPx || velocityPxPerSecond >= flingPxPerSecond
    return if (wantsPrevious && hasPrevious) -1 else 0
}

/** 三页轮播里当前页的相邻页下标；previous / next 为 null 表示该方向没有相邻项、不能往那边拖。 */
internal data class MiniSwipeNeighbors(
    val currentIndex: Int,
    val previousIndex: Int?,
    val nextIndex: Int?,
)

/**
 * 找出队列里当前曲的下标：优先用 [QueueItem.isCurrent] 标记；
 * 状态尚未标出当前曲时，退回用 [currentTrackId] 匹配；都找不到返回 `-1`。
 */
internal fun miniSwipeCurrentIndex(
    queue: List<QueueItem>,
    currentTrackId: Long? = null,
): Int {
    val flagged = queue.indexOfFirst { it.isCurrent }
    if (flagged >= 0) return flagged
    if (currentTrackId == null) return -1
    return queue.indexOfFirst { it.trackId == currentTrackId }
}

/**
 * 按当前页下标计算三页轮播的相邻页下标。
 *
 * - [currentIndex] 不在 `0 until queueSize` 内（空队列、找不到当前曲）时安全返回全 null；
 * - 下一首 = 当前 + 1；到队尾时仅当 [hasNext] 为 true 且队列不止一项才绕回队首；
 * - 上一首 = 当前 - 1；到队首时仅当 [repeatMode] 为 [Player.REPEAT_MODE_ALL] 且队列不止一项才绕回队尾；
 * - 只有一首歌时不绕回自己：绕回自身只会得到一页重复内容，没有过渡意义。
 */
internal fun miniSwipeNeighborsAt(
    currentIndex: Int,
    queueSize: Int,
    hasNext: Boolean,
    repeatMode: Int,
): MiniSwipeNeighbors {
    if (currentIndex !in 0 until queueSize) return MiniSwipeNeighbors(-1, null, null)
    val canWrap = queueSize > 1
    val previousIndex = when {
        currentIndex > 0 -> currentIndex - 1
        repeatMode == Player.REPEAT_MODE_ALL && canWrap -> queueSize - 1
        else -> null
    }
    val nextIndex = when {
        currentIndex < queueSize - 1 -> currentIndex + 1
        hasNext && canWrap -> 0
        else -> null
    }
    return MiniSwipeNeighbors(currentIndex, previousIndex, nextIndex)
}

/**
 * 直接从播放队列定位当前曲并算出相邻页下标（[miniSwipeCurrentIndex] + [miniSwipeNeighborsAt] 的组合）。
 */
internal fun miniSwipeNeighbors(
    queue: List<QueueItem>,
    hasNext: Boolean,
    repeatMode: Int,
    currentTrackId: Long? = null,
): MiniSwipeNeighbors = miniSwipeNeighborsAt(
    currentIndex = miniSwipeCurrentIndex(queue, currentTrackId),
    queueSize = queue.size,
    hasNext = hasNext,
    repeatMode = repeatMode,
)

/**
 * 滑动提交后「目标曲已就位、但 state 还没追上」的占位：
 * 目标下标 + 目标曲 id 用来核对是否到位；[fromTrackId] 是提交那一刻正显示在中心的曲目，
 * 用来区分「state 还没追上（仍是旧曲）」与「等待期间又发生了外部切歌（既不是旧曲也不是目标曲）」。
 */
private data class PendingSwipe(val index: Int, val trackId: Long, val fromTrackId: Long)

/** 三页轮播里一页要展示的内容（当前曲与相邻预览曲共用）。 */
private data class MiniSwipePageData(
    val trackId: Long,
    val albumId: Long,
    val title: String,
)

/** 页面在轮播里的角色：决定它相对中心的位置（左 / 中 / 右）。 */
private enum class MiniSwipePageRole { Previous, Center, Next }

/**
 * 一页的完整描述。[key] 只跟「队列下标 + 曲目 id」有关，不跟角色有关 ——
 * 提交滑动时目标页从 Next 变成 Center、旧当前页从 Center 变成 Previous，
 * 但 key 不变，Compose 会保留同一份页面内容（封面加载状态等），切换不会闪。
 */
private data class MiniSwipePageEntry(
    val key: String,
    val role: MiniSwipePageRole,
    val page: MiniSwipePageData,
    val progress: Float,
    val nextEnabled: Boolean,
    val interactive: Boolean,
)

/**
 * 底部迷你播放器（Retro 风格）：整条用封面主色铺底，无卡片留白、无圆角，
 * 布局为「封面 40dp + 单行歌名 + 上一曲 / 播放暂停 / 下一曲」。
 *
 * 左右滑切歌是「三页轮播」：当前页跟手走，上一首预览页在左侧、下一首预览页在右侧，
 * 从对侧滑入并居中；松手没过阈值回弹，过阈值把目标页送到中心后提交队列跳转。
 * 其余内容整体裁切在迷你播放器条内，不会画到条外。
 *
 * 它在 RetroMusicPlayer 里是**播放页面板顶部的一条**，跟着面板一起上下走；
 * 上下滑手势由宿主的面板统一接管，这里只负责被点击时展开。
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    actions: PlayerActions,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = state.current ?: return
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { MINI_SWIPE_THRESHOLD_DP.dp.toPx() }
    val swipeFlingPx = with(density) { MINI_SWIPE_FLING_DP_PER_SEC.dp.toPx() }
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    var swipeWidth by remember { mutableFloatStateOf(0f) }
    var swipeJob by remember { mutableStateOf<Job?>(null) }
    var pendingSwipe by remember { mutableStateOf<PendingSwipe?>(null) }

    // ---- 三页轮播的页面数据 ----
    // pending 表示「滑动已提交、正在等 state 追上」的目标曲；队列里对应下标已经不是目标曲就视为失效。
    val pending = pendingSwipe
    val pendingItem = pending?.let { p ->
        state.queue.getOrNull(p.index)?.takeIf { it.trackId == p.trackId }
    }
    // 只有「pending 还指着目标下标上的同一首歌」时才把它当中心页；否则视为失效
    val activePending = pending?.takeIf { pendingItem != null }
    val currentIndex = if (activePending != null) {
        activePending.index
    } else {
        miniSwipeCurrentIndex(state.queue, current.id)
    }
    // pending 期间 state.hasNext 还是切歌前的旧值：按目标下标重新推断（到队尾后只有循环全部才绕回）。
    val effectiveHasNext = if (activePending != null) {
        activePending.index < state.queue.lastIndex || state.repeatMode == Player.REPEAT_MODE_ALL
    } else {
        state.hasNext
    }
    val neighbors = miniSwipeNeighborsAt(
        currentIndex = currentIndex,
        queueSize = state.queue.size,
        hasNext = effectiveHasNext,
        repeatMode = state.repeatMode,
    )
    // 相邻页的「下标 + 队列项」成对取出，预览页不存在时该方向就不能拖（onDragStopped 也按它判断边界）。
    val previousEntry = neighbors.previousIndex?.let { idx ->
        state.queue.getOrNull(idx)?.let { item -> idx to item }
    }
    val nextEntry = neighbors.nextIndex?.let { idx ->
        state.queue.getOrNull(idx)?.let { item -> idx to item }
    }
    val previousItem = previousEntry?.second
    val nextItem = nextEntry?.second
    // 下一首预览页自己的「下一首」是否可用：只影响图标明暗，提前按目标下标算好，
    // 这样它滑到中心时图标状态不会突然跳一下。
    val nextPreviewHasNext = nextEntry?.let { (idx, _) ->
        idx < state.queue.lastIndex || state.repeatMode == Player.REPEAT_MODE_ALL
    } ?: false

    // 当前显示页：pending 优先（目标曲），否则用 state 里真实的当前曲。
    val centerPage = if (pendingItem != null) {
        MiniSwipePageData(pendingItem.trackId, pendingItem.albumId, pendingItem.title)
    } else {
        MiniSwipePageData(current.id, current.albumId, current.title)
    }
    val centerProgress = if (pendingItem != null) {
        0f
    } else if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val centerColors = rememberRetroColors(centerPage.albumId)

    val dragState = rememberDraggableState { delta ->
        // 手指拖动：页面直接跟手；先取消上一段回弹/吸附动画
        swipeJob?.cancel()
        swipeJob = null
        val width = swipeWidth.coerceAtLeast(1f)
        // 没有相邻页的方向不允许拖出空页
        val minOffset = if (nextItem != null) -width else 0f
        val maxOffset = if (previousItem != null) width else 0f
        swipeOffset = (swipeOffset + delta).coerceIn(minOffset, maxOffset)
    }

    // 外部切歌（按钮、自动下一首、播放结束）：取消残留动画并复位偏移，别让新歌带着旧拖动出现。
    // 我们提交滑动时先写 pending 再跳转，state 追上时 pending 仍非空，不会误伤这次提交。
    LaunchedEffect(current.id) {
        if (pendingSwipe == null) {
            swipeJob?.cancel()
            swipeJob = null
            swipeOffset = 0f
        }
    }

    // state 追上目标后撤掉 pending：
    // - 当前曲 id 已是目标曲、且队列 isCurrent 落到目标下标 → 真正到位；
    // - 当前曲还是提交前的旧曲 → state 还没追上来，继续等；
    // - 当前曲既不是旧曲也不是目标曲 → 等待期间发生了外部切歌，立即放弃 pending，不能停错曲。
    LaunchedEffect(pendingSwipe, state.queue, state.current?.id) {
        val p = pendingSwipe ?: return@LaunchedEffect
        val atIndex = state.queue.getOrNull(p.index)
        if (atIndex == null || atIndex.trackId != p.trackId) {
            // 队列被编辑过，目标下标已经不是原来的歌，放弃 pending
            pendingSwipe = null
            return@LaunchedEffect
        }
        val nowId = state.current?.id
        when {
            nowId == p.trackId && state.queue.indexOfFirst { it.isCurrent } == p.index -> pendingSwipe = null
            nowId == p.fromTrackId -> Unit
            else -> pendingSwipe = null
        }
    }

    // 兜底：状态迟迟不更新（例如控制器断开）时，约 700ms 后也撤掉 pending。
    LaunchedEffect(pendingSwipe) {
        val p = pendingSwipe ?: return@LaunchedEffect
        delay(MINI_SWIPE_PENDING_TIMEOUT_MS)
        if (pendingSwipe == p) pendingSwipe = null
    }

    val interaction = remember { MutableInteractionSource() }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
            .onSizeChanged { swipeWidth = it.width.toFloat() }
            .clipToBounds()
            // 三页首尾相接铺满整条，这层底色只是亚像素缝隙的兜底，不参与动画。
            .background(centerColors.miniBackground)
            .clickable(interactionSource = interaction, indication = null, onClick = onExpand)
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    swipeJob?.cancel()
                    swipeJob = null
                },
                onDragStopped = { velocity ->
                    swipeJob?.cancel()
                    val action = miniSwipeAction(
                        offsetPx = swipeOffset,
                        velocityPxPerSecond = velocity,
                        thresholdPx = swipeThresholdPx,
                        flingPxPerSecond = swipeFlingPx,
                        hasNext = nextItem != null,
                        hasPrevious = previousItem != null,
                    )
                    val targetIndex = when (action) {
                        1 -> neighbors.nextIndex
                        -1 -> neighbors.previousIndex
                        else -> null
                    }
                    // 把目标（下标 + 曲目 id）和提交前正显示的曲目一起记下来，便于核对状态
                    val targetItem = targetIndex?.let { state.queue.getOrNull(it) }
                    val target = if (targetIndex != null && targetItem != null) {
                        PendingSwipe(targetIndex, targetItem.trackId, fromTrackId = centerPage.trackId)
                    } else {
                        null
                    }
                    val width = swipeWidth.coerceAtLeast(1f)
                    // 左滑（下一曲）目标页从右侧进入，需要把偏移送到 -width；右滑反之。
                    val targetOffset = when {
                        target == null -> 0f
                        action == 1 -> -width
                        else -> width
                    }
                    swipeJob = scope.launch {
                        animate(
                            initialValue = swipeOffset,
                            targetValue = targetOffset,
                            animationSpec = tween(
                                durationMillis = if (target != null) {
                                    MINI_SWIPE_SETTLE_MS
                                } else {
                                    MINI_SWIPE_REBOUND_MS
                                },
                                easing = FastOutSlowInEasing,
                            ),
                        ) { value, _ -> swipeOffset = value }
                        if (target != null) {
                            // 目标页此刻正好在中心：先把目标曲记成 pending 显示、偏移归零，
                            // 再提交队列跳转 —— 提交瞬间旧曲不会闪回来。
                            pendingSwipe = target
                            swipeOffset = 0f
                            actions.skipToTrack(target.index)
                        } else {
                            swipeOffset = 0f
                        }
                        swipeJob = null
                    }
                },
            ),
    ) {
        val pageWidth = constraints.maxWidth.toFloat()
        // key 只由「队列下标 + 曲目 id」决定：提交滑动后目标页从 Next 变 Center、
        // 旧当前页从 Center 变 Previous，但 key 不变，Compose 会把同一份页面内容挪到新位置，
        // 封面加载状态与文字不会因为换槽位而闪一下。
        val previousKey = previousEntry?.let { (idx, item) -> "q:$idx:${item.trackId}" }
        val nextKey = nextEntry?.let { (idx, item) -> "q:$idx:${item.trackId}" }
        // 两首歌的队列首尾相接时，上一首与下一首可能是同一项（同一个下标）：
        // 同级 key 不能重复，这种情况下给两侧加后缀区分。
        val neighborCollision = previousKey != null && previousKey == nextKey
        val pages = buildList {
            previousEntry?.let { (idx, item) ->
                val baseKey = "q:$idx:${item.trackId}"
                add(
                    MiniSwipePageEntry(
                        key = if (neighborCollision) "$baseKey#prev" else baseKey,
                        role = MiniSwipePageRole.Previous,
                        page = MiniSwipePageData(item.trackId, item.albumId, item.title),
                        progress = 0f,
                        nextEnabled = true,
                        interactive = false,
                    ),
                )
            }
            add(
                MiniSwipePageEntry(
                    key = "q:$currentIndex:${centerPage.trackId}",
                    role = MiniSwipePageRole.Center,
                    page = centerPage,
                    progress = centerProgress,
                    // pending 期间按目标下标推断；平时沿用 state.hasNext，保持「下一曲」按钮原有行为
                    // （例如单曲队列 + 单曲循环时按钮仍可用，只是滑动不会绕回自己）。
                    nextEnabled = if (activePending != null) neighbors.nextIndex != null else state.hasNext,
                    interactive = true,
                ),
            )
            nextEntry?.let { (idx, item) ->
                val baseKey = "q:$idx:${item.trackId}"
                add(
                    MiniSwipePageEntry(
                        key = if (neighborCollision) "$baseKey#next" else baseKey,
                        role = MiniSwipePageRole.Next,
                        page = MiniSwipePageData(item.trackId, item.albumId, item.title),
                        progress = 0f,
                        nextEnabled = nextPreviewHasNext,
                        interactive = false,
                    ),
                )
            }
        }
        for (entry in pages) {
            key(entry.key) {
                MiniPlayerPage(
                    page = entry.page,
                    isPlaying = state.isPlaying,
                    progress = entry.progress,
                    nextEnabled = entry.nextEnabled,
                    interactive = entry.interactive,
                    actions = actions,
                    // 上一首在左侧、下一首在右侧、当前页在中间；三页首尾相接
                    modifier = Modifier.graphicsLayer {
                        translationX = when (entry.role) {
                            MiniSwipePageRole.Previous -> swipeOffset - pageWidth
                            MiniSwipePageRole.Center -> swipeOffset
                            MiniSwipePageRole.Next -> swipeOffset + pageWidth
                        }
                    },
                )
            }
        }
    }
}

/**
 * 迷你播放器里的一页（当前曲或相邻预览曲）。
 *
 * 背景色、封面、歌名、收藏与播放控制都取自这一页自己的曲目，整页平移，
 * 所以滑入时颜色与内容是一体的，不会出现「新歌旧底色」。
 * 预览页复用同一套布局和 IconButton（只是禁用点击），滑到中心时图标不会跳位。
 */
@Composable
private fun MiniPlayerPage(
    page: MiniSwipePageData,
    isPlaying: Boolean,
    progress: Float,
    nextEnabled: Boolean,
    interactive: Boolean,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val colors = rememberRetroColors(page.albumId)
    val foreground = colors.onMini
    val secondary = foreground.copy(alpha = 0.62f)
    // 收藏当前歌：与播放页顶栏的心形同一份数据（LocalFavoriteIds）。
    val favIds = LocalFavoriteIds.current
    val toggleFavorite = LocalToggleFavorite.current
    val favorite = page.trackId in favIds

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.miniBackground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArt(
                albumId = page.albumId,
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(6.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = page.title,
                style = MaterialTheme.typography.titleSmall,
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 图标按钮自身消费点击，不会触发外层 Box 的「展开播放页」；
            // 预览页的按钮禁用点击，避免拖动途中（或松手瞬间）误触。
            IconButton(
                onClick = { toggleFavorite(page.trackId) },
                enabled = interactive,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (favorite) "取消收藏" else "收藏",
                    tint = if (favorite) colors.accent else secondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = actions.previous,
                enabled = interactive,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "上一曲",
                    tint = secondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(
                onClick = actions.togglePlayPause,
                enabled = interactive,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    tint = foreground,
                    modifier = Modifier.size(26.dp),
                )
            }
            IconButton(
                onClick = actions.next,
                enabled = interactive && nextEnabled,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "下一曲",
                    // 预览页也按目标曲自己的「有没有下一首」上色，滑到中心时明暗不跳变
                    tint = if (nextEnabled) secondary else secondary.copy(alpha = 0.28f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // 顶部极细进度：Retro 本身没有，保留它让进度一眼可见。
        // 叠在内容上而不是占位，整条高度才是精确的 MiniPlayerHeight。
        // 轨道本身兼作「内容区 / 播放条」的分界线，所以要比纯进度条更明显一点：
        // 16% 白在深色下几乎看不见，播放条就像凭空贴在列表上。
        // 预览页也画轨道（进度为 0），滑入时顶部这条线不会缺一截。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(2.dp)
                .background(foreground.copy(alpha = 0.22f)),
        ) {
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(colors.accent),
                )
            }
        }
    }
}
