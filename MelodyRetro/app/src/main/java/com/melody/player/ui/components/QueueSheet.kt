package com.melody.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.melody.player.ui.i18n.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.melody.player.playback.PlayerUiState
import com.melody.player.playback.QueueItem
import com.melody.player.ui.PlayerActions
import kotlin.math.roundToInt

/** 队列每行的高度，同时也是拖动重排时每一格的步长；行与行之间不留间距，换算才精准。 */
private val QueueRowHeight = 68.dp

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
 * 由播放页接入：`if (showQueue) PlayQueueSheet(state, actions, onDismiss = { showQueue = false })`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayQueueSheet(
    state: PlayerUiState,
    actions: PlayerActions,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val dragState = remember { QueueDragState() }
    val queue = state.queue
    val rowHeightPx = with(LocalDensity.current) { QueueRowHeight.toPx() }

    // 打开时自动滚到当前曲：长队列也能一眼看到正在播的那首
    LaunchedEffect(Unit) {
        val currentIndex = queue.indexOfFirst { it.isCurrent }
        if (currentIndex > 0) listState.scrollToItem(currentIndex)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        QueueHeader(
            queueSize = queue.size,
            shuffle = state.shuffle,
            onToggleShuffle = actions.toggleShuffle,
            onDismiss = onDismiss,
        )
        if (queue.isEmpty()) {
            EmptyQueueHint()
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    // fill = false：歌少时弹窗贴着内容高度，歌多时才撑到上限并内部滚动
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 24.dp),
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
