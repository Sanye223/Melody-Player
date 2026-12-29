package com.melody.player.ui.components

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 队列每行的高度，同时也是拖动重排时每一格的步长；行与行之间不留间距，换算才精准。 */
private val QueueRowHeight = 68.dp

/**
 * 初始弹出时，弹窗顶部比状态栏下沿再往下的距离。
 * 约等于露出 8 行歌曲（对齐参考截图）：不是一打开就全屏，也不能盖住通知栏。
 */
private val QueueCollapsedTopInset = 110.dp

/** 向下滑超过这段距离（或松手速度够快）就关闭队列弹层，回到打开队列前的播放页。 */
private val QueueDismissDrag = 64.dp

/**
 * 展开状态下往下拖时，先收回到折叠高度（约 8 行）并在这里“卡住”：
 * 手指必须停顿至少这么久，再继续往下滑才会真正退出队列。
 * 连续一口气往下滑不会直接退出，避免误触。
 */
private const val QueueExitPauseMs = 200L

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

/**
 * 播放队列底部弹窗。
 *
 * - 展示真实播放队列：[PlayerUiState.queue] 的顺序就是实际播放顺序（随机播放时是重排后的顺序），
 *   当前曲用主题色底色 + 「正在播放」字样高亮；
 * - 点击某一项跳到该曲并播放；右侧按钮从队列移除；
 * - 左侧手柄**长按后上下拖动**可重排（松手时只发一次 queueMove）；
 *   旁边的上移 / 下移小箭头是辅助操作（长队列、无障碍场景也能移动）；
 * - 空队列时给出提示。
 *
 * 弹出方式（不直接用 M3 ModalBottomSheet，因为它要么只到半屏、要么直接铺满并顶到状态栏）：
 * - 打开时停在「折叠高度」，约露出 8 行；
 * - 在弹层上向上滑会实时跟手拉高，最高到状态栏下沿为止（全屏但不盖通知栏）；
 * - 松手按拖动距离与速度决定展开/收回到折叠高度；展开后往下拖先收回到折叠高度并停顿，
 *   停顿后继续下拉才关闭队列（折叠时直接下拉则立即关闭）；队列弹层挂在 AppRoot 最外层，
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
    val rowHeightPx = with(density) { QueueRowHeight.toPx() }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat().coerceAtLeast(0f)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat().coerceAtLeast(0f)
    val collapsedTopInsetPx = with(density) { QueueCollapsedTopInset.toPx() }
    val dismissDragPx = with(density) { QueueDismissDrag.toPx() }
    val scope = rememberCoroutineScope()
    // 0 = 初始折叠高度（约 8 行），1 = 全屏（顶部停在状态栏下沿）
    var progress by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var dragStartProgress by remember { mutableFloatStateOf(0f) }
    var dragTotalY by remember { mutableFloatStateOf(0f) }
    val velocityTracker = remember { VelocityTracker() }
    // 折叠高度之后继续向下拖的整页位移（px）。展开状态下往下拖时，先收起展开量并停在
    // 折叠高度（档位）；手指停顿后继续往下滑才累加到 exitDragPx 里，面板跟着手指滑向屏幕底部。
    // 松手后够远就接着滑出并卸载，不够就弹回折叠高度。
    var exitDragPx by remember { mutableFloatStateOf(0f) }
    // 当前手势是否已经越过「折叠档位」进入可退出的第二阶段；停顿前为 false，只停在折叠高度。
    var exitArmed by remember { mutableStateOf(false) }
    // 上一次拖动/嵌套滚动事件的时间（uptimeMillis），用来判断手指是否在折叠档位停顿过。
    var lastDragUptime by remember { mutableStateOf(0L) }
    var lastPullUptime by remember { mutableStateOf(0L) }
    // 列表区下拉时暂时保持 LazyColumn 可滚动，让同一次手势能继续收到嵌套滚动事件；
    // 松手（onPreFling/onPostFling）后复位。
    var pullingDown by remember { mutableStateOf(false) }
    // 整页完全滑出需要的位移，在 BoxWithConstraints 里按实际屏幕高度更新
    var exitTargetPx by remember { mutableFloatStateOf(1f) }
    // 打开动画：0 = 还藏在屏幕底部之外，1 = 停在初始折叠高度（约 8 行）。
    var enterFraction by remember { mutableFloatStateOf(0f) }
    var introJob by remember { mutableStateOf<Job?>(null) }
    // 下拉关闭只触发一次，避免嵌套滚动回调在退场动画期间重复触发
    var dismissRequested by remember { mutableStateOf(false) }
    val progressState = rememberUpdatedState(progress)

    fun settleTo(target: Float) {
        settleJob?.cancel()
        exitArmed = false
        lastDragUptime = 0L
        lastPullUptime = 0L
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

    /** 平滑退场：整块队列向下滑出屏幕、遮罩淡出，动画结束后再真正卸载。 */
    fun closeWithAnimation() {
        if (dismissRequested || exitDragPx >= exitTargetPx) return
        dismissRequested = true
        // 打开动画还没走完就关闭时，先结束入场，避免两个位移方向互相打架
        introJob?.cancel()
        enterFraction = 1f
        settleJob?.cancel()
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
     * 也就是会多停一次。onPostScroll 接住这个剩余位移，才能在同一手势里继续收到折叠档位。
     *
     * 收起规则：先收回到刚打开的折叠高度并停住；在折叠高度停顿 >= QueueExitPauseMs
     * 之后继续下滑才累计退出位移；折叠状态下直接下拉则立即进入退出阶段。
     */
    fun consumePullDown(availableY: Float, source: NestedScrollSource): Boolean {
        if (source != NestedScrollSource.UserInput) return false
        if (dismissRequested) return false
        if (progressState.value < QueueExpandedThreshold && !pullingDown) return false
        if (availableY <= 0f) return false
        val atTop = listState.firstVisibleItemIndex == 0 &&
            listState.firstVisibleItemScrollOffset == 0
        if (!atTop) {
            lastPullUptime = 0L
            return false
        }
        val now = SystemClock.uptimeMillis()
        if (!pullingDown) {
            // 新手势从展开状态开始：先清空退出武装，直到在折叠档位停顿过才允许退出
            exitArmed = false
            lastPullUptime = 0L
        }
        pullingDown = true
        val wasCollapsed = progressState.value <= 0.001f
        var remaining = availableY
        val collapsePx = progressState.value * collapsedTopInsetPx
        val used = minOf(remaining, collapsePx)
        if (used > 0f) {
            settleJob?.cancel()
            progress = (progressState.value - used / collapsedTopInsetPx)
                .coerceIn(0f, 1f)
            remaining -= used
        }
        if (remaining > 0f && wasCollapsed &&
            (exitArmed || (lastPullUptime > 0L && now - lastPullUptime >= QueueExitPauseMs))
        ) {
            exitArmed = true
            exitDragPx = (exitDragPx + remaining).coerceIn(0f, exitTargetPx)
        }
        lastPullUptime = now
        if (exitArmed && exitDragPx > dismissDragPx) closeWithAnimation()
        return true
    }

    // 展开后列表拉到顶继续往下拉：在 LazyColumn 吃掉位移之前（onPreScroll）或到顶的边界帧
    // （onPostScroll）把向下的量接管：先收起展开量、停在折叠档位；停顿后再下拉才累计退出位移。
    val pullDownToDismiss = remember(dismissDragPx, listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (dismissRequested) return Offset.Zero
                if (available.y > 0f) {
                    if (!consumePullDown(available.y, source)) return Offset.Zero
                    // 把向下的位移全部消费掉：不让列表越界回弹，也不让它漏给外层
                    return Offset(0f, available.y)
                } else if (available.y < 0f) {
                    exitArmed = false
                    lastPullUptime = 0L
                    if (pullingDown && (exitDragPx > 0f || progressState.value < QueueExpandedThreshold)) {
                        // 同一手势里反向上滑：先收回退出位移，再恢复展开量，剩下的交还列表滚动
                        var remaining = -available.y
                        val exitUse = minOf(remaining, exitDragPx)
                        exitDragPx -= exitUse
                        remaining -= exitUse
                        if (remaining > 0f) {
                            val need = (1f - progressState.value) * collapsedTopInsetPx
                            val use = minOf(remaining, need)
                            progress = (progressState.value + use / collapsedTopInsetPx)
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
                val armed = exitArmed
                val exitNow = exitDragPx
                pullingDown = false
                lastPullUptime = 0L
                exitArmed = false
                if (wasPulling && armed && exitNow > 0f &&
                    (exitNow > dismissDragPx || available.y > 700f)
                ) {
                    closeWithAnimation()
                    return available
                }
                if (wasPulling && (exitNow > 0f || progressState.value < QueueExpandedThreshold)) {
                    // 没停顿、没拖够就松手：回弹并停在折叠高度，不退出队列
                    settleTo(0f)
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
                // 接住它，继续把队列朝折叠档位收，避免同一次下滑在展开状态停一次。
                if (available.y <= 0f) return Offset.Zero
                return if (consumePullDown(available.y, source)) Offset(0f, available.y)
                else Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (pullingDown) {
                    pullingDown = false
                    lastPullUptime = 0L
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(20f)
            .clipToBounds()
            // 拖动手势挂在最外层覆盖层上：刚打开时弹层还在从底部滑入，手指可能落在
            // 尚未被弹层覆盖的遮罩区域；挂在这里才能立刻接管上滑，而不是当成遮罩点击把队列关掉。
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        introJob?.cancel()
                        enterFraction = 1f
                        settleJob?.cancel()
                        dragStartProgress = progress
                        dragTotalY = 0f
                        velocityTracker.resetTracking()
                        // 折叠状态直接下拉即可退出；展开状态必须先收回到折叠档位并停顿
                        exitArmed = progress <= 0.001f
                        lastDragUptime = 0L
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragTotalY += dragAmount
                        val now = change.uptimeMillis
                        velocityTracker.addPosition(now, change.position)
                        if (dragAmount < 0f) {
                            // 向上：先收回整页下拖量，再把展开量连续拉满；
                            // 拉满后如果手指还没松开，剩余位移立刻交给队列列表滚动，
                            // 不需要中途松手再重新上滑。
                            exitArmed = false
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
                            // 向下：从标题 / 手柄区域往下拖时直接收回展开量，到折叠档位后停住
                            // 等手指停顿，停顿后继续往下拖才进入退出阶段。列表内部的向下拖动
                            // 由 LazyColumn 自己消费（滚回顶部），只有到顶后的嵌套滚动才接管收起。
                            var remaining = dragAmount
                            if (remaining > 0f) {
                                val wasCollapsed = progress <= 0.001f
                                val collapsePx = progress * collapsedTopInsetPx
                                val used = minOf(remaining, collapsePx)
                                progress = (progress - used / collapsedTopInsetPx)
                                    .coerceIn(0f, 1f)
                                val extra = remaining - used
                                if (extra > 0f && wasCollapsed &&
                                    (exitArmed || (lastDragUptime > 0L && now - lastDragUptime >= QueueExitPauseMs))
                                ) {
                                    exitArmed = true
                                    exitDragPx = (exitDragPx + extra)
                                        .coerceIn(0f, exitTargetPx)
                                }
                            }
                        }
                        lastDragUptime = now
                    },
                    onDragEnd = {
                        val velocityY = velocityTracker.calculateVelocity().y
                        val armed = exitArmed
                        val exitNow = exitDragPx
                        exitArmed = false
                        lastDragUptime = 0L
                        // 只有越过折叠档位（折叠状态开始，或展开后停顿再继续下滑）且拖够远/够快，
                        // 才关闭队列回到播放页；展开后一口气下滑到折叠高度就松手只停在那里。
                        if (armed && exitNow > 0f &&
                            (exitNow > dismissDragPx || (velocityY > 700f && dragTotalY > 0f))
                        ) {
                            closeWithAnimation()
                        } else {
                            val target = when {
                                velocityY < -700f -> 1f
                                progress - dragStartProgress > 0.2f -> 1f
                                progress >= 0.5f -> 1f
                                else -> 0f
                            }
                            settleTo(target)
                        }
                    },
                    onDragCancel = {
                        exitArmed = false
                        lastDragUptime = 0L
                        settleTo(if (progress >= 0.5f) 1f else 0f)
                    },
                )
            },
    ) {
        val fullHeightPx = constraints.maxHeight.toFloat()
        // 弹层本体始终从状态栏下沿铺到屏幕底部，只是通过向下位移露出不同高度；
        // 所以无论怎么上拉，顶部都不会越过状态栏。
        val sheetHeightPx = (fullHeightPx - statusBarTopPx).coerceAtLeast(1f)
        val maxExitPx = (fullHeightPx - statusBarTopPx).coerceAtLeast(1f)
        SideEffect { exitTargetPx = maxExitPx }
        // 顶边 = 状态栏下沿 + 展开量 + 拖过折叠高度后的整页位移 + 入场时从屏底滑上来的剩余量
        val baseTopPx = statusBarTopPx + (1f - progress) * collapsedTopInsetPx + exitDragPx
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
                    LazyColumn(
                        state = listState,
                        // 折叠时禁用列表滚动，让上滑优先把队列拉到全屏；展开后再交给列表滚动。
                        // 列表区下拉过程中保持可滚动，确保同一次手势能持续收到嵌套滚动事件。
                        userScrollEnabled = progress >= QueueExpandedThreshold || pullingDown,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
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
                                lastIndex = queue.lastIndex,
                                rowHeightPx = rowHeightPx,
                                dragState = dragState,
                                actions = actions,
                            )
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
                    if (queueSize > 0) append(" · 长按左侧手柄拖动排序")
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
    lastIndex: Int,
    rowHeightPx: Float,
    dragState: QueueDragState,
    actions: PlayerActions,
) {
    // 读取最新的值：pointerInput 只在 key 变化时重启，闭包里不能直接捕获会过期的参数
    val lastIndexState = rememberUpdatedState(lastIndex)
    val actionsState = rememberUpdatedState(actions)
    val haptics = LocalHapticFeedback.current
    val isCurrent = item.isCurrent

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(QueueRowHeight)
            // 被拖的行画在最上层，盖住正在让位的行
            .zIndex(if (dragState.fromIndex == index) 1f else 0f)
            .graphicsLayer {
                translationY = dragState.translationFor(index, rowHeightPx)
                val dragging = dragState.fromIndex == index
                shadowElevation = if (dragging) 12.dp.toPx() else 0f
                shape = QueueRowShape
                clip = dragging
            }
            .background(
                if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else Color.Transparent,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 4.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 长按拖动手柄：拖动期间不改列表顺序，只做跟手/让位的视觉位移，
            // 松手时才真正 queueMove —— 手势节点不会因为重排被换位而中断。
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(32.dp)
                    .pointerInput(dragState, index, rowHeightPx) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                // 长按触发时给一下震动反馈，让用户知道已经进入拖动状态
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragState.start(index, rowHeightPx)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragState.dragBy(dragAmount.y, lastIndexState.value)
                            },
                            onDragEnd = {
                                dragState.finish()?.let { (from, to) ->
                                    actionsState.value.queueMove(from, to)
                                }
                            },
                            onDragCancel = { dragState.cancel() },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "长按拖动排序",
                    tint = if (isCurrent) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp),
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

            // 上移 / 下移：拖动之外的辅助操作（长队列、无障碍场景也能重排）
            Column(modifier = Modifier.width(28.dp)) {
                MiniIconButton(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "上移",
                    enabled = index > 0,
                    onClick = { actions.queueMove(index, index - 1) },
                )
                MiniIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "下移",
                    enabled = index < lastIndex,
                    onClick = { actions.queueMove(index, index + 1) },
                )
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
}

/** 队列里的小号图标按钮（上移 / 下移），尺寸压小以便在 68dp 行内上下叠放。 */
@Composable
private fun MiniIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 28.dp, height = 26.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
            modifier = Modifier.size(20.dp),
        )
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
