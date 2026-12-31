package com.melody.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.melody.player.ui.i18n.Text
import com.melody.player.ui.theme.rememberRetroColors
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.melody.player.playback.PlayerUiState
import com.melody.player.playback.QueueItem
import com.melody.player.ui.PlayerActions
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 队列每行的高度，同时也是拖动重排时每一格的步长；行与行之间不留间距，换算才精准。 */
private val QueueRowHeight = 68.dp

/**
 * 初始弹出时，弹窗顶部比状态栏下沿再往下的距离。
 * 约等于露出 9 行歌曲：不是一打开就全屏，也不能盖住通知栏。
 */
private val QueueCollapsedTopInset = 42.dp

/** 越过折叠高度后继续向下拖超过这段距离（或松手速度够快）就关闭队列弹层。 */
private val QueueDismissDrag = 64.dp

/** 松手时向下速度超过它（px/s）也算滑够了；反方向用于回弹到展开。 */
internal const val QUEUE_DISMISS_FLING_VELOCITY = 700f

/** 一次向下拖动后的展开进度与退出位移（px）。 */
internal data class QueuePullResult(
    val progress: Float,
    val exitDragPx: Float,
)

/**
 * 把一次向下拖动量分配给「收起展开量」与「越过折叠高度后的退出位移」。
 *
 * 只有从折叠高度起手的手势（allowExit = true）越过折叠高度后才累加退出位移；
 * 从展开态起手的手势（allowExit = false）最多收回到折叠高度并停住，
 * 必须松手后再滑一次才能关闭弹层。
 */
internal fun pullQueueDown(
    progress: Float,
    exitDragPx: Float,
    dragPx: Float,
    collapsedTopInsetPx: Float,
    exitTargetPx: Float,
    allowExit: Boolean = true,
): QueuePullResult {
    val current = progress.coerceIn(0f, 1f)
    val currentExit = exitDragPx.coerceAtLeast(0f)
    if (dragPx <= 0f || collapsedTopInsetPx <= 0f) return QueuePullResult(current, currentExit)
    val collapsePx = current * collapsedTopInsetPx
    val used = minOf(dragPx, collapsePx)
    val nextProgress = (current - used / collapsedTopInsetPx).coerceIn(0f, 1f)
    val extra = dragPx - used
    val nextExit = if (allowExit && extra > 0f && nextProgress <= 0.001f) {
        (currentExit + extra).coerceIn(0f, exitTargetPx.coerceAtLeast(0f))
    } else {
        currentExit
    }
    return QueuePullResult(nextProgress, nextExit)
}

/**
 * 松手时是否关闭队列：只有手指确实越过折叠高度进入退出阶段（exitDragPx > 0），
 * 且拖出距离超过阈值或向下速度够快时才关闭；纯列表惯性不会进入退出阶段。
 */
internal fun shouldDismissQueueOnRelease(
    exitDragPx: Float,
    dismissDragPx: Float,
    downwardVelocityPxPerSec: Float,
): Boolean = exitDragPx > 0f &&
    (exitDragPx > dismissDragPx || downwardVelocityPxPerSec > QUEUE_DISMISS_FLING_VELOCITY)

/**
 * 视为「已完全展开」的进度阈值。
 *
 * 弹簧收尾用 `visibilityThreshold = 0.002f`，从部分展开弹到 1 时可能停在 0.998x；
 * 若这里继续用 0.999 判断，列表滚动开关与下拉接管的判断就会漏掉这种「看着已经全屏」
 * 的状态——用户在列表上往下滑只会滚列表，弹层收不回去。收尾时会把 progress 对齐到
 * 目标值，阈值也放宽一点作为双保险。
 */
private const val QueueExpandedThreshold = 0.995f

/** 拖动时被拖行的圆角与投影。 */
private val QueueRowShape = RoundedCornerShape(14.dp)

