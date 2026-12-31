package com.melody.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.melody.player.data.PlayerActionButton
import com.melody.player.data.PlayerActionButtons
import com.melody.player.ui.components.playerActionIcon
import com.melody.player.ui.components.playerActionLabel
import com.melody.player.ui.i18n.Text
import kotlin.math.roundToInt

/** 操作按钮自定义页里每一槽的高度（与 48dp 拖动手柄触控区 + 上下各 4dp 一致）。 */
private val ActionSlotRowHeight = 56.dp

private data class ActionPickerState(val targetIndex: Int?)

/**
 * 「播放页操作按钮」自定义页：拖动排序、替换（占用则互换）、移除、添加、恢复默认。
 * 改动即时生效并立即回调 [onChange]，AppRoot 负责持久化到设置与备份。
 */
@Composable
fun PlaybackActionButtonsScreen(
    buttons: List<PlayerActionButton>,
    onChange: (List<PlayerActionButton>) -> Unit,
    onBack: () -> Unit,
) {
    var localButtons by remember { mutableStateOf(buttons) }
    LaunchedEffect(buttons) {
        if (buttons != localButtons) localButtons = buttons
    }
    var picker by remember { mutableStateOf<ActionPickerState?>(null) }
    val density = LocalDensity.current
    val rowHeightPx = with(density) { ActionSlotRowHeight.toPx() }
    var dragIndex by remember { mutableStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    fun commit(newButtons: List<PlayerActionButton>) {
        localButtons = newButtons
        onChange(newButtons)
    }

    fun onDragStart(index: Int) {
        dragIndex = index
        dragOffsetY = 0f
    }

    fun onDrag(dy: Float) {
        val from = dragIndex
        if (from !in localButtons.indices) return
        dragOffsetY += dy
        val delta = (dragOffsetY / rowHeightPx).roundToInt()
        if (delta == 0) return
        val target = (from + delta).coerceIn(0, localButtons.lastIndex)
        if (target == from) return
        val moved = PlayerActionButtons.move(localButtons, from, target)
        localButtons = moved
        onChange(moved)
        dragOffsetY -= (target - from) * rowHeightPx
        dragIndex = target
    }

    fun onDragEnd() {
        dragIndex = -1
        dragOffsetY = 0f
    }

    SettingsSubScreen(title = "播放页操作按钮", onBack = onBack) { modifier ->
        Column(modifier = modifier) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "拖动左侧手柄调整顺序；点「替换」选择其他动作，选择已占用的动作会与对应位置互换。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                if (localButtons.isEmpty()) {
                    SettingsGroup {
                        Text(
                            text = "还没有操作按钮，点「添加动作」或「恢复默认」添加",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    SettingsGroup {
                        localButtons.forEachIndexed { index, action ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            key(action) {
                                ActionSlotRow(
                                    index = index,
                                    action = action,
                                    dragging = dragIndex == index,
                                    dragOffsetY = dragOffsetY,
                                    onDragStart = ::onDragStart,
                                    onDrag = ::onDrag,
                                    onDragEnd = ::onDragEnd,
                                    onReplace = { picker = ActionPickerState(index) },
                                    onRemove = { target ->
                                        commit(PlayerActionButtons.removeAt(localButtons, target))
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = { picker = ActionPickerState(targetIndex = null) },
                    enabled = localButtons.size < PlayerActionButtons.MAX_SLOTS,
                    modifier = Modifier.weight(1f),
                ) { Text("添加动作") }
                OutlinedButton(
                    onClick = { commit(PlayerActionButtons.reset()) },
                    modifier = Modifier.weight(1f),
                ) { Text("恢复默认") }
            }
        }
    }

    picker?.let { state ->
        ActionPickerDialog(
            state = state,
            buttons = localButtons,
            onSelect = { action ->
                val targetIndex = state.targetIndex
                if (targetIndex == null) {
                    commit(PlayerActionButtons.add(localButtons, action))
                } else if (localButtons.getOrNull(targetIndex) != action) {
                    commit(PlayerActionButtons.replace(localButtons, targetIndex, action))
                }
                picker = null
            },
            onDismiss = { picker = null },
        )
    }
}

@Composable
private fun ActionSlotRow(
    index: Int,
    action: PlayerActionButton,
    dragging: Boolean,
    dragOffsetY: Float,
    onDragStart: (Int) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onReplace: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    val currentIndex by rememberUpdatedState(index)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnReplace by rememberUpdatedState(onReplace)
    val currentOnRemove by rememberUpdatedState(onRemove)
    val currentDragging by rememberUpdatedState(dragging)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (dragging) 2f else 0f)
            .graphicsLayer {
                if (currentDragging) {
                    translationY = dragOffsetY
                    shadowElevation = 10.dp.toPx()
                    shape = RoundedCornerShape(14.dp)
                    clip = true
                }
            }
            .background(
                color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                shape = RoundedCornerShape(14.dp),
            )
            .height(ActionSlotRowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { currentOnDragStart(currentIndex) },
                        onDragEnd = { currentOnDragEnd() },
                        onDragCancel = { currentOnDragEnd() },
                    ) { change, dragAmount ->
                        change.consume()
                        currentOnDrag(dragAmount.y)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "拖动排序",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = playerActionIcon(action),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = playerActionLabel(action),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            softWrap = false,
        )
        TextButton(onClick = { currentOnReplace(currentIndex) }) { Text("替换") }
        TextButton(onClick = { currentOnRemove(currentIndex) }) { Text("移除") }
    }
}

@Composable
private fun ActionPickerDialog(
    state: ActionPickerState,
    buttons: List<PlayerActionButton>,
    onSelect: (PlayerActionButton) -> Unit,
    onDismiss: () -> Unit,
) {
    val replaceIndex = state.targetIndex
    val options = if (replaceIndex == null) {
        PlayerActionButtons.available(buttons)
    } else {
        PlayerActionButton.entries
    }
    val currentAction = replaceIndex?.let { buttons.getOrNull(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (replaceIndex == null) "添加动作" else "替换动作") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { action ->
                    val occupiedBy = buttons.indexOf(action)
                    val selected = action == currentAction
                    val swap = replaceIndex != null && occupiedBy >= 0 &&
                        occupiedBy != replaceIndex && !selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(action) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = playerActionIcon(action),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = playerActionLabel(action),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp),
                        )
                        when {
                            selected -> Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            swap -> Text(
                                text = "互换",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
