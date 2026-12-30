@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.melody.player.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class Md3SheetValue {
    Hidden,
    PartiallyExpanded,
    Expanded,
}

internal data class Md3SheetMetrics(
    val fullHeightPx: Float,
    val statusBarTopPx: Float,
    val collapsedOffsetPx: Float,
    val expandedOffsetPx: Float,
    val hiddenOffsetPx: Float,
)

internal fun computeMd3SheetMetrics(
    fullHeightPx: Float,
    statusBarTopPx: Float,
    collapsedTopPx: Float,
    expandable: Boolean,
): Md3SheetMetrics {
    val status = statusBarTopPx.coerceAtLeast(0f)
    val full = fullHeightPx.coerceAtLeast(status)
    val collapsed = collapsedTopPx.coerceIn(status, full)
    return Md3SheetMetrics(
        fullHeightPx = full,
        statusBarTopPx = status,
        collapsedOffsetPx = collapsed,
        expandedOffsetPx = if (expandable) status else collapsed,
        hiddenOffsetPx = full,
    )
}

internal fun md3ScrimProgress(
    currentOffset: Float,
    hiddenOffsetPx: Float,
    expandedOffsetPx: Float,
): Float = ((hiddenOffsetPx - currentOffset) /
    (hiddenOffsetPx - expandedOffsetPx).coerceAtLeast(1f)).coerceIn(0f, 1f)

/** MD3 弹层的位置 / 展开控制，供内容区（如队列自动滚动时展开）使用。 */
@Stable
class Md3BottomSheetScope internal constructor(
    internal val anchored: AnchoredDraggableState<Md3SheetValue>,
) {
    var expandedOffsetPx by mutableFloatStateOf(0f)
        internal set
    var collapsedOffsetPx by mutableFloatStateOf(0f)
        internal set
    var hiddenOffsetPx by mutableFloatStateOf(0f)
        internal set
    var fullHeightPx by mutableFloatStateOf(0f)
        internal set

    internal var dismissAction: () -> Unit = {}

    val offset: Float
        get() = anchored.offset

    fun dismiss() = dismissAction()

    /** 折叠态到全屏的展开进度：0 = 折叠高度，1 = 全屏。 */
    val expandProgress: Float
        get() {
            val span = (collapsedOffsetPx - expandedOffsetPx).coerceAtLeast(1f)
            return ((collapsedOffsetPx - anchored.offset) / span).coerceIn(0f, 1f)
        }

    fun dispatchRawDelta(delta: Float): Float = anchored.dispatchRawDelta(delta)

    suspend fun settle(velocity: Float) {
        anchored.settle(velocity)
    }

    suspend fun expand() {
        anchored.animateTo(Md3SheetValue.Expanded)
    }

    suspend fun partialExpand() {
        anchored.animateTo(Md3SheetValue.PartiallyExpanded)
    }

    suspend fun hide() {
        anchored.animateTo(Md3SheetValue.Hidden)
    }
}