/** 拖到列表上下边缘这段距离内开始自动滚动。 */
private val QueueAutoScrollEdge = 72.dp

/** 自动滚动的最大速度（px/s），越靠近边缘越快。 */
private const val QUEUE_AUTO_SCROLL_MAX_SPEED = 1200f

/** 折叠态自动滚动时每秒展开的进度（1 = 全屏），让队列边滚边展开。 */
private const val QUEUE_AUTO_EXPAND_PER_SEC = 1.8f

/**
 * 拖拽时按手指位置计算这一帧要滚动的距离（px，正数向下滚、负数向上滚）。
 * 手指进入上下 [edgeZonePx] 区域内开始滚动，越靠近边缘速度越快，区域外返回 0。
 */
internal fun autoScrollDelta(
    pointerY: Float,
    viewportHeight: Float,
    edgeZonePx: Float,
    maxSpeedPxPerSec: Float,
    dtSeconds: Float,
): Float {
    if (viewportHeight <= 0f || edgeZonePx <= 0f || maxSpeedPxPerSec <= 0f || dtSeconds <= 0f) return 0f
    val zone = edgeZonePx.coerceAtMost(viewportHeight / 2f)
    if (zone <= 0f) return 0f
    val factor = when {
        pointerY < zone -> -((zone - pointerY) / zone).coerceIn(0f, 1f)
        pointerY > viewportHeight - zone -> ((pointerY - (viewportHeight - zone)) / zone).coerceIn(0f, 1f)
        else -> 0f
    }
    return factor * maxSpeedPxPerSec * dtSeconds
}

/**
 * 被拖行浮层的纵坐标：把它夹在列表视口内，卡片不会跟着「目标槽位」一起滚出屏幕。
 * 自动滚动还没把列表滚到顶 / 底时，目标槽位（首位 / 末位）可能还在视口外；
 * 此时浮层贴住视口上 / 下边缘，槽位进入视口后再自然回到对应位置。
 */
internal fun clampFloatingTopPx(
    slotTopPx: Float,
    viewportHeightPx: Float,
    rowHeightPx: Float,
): Float {
    val maxTop = (viewportHeightPx - rowHeightPx).coerceAtLeast(0f)
    return slotTopPx.coerceIn(0f, maxTop)
}

/**
 * 播放队列底部弹窗。
 *
 * - 展示真实播放队列：[PlayerUiState.queue] 的顺序就是实际播放顺序（随机播放时是重排后的顺序），
 *   当前曲用主题色底色 + 「正在播放」字样高亮；
 * - 点击某一项跳到该曲并播放；右侧按钮从队列移除；
 * - 左侧手柄**按住即可上下拖动**重排（无需长按等待，松手时只发一次 queueMove）；
 * - 空队列时给出提示。
 *
 * 弹出方式（不直接用 M3 ModalBottomSheet，因为它要么只到半屏、要么直接铺满并顶到状态栏）：
 * - 打开时停在「折叠高度」，约露出 8 行；
 * - 在弹层上向上滑会实时跟手拉高，最高到状态栏下沿为止（全屏但不盖通知栏）；
 * - 松手按拖动距离与速度决定展开/收回到折叠高度；展开后往下拖只收回到折叠高度并停住，
 *   松手后再滑一次才滑出关闭（折叠时直接下拉则立即进入退出）；队列弹层挂在 AppRoot 最外层，
 *   下拉不会带动下面的播放页抽屉；
 * - 展开后列表才接管上下滑动（折叠时上滑优先把弹层拉起来）；点遮罩、右上角关闭按钮或返回键都会收起。
 *
 * 由播放页接入：`if (showQueue) PlayQueueSheet(state, actions, onDismiss = { showQueue = false })`。
 */
