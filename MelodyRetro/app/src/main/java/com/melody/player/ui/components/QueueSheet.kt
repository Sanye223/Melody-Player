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
 * 约等于露出 8 行歌曲（对齐参考截图）：不是一打开就全屏，也不能盖住通知栏。
 */
private val QueueCollapsedTopInset = 110.dp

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
    val latestQueue by rememberUpdatedState(queue)
    val latestActions by rememberUpdatedState(actions)
    val rowHeightPx = with(density) { QueueRowHeight.toPx() }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat().coerceAtLeast(0f)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat().coerceAtLeast(0f)
    val collapsedTopInsetPx = with(density) { QueueCollapsedTopInset.toPx() }
    val dismissDragPx = with(density) { QueueDismissDrag.toPx() }
    val autoScrollEdgePx = with(density) { QueueAutoScrollEdge.toPx() }
    val scope = rememberCoroutineScope()
    // 列表视口高度与拖动时手指相对列表顶部的 y（px），自动滚动循环读它们
    var listHeightPx by remember { mutableFloatStateOf(1f) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    // 0 = 初始折叠高度（约 8 行），1 = 全屏（顶部停在状态栏下沿）
    var progress by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var dragStartProgress by remember { mutableFloatStateOf(0f) }
    val velocityTracker = remember { VelocityTracker() }
    // 折叠高度之后继续向下拖的整页位移（px）。只有从折叠高度起手的手势才会累加：
    // 面板跟着手指滑向屏幕底部，松手后够远/够快就滑出并卸载，不够就弹回折叠高度。
    // 从展开态起手的手势最多收回到折叠高度并停住，不会在同一次手势里直接退出。
    var exitDragPx by remember { mutableFloatStateOf(0f) }
    // 列表区下拉时暂时保持 LazyColumn 可滚动，让同一次手势能继续收到嵌套滚动事件；
    // 松手（onPreFling/onPostFling）后复位。
    var pullingDown by remember { mutableStateOf(false) }
    // 当前列表区手势是否从折叠高度起手（只有它能进入退出阶段）
    var pullCanExit by remember { mutableStateOf(false) }
    // 上一次列表区滚动是否来自惯性滚动（SideEffect）：惯性还没结束时再次下滑要当成新手势处理
    var pullFromFling by remember { mutableStateOf(false) }
    // 当前整页拖动手势是否从折叠高度起手（只有它能进入退出阶段）
    var dragCanExit by remember { mutableStateOf(false) }
    // 整页完全滑出需要的位移，在 BoxWithConstraints 里按实际屏幕高度更新
    var exitTargetPx by remember { mutableFloatStateOf(1f) }
    // 打开动画：0 = 还藏在屏幕底部之外，1 = 停在初始折叠高度（约 8 行）。
    var enterFraction by remember { mutableFloatStateOf(0f) }
    var introJob by remember { mutableStateOf<Job?>(null) }
    // 下拉关闭只触发一次，避免嵌套滚动回调在退场动画期间重复触发
    var dismissRequested by remember { mutableStateOf(false) }
    // 收回到折叠高度后停住时的弹性位移（px，正数向下）：快速下滑撞到折叠高度后轻微下沉再弹回
    var foldedBouncePx by remember { mutableFloatStateOf(0f) }
    var foldedBounceJob by remember { mutableStateOf<Job?>(null) }
    // 折叠态上甩展开后，把松手时的向上速度交给列表继续惯性滚动
    var listFlingJob by remember { mutableStateOf<Job?>(null) }

    fun settleTo(target: Float) {
        settleJob?.cancel()
        val safeTarget = target.coerceIn(0f, 1f)
        settleJob = scope.launch {
            if (exitDragPx > 0f) {
                // 已经拖过初始折叠高度但还没到关闭阈值：弹回初始折叠高度
                animate(
                    initialValue = exitDragPx,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = 420f,
                        visibilityThreshold = 0.5f,
                    ),
                ) { value, _ ->
                    exitDragPx = value
                }
                progress = 0f
            } else {
                animate(
                    initialValue = progress,
                    targetValue = safeTarget,
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = 420f,
                        visibilityThreshold = 0.002f,
                    ),
                ) { value, _ ->
                    progress = value
                }
                // 弹簧在离目标 0.002 内就会停，这里对齐到真正的 0 或 1，
                // 避免 0.998x 这种「看起来展开、状态却没完全展开」卡住下拉收起。
                progress = safeTarget
            }
        }
    }

    /**
     * 收回到折叠高度停住时的弹性：按向下速度给面板一点下沉再弹回。
     * 先等当前收起弹簧结束，避免两段动画叠在一起。
     */
    fun bounceFoldedSheet(downwardVelocityPxPerSec: Float) {
        if (downwardVelocityPxPerSec < 250f) return
        foldedBounceJob?.cancel()
        val settling = settleJob?.takeIf { it.isActive }
        val initialVelocity = downwardVelocityPxPerSec.coerceIn(0f, 1800f)
        foldedBounceJob = scope.launch {
            if (settling != null) {
                settling.join()
                if (settling.isCancelled) return@launch
            }
            animate(
                initialValue = 0f,
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = 0.42f,
                    stiffness = 260f,
                    visibilityThreshold = 0.5f,
                ),
            ) { value, _ ->
                foldedBouncePx = value
            }
            foldedBouncePx = 0f
        }
    }

    /**
     * 折叠态一甩上滑：先弹开到全屏，再把松手时的向上速度交给列表继续惯性滚动。
     */
    fun settleExpandedAndFlingList(upwardVelocityPxPerSec: Float) {
        settleTo(1f)
        val settling = settleJob?.takeIf { it.isActive }
        listFlingJob?.cancel()
        listFlingJob = scope.launch {
            if (settling != null) {
                settling.join()
                if (settling.isCancelled) return@launch
            }
            val decay = splineBasedDecay<Float>(density)
            var last = 0f
            AnimationState(
                initialValue = 0f,
                initialVelocity = upwardVelocityPxPerSec,
            ).animateDecay(decay) {
                val delta = value - last
                last = value
                // 惯性速度为负（向上甩）；dispatchRawDelta 正数才是向前滚列表
                val scrollDelta = -delta
                if (listState.dispatchRawDelta(scrollDelta) == 0f) cancelAnimation()
            }
        }
    }

    /** 平滑退场：整块队列向下滑出屏幕、遮罩淡出，动画结束后再真正卸载。 */
    fun closeWithAnimation() {
        if (dismissRequested) return
        dismissRequested = true
        // 打开动画还没走完就关闭时，先结束入场，避免两个位移方向互相打架
        introJob?.cancel()
        enterFraction = 1f
        settleJob?.cancel()
        foldedBounceJob?.cancel()
        foldedBouncePx = 0f
        listFlingJob?.cancel()
        // 已经被拖出屏幕之外：不需要再播放退场动画，直接卸载
        if (exitDragPx >= exitTargetPx) {
            onDismiss()
            return
        }
        scope.launch {
            animate(
                initialValue = exitDragPx,
                targetValue = exitTargetPx,
                animationSpec = tween(
                    durationMillis = 230,
                    easing = FastOutLinearInEasing,
                ),
            ) { value, _ ->
                exitDragPx = value
            }
            onDismiss()
        }
    }

    /**
     * 向下拉动收起队列：把 availableY 中可用的向下位移接管。
     * 返回是否消费了非零位移。
     *
     * onPreScroll 与 onPostScroll 共用：从列表中部起手下滑时，同一手势里列表先滚回顶部；
     * 在到达顶部的边界帧，LazyColumn 会把剩余位移放到 onPostScroll 的 available 里，
     * 之后边界 overscroll 不会再回调 onPreScroll。**只处理 onPreScroll 的话，这一次手势
     * 就只能把列表滚回顶部、队列停在展开状态，用户必须松手再滑一次才会收起**——
     * 也就是会多停一次。onPostScroll 接住这个剩余位移，才能在同一手势里继续收起。
     *
     * 收起规则：展开态起手的手势只收回到折叠高度并停住，不进入退出阶段；
     * 只有从折叠高度起手的手势越过折叠高度后才累加退出位移，松手时由 onPreFling
     * 按距离/速度决定关闭还是弹回折叠高度。
     *
     * 快速下滑时列表可能在松手后的惯性滚动里才到顶（source = SideEffect），
     * 这条路径同样要把展开量收回到折叠高度并停住，但绝不进入退出阶段。
     */
    fun consumePullDown(availableY: Float, source: NestedScrollSource): Boolean {
        if (dismissRequested) return false
        if (availableY <= 0f) return false
        val fromUser = source == NestedScrollSource.UserInput
        if (fromUser && pullFromFling) {
            // 上一次惯性滚动还没结束时用户又下滑：按新手势重新判断能否退出，
            // 否则新的一次下滑会被当成展开态手势吞掉（卡住、要再滑一次才关）。
            pullFromFling = false
            pullingDown = false
        }
        if (!fromUser) {
            // 惯性滚动只在展开态把弹层收回到折叠高度；折叠态不再接管惯性
            if (progress < QueueExpandedThreshold && !pullingDown) return false
            pullFromFling = true
        }
        val atTop = listState.firstVisibleItemIndex == 0 &&
            listState.firstVisibleItemScrollOffset == 0
        if (!atTop) return false
        if (fromUser && !pullingDown) pullCanExit = progress <= 0.001f
        pullingDown = true
        val beforeProgress = progress
        val next = pullQueueDown(
            progress = progress,
            exitDragPx = exitDragPx,
            dragPx = availableY,
            collapsedTopInsetPx = collapsedTopInsetPx,
            exitTargetPx = exitTargetPx,
            allowExit = fromUser && pullCanExit,
        )
        if (next.progress != progress || next.exitDragPx != exitDragPx) settleJob?.cancel()
        progress = next.progress
        exitDragPx = next.exitDragPx
        if (!fromUser && beforeProgress > 0.001f && next.progress <= 0.001f) {
            // 惯性滚动把展开量收到折叠高度：在这里给一个弹性缓冲
            bounceFoldedSheet(1100f)
        }
        return true
    }

    // 展开后列表拉到顶继续往下拉：在 LazyColumn 吃掉位移之前（onPreScroll）或到顶的边界帧
    // （onPostScroll）把向下的量接管：先收起展开量，收到折叠高度就停住，不直接退出。
    val pullDownToDismiss = remember(dismissDragPx, listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (dismissRequested) return Offset.Zero
                if (available.y > 0f) {
                    if (!consumePullDown(available.y, source)) return Offset.Zero
                    // 把向下的位移全部消费掉：不让列表越界回弹，也不让它漏给外层
                    return Offset(0f, available.y)
                } else if (available.y < 0f && source == NestedScrollSource.UserInput) {
                    if (pullingDown && (exitDragPx > 0f || progress < QueueExpandedThreshold)) {
                        // 同一手势里反向上滑：先收回退出位移，再恢复展开量，剩下的交还列表滚动
                        var remaining = -available.y
                        val exitUse = minOf(remaining, exitDragPx)
                        exitDragPx -= exitUse
                        remaining -= exitUse
                        if (remaining > 0f) {
                            val need = (1f - progress) * collapsedTopInsetPx
                            val use = minOf(remaining, need)
                            progress = (progress + use / collapsedTopInsetPx)
                                .coerceIn(0f, 1f)
                            remaining -= use
                        }
                        val consumed = available.y + remaining
                        return Offset(0f, consumed)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dismissRequested) return Velocity.Zero
                val wasPulling = pullingDown
                val exitNow = exitDragPx
                val couldExit = pullCanExit
                pullingDown = false
                pullCanExit = false
                pullFromFling = false
                if (wasPulling && shouldDismissQueueOnRelease(exitNow, dismissDragPx, available.y)) {
                    closeWithAnimation()
                    return available
                }
                if (wasPulling && (exitNow > 0f || progress < QueueExpandedThreshold)) {
                    // 没拖够就松手：回弹并停在折叠高度，不退出队列
                    settleTo(0f)
                    if (!couldExit && exitNow <= 0f && progress < QueueExpandedThreshold) {
                        // 展开态快速下滑收到折叠高度：停住时带一点弹性
                        bounceFoldedSheet(available.y)
                    }
                    if (available.y > 0f) return available
                }
                return Velocity.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // 列表刚滚到顶部时，原手势还剩下的向下位移会出现在这里（onPreScroll 此时
                // 看到的是列表尚未到顶的状态，之后边界 overscroll 不再回调 onPreScroll）。
                // 接住它，继续把队列朝折叠高度收，避免同一次下滑在展开状态停一次。
                if (available.y <= 0f) return Offset.Zero
                return if (consumePullDown(available.y, source)) Offset(0f, available.y)
                else Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val wasPulling = pullingDown
                pullingDown = false
                pullCanExit = false
                pullFromFling = false
                if (wasPulling && exitDragPx <= 0f) {
                    // 惯性滚动把展开量收了一部分就结束：补完到折叠高度，不退出
                    val needsSettle = progress > 0.001f
                    settleTo(0f)
                    if (needsSettle) bounceFoldedSheet(700f)
                }
                return Velocity.Zero
            }
        }
    }

    BackHandler { closeWithAnimation() }

    // 打开时从屏幕底部滑到初始折叠高度（约 8 行），遮罩同步淡入，避免「直接弹出来」
    LaunchedEffect(Unit) {
        introJob = scope.launch {
            animate(
                initialValue = enterFraction,
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = 380f,
                    visibilityThreshold = 0.002f,
                ),
            ) { value, _ ->
                enterFraction = value
            }
            enterFraction = 1f
        }
    }

    // 打开时自动滚到当前曲：长队列也能一眼看到正在播的那首
    LaunchedEffect(Unit) {
        val currentIndex = queue.indexOfFirst { it.isCurrent }
        if (currentIndex > 0) listState.scrollToItem(currentIndex)
    }

    // 拖动时手指靠近列表上下边缘就自动滚动，并把滚动量补进被拖行的位移，
    // 让被拖行始终跟着手指（否则列表滚走后手指会“脱离”被拖行）。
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
                // 折叠态自动滚动时顺便把队列展开：面板上移会让列表顶边跟着上移，
                // 把这段位移补到手指位置与被拖行偏移上，让被拖行仍留在手指下面。
                if (progress < 1f) {
                    val before = progress
                    val next = (before + QUEUE_AUTO_EXPAND_PER_SEC * dt).coerceAtMost(1f)
                    val expandPx = (next - before) * collapsedTopInsetPx
                    progress = next
                    if (expandPx > 0f) {
                        dragPointerY += expandPx
                        dragState.dragBy(expandPx, latestQueue.lastIndex)
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(20f)
            .clipToBounds()
            // 任何新的触摸都先停掉列表惯性滚动与折叠高度处的弹性动画
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    listFlingJob?.cancel()
                    foldedBounceJob?.cancel()
                    foldedBouncePx = 0f
                }
            }
            // 拖动手势挂在最外层覆盖层上：刚打开时弹层还在从底部滑入，手指可能落在
            // 尚未被弹层覆盖的遮罩区域；挂在这里才能立刻接管上滑，而不是当成遮罩点击把队列关掉。
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        introJob?.cancel()
                        enterFraction = 1f
                        settleJob?.cancel()
                        listFlingJob?.cancel()
                        foldedBounceJob?.cancel()
                        foldedBouncePx = 0f
                        dragStartProgress = progress
                        // 只有从折叠高度起手的手势才能进入退出阶段；展开态起手最多收到折叠高度
                        dragCanExit = progress <= 0.001f
                        velocityTracker.resetTracking()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val now = change.uptimeMillis
                        velocityTracker.addPosition(now, change.position)
                        if (dragAmount < 0f) {
                            // 向上：先收回整页下拖量，再把展开量连续拉满；
                            // 拉满后如果手指还没松开，剩余位移立刻交给队列列表滚动，
                            // 不需要中途松手再重新上滑。
                            var remaining = -dragAmount
                            val exitUse = minOf(remaining, exitDragPx)
                            exitDragPx -= exitUse
                            remaining -= exitUse
                            if (remaining > 0f) {
                                val need = (1f - progress) * collapsedTopInsetPx
                                val use = minOf(remaining, need)
                                progress = (progress + use / collapsedTopInsetPx)
                                    .coerceIn(0f, 1f)
                                remaining -= use
                            }
                            if (remaining > 0f && progress >= QueueExpandedThreshold) {
                                listState.dispatchRawDelta(remaining)
                            }
                        } else {
                            // 向下：从标题 / 手柄区域往下拖时先收回展开量，收到折叠高度就停住；
                            // 折叠态起手的手势才继续累加退出位移。列表内部的向下拖动由 LazyColumn
                            // 自己消费（滚回顶部），只有到顶后的嵌套滚动才接管收起。
                            val next = pullQueueDown(
                                progress = progress,
                                exitDragPx = exitDragPx,
                                dragPx = dragAmount,
                                collapsedTopInsetPx = collapsedTopInsetPx,
                                exitTargetPx = exitTargetPx,
                                allowExit = dragCanExit,
                            )
                            if (next.progress != progress || next.exitDragPx != exitDragPx) {
                                settleJob?.cancel()
                            }
                            progress = next.progress
                            exitDragPx = next.exitDragPx
                        }
                    },
                    onDragEnd = {
                        val velocityY = velocityTracker.calculateVelocity().y
                        // 松手时再判定去留：越过折叠高度后拖够远/够快就关闭，
                        // 否则回弹到折叠高度或展开（settleTo 会优先把退出位移收回折叠高度）。
                        if (shouldDismissQueueOnRelease(exitDragPx, dismissDragPx, velocityY)) {
                            closeWithAnimation()
                        } else {
                            val target = when {
                                velocityY < -QUEUE_DISMISS_FLING_VELOCITY -> 1f
                                progress - dragStartProgress > 0.2f -> 1f
                                progress >= 0.5f -> 1f
                                else -> 0f
                            }
                            if (target == 1f && velocityY < -QUEUE_DISMISS_FLING_VELOCITY) {
                                // 一甩上滑：弹开到全屏后把向上速度交给列表继续滚走
                                settleExpandedAndFlingList(velocityY)
                            } else {
                                settleTo(target)
                                if (target == 0f && dragStartProgress > 0.001f && velocityY > 0f) {
                                    // 展开态快速下滑收到折叠高度：停住时带一点弹性
                                    bounceFoldedSheet(velocityY)
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        settleTo(if (progress >= 0.5f) 1f else 0f)
                    },
                )
            },
    ) {
        val fullHeightPx = constraints.maxHeight.toFloat()
        val rootHeightPx = fullHeightPx
        // 弹层本体始终从状态栏下沿铺到屏幕底部，只是通过向下位移露出不同高度；
        // 所以无论怎么上拉，顶部都不会越过状态栏。
        val sheetHeightPx = (fullHeightPx - statusBarTopPx).coerceAtLeast(1f)
        val maxExitPx = (fullHeightPx - statusBarTopPx).coerceAtLeast(1f)
        SideEffect { exitTargetPx = maxExitPx }
        // 顶边 = 状态栏下沿 + 展开量 + 拖过折叠高度后的整页位移 + 折叠高度处的弹性位移
        // + 入场时从屏底滑上来的剩余量
        val baseTopPx = statusBarTopPx + (1f - progress) * collapsedTopInsetPx +
            exitDragPx + foldedBouncePx
        val introOffsetPx = (1f - enterFraction.coerceIn(0f, 1f)) *
            (fullHeightPx - baseTopPx).coerceAtLeast(0f)
        val sheetTopPx = baseTopPx + introOffsetPx
        val appearAlpha = ((1f - exitDragPx / maxExitPx).coerceIn(0f, 1f) *
            enterFraction.coerceIn(0f, 1f))

        // 遮罩：点空白处收起。展开时稍深一点，突出前景的队列。
        // 入场动画还没结束时先不接管点击（此时手指落下大多是急着上滑，不是要关队列）。
        val introReady = enterFraction >= 0.999f
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = (0.32f + 0.28f * progress) * appearAlpha))
                .pointerInput(introReady) {
                    if (introReady) {
                        detectTapGestures { closeWithAnimation() }
                    }
                },
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { sheetHeightPx.toDp() })
                .align(Alignment.TopStart)
                .offset { IntOffset(0, sheetTopPx.roundToInt()) }
                .nestedScroll(pullDownToDismiss),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 3.dp,
            shadowElevation = 14.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                QueueDragHandle()
                QueueHeader(
                    queueSize = queue.size,
                    shuffle = state.shuffle,
                    onToggleShuffle = actions.toggleShuffle,
                    onDismiss = ::closeWithAnimation,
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
                            // 折叠时禁用列表滚动，让上滑优先把队列拉到全屏；展开后再交给列表滚动。
                            // 列表区下拉过程中保持可滚动，确保同一次手势能持续收到嵌套滚动事件。
                            // 拖动排序期间也保持可滚动，否则折叠态下程序化 scrollBy 会被禁用而无法自动滚动。
                            userScrollEnabled = progress >= QueueExpandedThreshold ||
                                pullingDown || dragState.fromIndex >= 0,
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { coords ->
                                    // 折叠态下 Surface 底部会伸到屏幕外，自动滚动的「底边」
                                    // 要按屏幕上实际可见的列表区域（扣掉导航栏）来算。
                                    val topInRoot = coords.positionInRoot().y
                                    val visibleBottom = minOf(
                                        topInRoot + coords.size.height,
                                        rootHeightPx - navBarBottomPx,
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
                                        onDragCancel = { dragState.cancel() },
                                    )
                                },
                        )

                        // 被拖行浮在列表之上，不随原槽位一起被回收/裁切
                        val fromIndex = dragState.fromIndex
                        if (fromIndex in queue.indices) {
                            val slotTopPx =
                                (fromIndex - listState.firstVisibleItemIndex) * rowHeightPx -
                                    listState.firstVisibleItemScrollOffset + dragState.offsetY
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
                                            MaterialTheme.colorScheme.primary,
                                            0.24f,
                                        )
                                    ),
                            ) {
                                QueueRowContent(
                                    item = floatingItem,
                                    index = fromIndex,
                                    actions = actions,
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
private fun QueueDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
        )
    }
}

@Composable
private fun QueueHeader(
    queueSize: Int,
    shuffle: Boolean,
    onToggleShuffle: () -> Unit,
    onDismiss: () -> Unit,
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
                tint = if (shuffle) MaterialTheme.colorScheme.primary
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
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                }
            ),
    ) {
        // 被拖的行由浮层绘制，原槽位留空；让位的行按 translationFor 平移过来
        if (!dragging) {
            QueueRowContent(item = item, index = index, actions = actions)
        }
    }
}

/** 队列行内容：左侧拖动手柄（手势由外层固定捕获层处理）、中间曲目信息、右侧移除按钮。 */
@Composable
private fun QueueRowContent(
    item: QueueItem,
    index: Int,
    actions: PlayerActions,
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
                tint = if (isCurrent) MaterialTheme.colorScheme.primary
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
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = item.title.ifBlank { "未知歌曲" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary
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
                            color = MaterialTheme.colorScheme.primary,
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
