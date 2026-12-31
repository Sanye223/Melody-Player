package com.melody.player.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.melody.player.playback.SLEEP_CUSTOM_MINUTES_MAX
import com.melody.player.playback.SLEEP_CUSTOM_MINUTES_MIN
import com.melody.player.playback.SleepTimerMode
import com.melody.player.playback.SleepTimerState
import com.melody.player.playback.defaultSleepCustomMinutes
import com.melody.player.playback.sleepTimerModeLabel
import com.melody.player.playback.sleepTimerSummary
import com.melody.player.ui.i18n.Text

/**
 * 睡眠定时选择框：设置页和播放页顶栏共用同一个入口。
 * 普通选项（关闭 / 15 / 30 / 60 / 播完当前歌曲 / 播完当前队列）选中后立即通过 [onSelect] 生效并关闭对话框；
 * 选「自定义时长…」时先弹出嵌套输入框，确认 1~720 的分钟数后通过 [onSelectCustom] 回传并关闭两层。
 * 到点后自动暂停播放（播放层可结合 [SleepTimerState.isCountdown] / [SleepTimerState.fadeVolume] 做最后 10 秒淡出）。
 *
 * @param onSelectCustom 自定义分钟确认回调（参数为 1~720 的分钟数）。默认空实现，保证只传前三个参数的旧调用方仍可编译；
 *   接入方需要在该回调里以自定义分钟选中 [SleepTimerMode.CUSTOM]（对话框本身不会额外调用 [onSelect]）。
 */
@Composable
fun SleepTimerDialog(
    state: SleepTimerState,
    onSelect: (SleepTimerMode) -> Unit,
    onDismiss: () -> Unit,
    onSelectCustom: (Int) -> Unit = {},
) {
    var showCustomDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("睡眠定时") },
        text = {
            // 7 个选项在矮屏 / 横屏下可能超出对话框高度，允许纵向滚动避免最后几项被裁掉。
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "当前：${sleepTimerSummary(state)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                // 枚举声明顺序即展示顺序：OFF、15、30、60、CUSTOM、END_OF_TRACK、END_OF_QUEUE。
                SleepTimerMode.entries.forEach { mode ->
                    val selected = state.mode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    if (mode == SleepTimerMode.CUSTOM) {
                                        // 自定义时长需要先输入分钟数：只打开嵌套输入框，不立即生效。
                                        showCustomDialog = true
                                    } else {
                                        onSelect(mode)
                                        onDismiss()
                                    }
                                },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Text(
                            text = sleepTimerModeLabel(mode),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )

    if (showCustomDialog) {
        SleepTimerCustomMinutesDialog(
            // 默认 45 分钟；之前选过自定义时长且仍合法时沿用当前 customMinutes。
            initialMinutes = defaultSleepCustomMinutes(state),
            onConfirm = { minutes ->
                showCustomDialog = false
                onSelectCustom(minutes)
                onDismiss()
            },
            // 取消 / 点外部 / 返回键只关闭这一层，回到睡眠定时列表，不改变当前定时。
            onDismiss = { showCustomDialog = false },
        )
    }
}

/**
 * 自定义睡眠定时输入框：嵌套在 [SleepTimerDialog] 之上。
 * 输入只保留数字（最多 4 位）；不是 1~720 的整数分钟时显示错误文案并禁用「确定」。
 * 点「确定」后把分钟数交给 [onConfirm]（由调用方负责 onSelectCustom + 关闭两层）。
 */
@Composable
private fun SleepTimerCustomMinutesDialog(
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember(initialMinutes) { mutableStateOf(initialMinutes.toString()) }
    val minutes = parseSleepCustomMinutes(input)
    val valid = minutes != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义睡眠定时") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { value ->
                    // 只收数字并限制到 4 位：避免粘贴进非数字 / 超长内容，越界值由下方校验提示。
                    input = value.filter { it.isDigit() }.take(4)
                },
                label = { Text("分钟") },
                singleLine = true,
                isError = !valid,
                supportingText = if (valid) {
                    null
                } else {
                    {
                        Text(
                            text = "请输入 1~720 之间的分钟数",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { minutes?.let(onConfirm) },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { minutes?.let(onConfirm) },
                enabled = valid,
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

/** 自定义分钟校验：只接受 1~720 的整数分钟，其余（空、非数字、越界）返回 null。 */
private fun parseSleepCustomMinutes(input: String): Int? {
    val minutes = input.trim().toIntOrNull() ?: return null
    return minutes.takeIf { it in SLEEP_CUSTOM_MINUTES_MIN..SLEEP_CUSTOM_MINUTES_MAX }
}