/**
 * 播放队列底部弹层（Material 3 标准外观与手势，见 [Md3BottomSheet]）。
 *
 * - 展示真实播放队列：[PlayerUiState.queue] 的顺序就是实际播放顺序（随机播放时是重排后的顺序），
 *   当前曲用主题色底色 + 「正在播放」字样高亮；
 * - 点击某一项跳到该曲并播放；右侧按钮从队列移除；
 * - 左侧手柄按住即可上下拖动重排（松手时只发一次 queueMove），拖到列表上下边缘自动滚动；
 * - 默认停在露出约 8 行的折叠高度，上滑可展开到状态栏下沿，下滑可收起 / 关闭；
 * - 空队列时给出提示。
 */
@Composable
fun PlayQueueSheet(
    state: PlayerUiState,
    actions: PlayerActions,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val dragState = remember { QueueDragState() }
    val queue = state.queue
    // 队列里的当前曲高亮与随机开关沿用播放页的封面主色（无当前曲时回退主题主色）
    val accent = rememberRetroColors(state.current?.albumId ?: 0L).accent
    val latestQueue by rememberUpdatedState(queue)
    val latestActions by rememberUpdatedState(actions)
    val rowHeightPx = with(density) { QueueRowHeight.toPx() }
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat().coerceAtLeast(0f)
    val collapsedTopInsetPx = with(density) { QueueCollapsedTopInset.toPx() }
    val autoScrollEdgePx = with(density) { QueueAutoScrollEdge.toPx() }
    var listHeightPx by remember { mutableFloatStateOf(1f) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }

    Md3BottomSheet(
        onDismissRequest = onDismiss,
        expandable = false,
        sheetTitle = "播放队列",
        collapsedTop = { _, statusBarTopPx -> statusBarTopPx + collapsedTopInsetPx },
    ) { sheetScope ->
        // 打开时自动滚到当前曲：长队列也能一眼看到正在播的那首
        LaunchedEffect(Unit) {
            val currentIndex = queue.indexOfFirst { it.isCurrent }
            if (currentIndex > 0) listState.scrollToItem(currentIndex)
        }

        // 拖动时手指靠近列表上下边缘就自动滚动，并把滚动量补进被拖行的位移。
        LaunchedEffect(dragState.fromIndex) {
            if (dragState.fromIndex < 0) return@LaunchedEffect
            var lastFrameNanos = 0L
            while (isActive && dragState.fromIndex >= 0) {
                val now = withFrameNanos { it }
                val dt = if (lastFrameNanos == 0L) {
                    0f
                } else {
                    ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                }
                lastFrameNanos = now
                val delta = autoScrollDelta(
                    pointerY = dragPointerY,
                    viewportHeight = listHeightPx,
                    edgeZonePx = autoScrollEdgePx,
                    maxSpeedPxPerSec = QUEUE_AUTO_SCROLL_MAX_SPEED,
                    dtSeconds = dt,
                )
                if (delta != 0f) {
                    val consumed = listState.scrollBy(delta)
                    if (consumed != 0f) dragState.dragBy(consumed, latestQueue.lastIndex)
                }
            }
        }

        QueueHeader(
            queueSize = queue.size,
            shuffle = state.shuffle,
            onToggleShuffle = actions.toggleShuffle,
            onDismiss = { sheetScope.dismiss() },
            accent = accent,
        )
        if (queue.isEmpty()) {
            EmptyQueueHint()
        } else {
            val haptics = LocalHapticFeedback.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            // 折叠态下 Surface 底部会伸到屏幕外，自动滚动的「底边」
                            // 要按屏幕上实际可见的列表区域（扣掉导航栏）来算。
                            val topInRoot = coords.positionInRoot().y
                            val visibleBottom = minOf(
                                topInRoot + coords.size.height,
                                sheetScope.fullHeightPx - navBarBottomPx,
                            ).coerceAtLeast(topInRoot + 1f)
                            listHeightPx = (visibleBottom - topInRoot).coerceAtLeast(1f)
                        },
                    contentPadding = PaddingValues(
                        bottom = 24.dp + with(density) { navBarBottomPx.toDp() },
                    ),
                ) {
                    itemsIndexed(
                        items = queue,
                        // 行内没有需要跨重排保留的本地状态，用下标做 key 即可
                        key = { index, _ -> index },
                    ) { index, item ->
                        QueueRow(
                            item = item,
                            index = index,
                            rowHeightPx = rowHeightPx,
                            dragState = dragState,
                            actions = actions,
                            accent = accent,
                        )
                    }
                }

                // 左侧 48dp 固定手势捕获层：手势节点不会因为列表滚动/行被回收而消失，
                // 拖拽期间可以一直收到事件，长队列也能靠边缘自动滚动拖到任意位置。
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(48.dp)
                        .pointerInput(dragState, rowHeightPx) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val contentY = offset.y + listState.firstVisibleItemScrollOffset
                                    val index = listState.firstVisibleItemIndex +
                                        (contentY / rowHeightPx).toInt()
                                    if (index in latestQueue.indices) {
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType.LongPress
                                        )
                                        dragPointerY = offset.y
                                        dragState.start(index, rowHeightPx)
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragPointerY = change.position.y
                                    dragState.dragBy(dragAmount.y, latestQueue.lastIndex)
                                },
                                onDragEnd = {
                                    dragState.finish()?.let { (from, to) ->
                                        latestActions.queueMove(from, to)
                                    }
                                },
                                onDragCancel = {
                                    dragState.cancel()
                                },
                            )
                        },
                )

                // 被拖行浮在列表之上，不随原槽位一起被回收/裁切
                val fromIndex = dragState.fromIndex
                if (fromIndex in queue.indices) {
                    val slotTopPx = clampFloatingTopPx(
                        slotTopPx = (fromIndex - listState.firstVisibleItemIndex) * rowHeightPx -
                            listState.firstVisibleItemScrollOffset + dragState.offsetY,
                        viewportHeightPx = listHeightPx,
                        rowHeightPx = rowHeightPx,
                    )
                    val floatingItem = queue[fromIndex]
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(QueueRowHeight)
                            .offset { IntOffset(0, slotTopPx.roundToInt()) }
                            .zIndex(2f)
                            .graphicsLayer {
                                shadowElevation = 12.dp.toPx()
                                shape = QueueRowShape
                                clip = true
                            }
                            .background(
                                lerp(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    accent,
                                    0.24f,
                                )
                            ),
                    ) {
                        QueueRowContent(
                            item = floatingItem,
                            index = fromIndex,
                            actions = actions,
                            accent = accent,
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun QueueHeader(
    queueSize: Int,
    shuffle: Boolean,
    onToggleShuffle: () -> Unit,
    onDismiss: () -> Unit,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "播放队列",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    if (shuffle) append("随机播放 · ")
                    append("共 $queueSize 首")
                    if (queueSize > 0) append(" · 拖动左侧手柄排序")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 随机开关从播放页底栏移到这里：队列顺序就是随机后的实际顺序，切换后可以立刻看到变化
        IconButton(onClick = onToggleShuffle) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = if (shuffle) "关闭随机播放" else "随机播放",
                tint = if (shuffle) accent
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "关闭播放队列",
            )
        }
    }
}