/**
 * 按 Material 3 标准实现的模态底部弹层：
 * - 外观全部取自 M3 默认值：28dp 顶部圆角、`BottomSheetDefaults.DragHandle()`、`ContainerColor`、
 *   `ScrimColor`、`Elevation`；
 * - 手势与 M3 `ModalBottomSheet` 相同：拖动跟手、位置阈值 56dp、速度阈值 125dp/s、
 *   300ms FastOutSlowIn 回弹；三个锚点 Hidden / PartiallyExpanded / Expanded，
 *   上滑可一路拉到全屏，下滑可回到折叠高度或继续拖出关闭；
 * - 内容区滚动与弹层手势通过 nested scroll 协作：折叠时上滑优先拉起弹层，展开后内容才滚动，
 *   内容到顶继续下滑则收回弹层；遮罩点击与返回键执行关闭动画；
 * - 全屏时顶部停在状态栏下沿，不覆盖通知栏 / 状态栏。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun Md3BottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    expandable: Boolean = true,
    sheetTitle: String = "底部弹层",
    collapsedTop: (fullHeightPx: Float, statusBarTopPx: Float) -> Float,
    content: @Composable ColumnScope.(Md3BottomSheetScope) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat().coerceAtLeast(0f)
    val positionalThreshold = with(density) { 56.dp.toPx() }
    val velocityThreshold = with(density) { 125.dp.toPx() }
    val animationSpec = remember { tween<Float>(durationMillis = 300, easing = FastOutSlowInEasing) }
    val decaySpec = remember(density) { splineBasedDecay<Float>(density) }
    var dismissed by remember { mutableStateOf(false) }
    var hasBeenVisible by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(20f)
            .clipToBounds(),
    ) {
        val rawFullHeightPx = constraints.maxHeight.toFloat()
        val sheetMetrics = computeMd3SheetMetrics(
            fullHeightPx = rawFullHeightPx,
            statusBarTopPx = statusBarTopPx,
            collapsedTopPx = collapsedTop(rawFullHeightPx, statusBarTopPx),
            expandable = expandable,
        )
        val fullHeightPx = sheetMetrics.fullHeightPx
        val collapsedOffsetPx = sheetMetrics.collapsedOffsetPx
        val expandedOffsetPx = sheetMetrics.expandedOffsetPx
        val hiddenOffsetPx = sheetMetrics.hiddenOffsetPx
        val anchors = remember(fullHeightPx, statusBarTopPx, collapsedOffsetPx, expandable) {
            DraggableAnchors {
                Md3SheetValue.Hidden at hiddenOffsetPx
                if (expandable) {
                    Md3SheetValue.PartiallyExpanded at collapsedOffsetPx
                    Md3SheetValue.Expanded at expandedOffsetPx
                } else {
                    Md3SheetValue.Expanded at collapsedOffsetPx
                }
            }
        }
        val anchored = remember {
            AnchoredDraggableState(
                initialValue = Md3SheetValue.Hidden,
                anchors = anchors,
                positionalThreshold = { positionalThreshold },
                velocityThreshold = { velocityThreshold },
                snapAnimationSpec = animationSpec,
                decayAnimationSpec = decaySpec,
                confirmValueChange = { true },
            )
        }
        val sheetScope = remember { Md3BottomSheetScope(anchored) }
        fun dismiss() {
            if (dismissed) return
            dismissed = true
            scope.launch {
                anchored.animateTo(Md3SheetValue.Hidden)
                onDismissRequest()
            }
        }

        SideEffect {
            anchored.updateAnchors(anchors)
            sheetScope.expandedOffsetPx = expandedOffsetPx
            sheetScope.collapsedOffsetPx = collapsedOffsetPx
            sheetScope.hiddenOffsetPx = hiddenOffsetPx
            sheetScope.fullHeightPx = fullHeightPx
            sheetScope.dismissAction = ::dismiss
        }

        // 预测性返回：手势进行时把弹层按进度拖向隐藏锚点，取消则回弹到原锚点，提交后关闭。
        PredictiveBackHandler(enabled = !dismissed) { backEvents ->
            val startValue = anchored.currentValue.takeIf { it != Md3SheetValue.Hidden }
                ?: if (expandable) Md3SheetValue.PartiallyExpanded else Md3SheetValue.Expanded
            val fallbackOffset = when (startValue) {
                Md3SheetValue.Expanded -> expandedOffsetPx
                Md3SheetValue.PartiallyExpanded -> collapsedOffsetPx
                Md3SheetValue.Hidden -> hiddenOffsetPx
            }
            val startOffset = anchored.offset.takeUnless { it.isNaN() } ?: fallbackOffset
            // 手势过程中停在隐藏锚点上方 2px，避免 snapshotFlow 提前判定为已关闭导致取消手势无法回弹
            val maxGestureOffset = (hiddenOffsetPx - 2f).coerceAtLeast(startOffset)
            var dragging = false
            try {
                backEvents.collect { event ->
                    dragging = true
                    val target = (startOffset +
                        (hiddenOffsetPx - startOffset) * event.progress.coerceIn(0f, 1f))
                        .coerceAtMost(maxGestureOffset)
                    anchored.dispatchRawDelta(target - anchored.offset)
                }
            } catch (e: CancellationException) {
                if (dragging) {
                    scope.launch { anchored.animateTo(startValue) }
                }
                throw e
            }
            if (!dismissed) dismiss()
        }

        LaunchedEffect(Unit) {
            if (!hasBeenVisible) {
                anchored.animateTo(
                    if (expandable) Md3SheetValue.PartiallyExpanded else Md3SheetValue.Expanded
                )
                hasBeenVisible = true
            }
        }

        LaunchedEffect(anchored, hiddenOffsetPx) {
            snapshotFlow { anchored.offset }.collect { value ->
                if (hasBeenVisible && value >= hiddenOffsetPx - 1f && !dismissed) {
                    dismissed = true
                    onDismissRequest()
                }
            }
        }

        val nestedScrollConnection = remember(anchored, expandedOffsetPx, hiddenOffsetPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y < 0f && anchored.offset > expandedOffsetPx) {
                        val consumed = anchored.dispatchRawDelta(available.y)
                        return Offset(0f, consumed)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y > 0f && anchored.offset < hiddenOffsetPx) {
                        val consumedDown = anchored.dispatchRawDelta(available.y)
                        return Offset(0f, consumedDown)
                    }
                    if (available.y < 0f && anchored.offset > expandedOffsetPx) {
                        val consumedUp = anchored.dispatchRawDelta(available.y)
                        return Offset(0f, consumedUp)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (anchored.offset > expandedOffsetPx + 0.5f) {
                        anchored.settle(available.y)
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    if (anchored.offset > expandedOffsetPx + 0.5f) {
                        anchored.settle(available.y)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val currentOffset = anchored.offset.takeUnless { it.isNaN() } ?: hiddenOffsetPx
        val scrimColor = BottomSheetDefaults.ScrimColor
        val scrimProgress = md3ScrimProgress(currentOffset, hiddenOffsetPx, expandedOffsetPx)
        val scrimInteraction = remember { MutableInteractionSource() }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(scrimColor.copy(alpha = scrimColor.alpha * scrimProgress))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClickLabel = "关闭弹层",
                ) { dismiss() },
        )

        val sheetHeightPx = (fullHeightPx - expandedOffsetPx).coerceAtLeast(1f)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { sheetHeightPx.toDp() })
                .align(Alignment.TopStart)
                .offset { IntOffset(0, currentOffset.roundToInt()) }
                .semantics {
                    paneTitle = sheetTitle
                    isTraversalGroup = true
                }
                .nestedScroll(nestedScrollConnection)
                .anchoredDraggable(anchored, Orientation.Vertical),
            shape = BottomSheetDefaults.ExpandedShape,
            color = BottomSheetDefaults.ContainerColor,
            contentColor = contentColorFor(BottomSheetDefaults.ContainerColor),
            tonalElevation = BottomSheetDefaults.Elevation,
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BottomSheetDefaults.DragHandle()
                content(sheetScope)
            }
        }
    }
}