@Composable
private fun EmptyQueueHint() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "播放队列是空的",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "在歌曲列表的「更多」菜单里选择「下一首播放」或「加入播放队列」，它们会出现在这里。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun QueueRow(
    item: QueueItem,
    index: Int,
    rowHeightPx: Float,
    dragState: QueueDragState,
    actions: PlayerActions,
    accent: Color,
) {
    val isCurrent = item.isCurrent
    val dragging = dragState.fromIndex == index

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(QueueRowHeight)
            .graphicsLayer {
                translationY = if (dragging) 0f else dragState.translationFor(index, rowHeightPx)
            }
            .background(
                if (!dragging && isCurrent) {
                    accent.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                }
            ),
    ) {
        // 被拖的行由浮层绘制，原槽位留空；让位的行按 translationFor 平移过来
        if (!dragging) {
            QueueRowContent(item = item, index = index, actions = actions, accent = accent)
        }
    }
}

/** 队列行内容：左侧拖动手柄（手势由外层固定捕获层处理）、中间曲目信息、右侧移除按钮。 */
@Composable
private fun QueueRowContent(
    item: QueueItem,
    index: Int,
    actions: PlayerActions,
    accent: Color,
) {
    val isCurrent = item.isCurrent
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 4.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "拖动排序",
                tint = if (isCurrent) accent
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(24.dp),
            )
        }

        // 点击区域：封面 + 曲目信息，点一下跳到该曲并开始播放
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable { actions.queueSeek(index) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArt(
                albumId = item.albumId,
                modifier = Modifier.size(42.dp),
                shape = RoundedCornerShape(8.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCurrent) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = item.title.ifBlank { "未知歌曲" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isCurrent) accent
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCurrent) {
                        Text(
                            text = "正在播放",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                        )
                        if (item.artist.isNotBlank()) {
                            Text(
                                text = " · ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = item.artist.ifBlank { "未知艺术家" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 删除：从队列移除该项
        IconButton(
            onClick = { actions.queueRemove(index) },
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "从队列移除",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 队列拖动重排的状态。
 *
 * 拖拽期间**不改动**列表数据：被拖的行跟着手指平移，让位的行向反方向平移一格；
 * 松手时才真正调用一次 queueMove。这样整段手势里列表顺序不变，
 * 负责接收手势的节点不会因为重排被重组/换位而中断，拖动稳定。
 */
@Stable
private class QueueDragState {
    /** 被拖行的下标；-1 表示当前没有拖动。 */
    var fromIndex by mutableIntStateOf(-1)
        private set

    /** 当前松手会落到的目标下标。 */
    var targetIndex by mutableIntStateOf(-1)
        private set

    /** 被拖行相对自己槽位的累计位移（px），已夹在首尾之间。 */
    var offsetY by mutableFloatStateOf(0f)
        private set

    private var rowHeightPx: Float = 1f

    fun start(index: Int, rowHeightPx: Float) {
        fromIndex = index
        targetIndex = index
        offsetY = 0f
        this.rowHeightPx = rowHeightPx.coerceAtLeast(1f)
    }

    fun dragBy(deltaY: Float, lastIndex: Int) {
        if (fromIndex < 0) return
        val minOffset = -fromIndex * rowHeightPx
        val maxOffset = (lastIndex - fromIndex).coerceAtLeast(0) * rowHeightPx
        offsetY = (offsetY + deltaY).coerceIn(minOffset, maxOffset)
        targetIndex = (fromIndex + (offsetY / rowHeightPx).roundToInt()).coerceIn(0, lastIndex)
    }

    /** 结束拖动：有实际移动时返回 (from, to) 并重置；否则只重置并返回 null。 */
    fun finish(): Pair<Int, Int>? {
        val from = fromIndex
        val to = targetIndex
        reset()
        return if (from >= 0 && to >= 0 && to != from) Pair(from, to) else null
    }

    fun cancel() {
        reset()
    }

    private fun reset() {
        fromIndex = -1
        targetIndex = -1
        offsetY = 0f
    }

    /** 某一行相对自己槽位的纵向平移：被拖的行跟手，让位的行反向平移一格。 */
    fun translationFor(index: Int, rowHeightPx: Float): Float {
        if (fromIndex < 0) return 0f
        return when {
            index == fromIndex -> offsetY
            targetIndex > fromIndex && index in (fromIndex + 1)..targetIndex -> -rowHeightPx
            targetIndex < fromIndex && index in targetIndex until fromIndex -> rowHeightPx
            else -> 0f
        }
    }
}
