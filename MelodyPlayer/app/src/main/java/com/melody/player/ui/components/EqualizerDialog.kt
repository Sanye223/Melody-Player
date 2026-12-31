package com.melody.player.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.melody.player.data.SettingsRepository
import com.melody.player.playback.EqualizerPresets
import com.melody.player.ui.i18n.Text
import com.melody.player.ui.screens.SwitchRow
import kotlin.math.roundToInt

internal fun equalizerPresetLabel(presetId: String): String = when (presetId) {
    EqualizerPresets.PRESET_POP -> "流行"
    EqualizerPresets.PRESET_ROCK -> "摇滚"
    EqualizerPresets.PRESET_JAZZ -> "爵士"
    EqualizerPresets.PRESET_CLASSICAL -> "古典"
    EqualizerPresets.PRESET_VOCAL -> "人声"
    EqualizerPresets.PRESET_CUSTOM -> "自定义"
    else -> "平直"
}

internal fun formatEqualizerLevel(millibel: Int): String {
    val db = millibel / 100f
    val text = if (millibel % 100 == 0) {
        String.format(java.util.Locale.US, "%+.0f", db)
    } else {
        String.format(java.util.Locale.US, "%+.1f", db)
    }
    val normalized = if (millibel == 0) "0" else text
    return "$normalized dB"
}

/** 当前均衡器预设行：标题 + 当前预设名 + 箭头，点击打开预设选择。设置页与播放页弹窗共用。 */
@Composable
internal fun EqualizerPresetRow(preset: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "均衡器预设",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = equalizerPresetLabel(preset),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "打开均衡器预设",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 5 段均衡器增益滑杆与「重置均衡器」按钮。设置页与播放页弹窗共用。 */
@Composable
internal fun EqualizerBandSliders(
    preset: String,
    bandLevels: List<Int>,
    onPresetChange: (String) -> Unit,
    onBandsChange: (List<Int>) -> Unit,
) {
    val effectiveBands = remember(preset, bandLevels) {
        EqualizerPresets.levelsFor(preset, bandLevels)
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        EqualizerPresets.bandLabels.forEachIndexed { index, label ->
            val level = effectiveBands.getOrElse(index) { 0 }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = formatEqualizerLevel(level),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = (level / 100f).coerceIn(-15f, 15f),
                onValueChange = { raw ->
                    val updated = effectiveBands.toMutableList()
                    updated[index] = (raw.roundToInt() * 100)
                        .coerceIn(
                            SettingsRepository.MIN_EQ_BAND_LEVEL,
                            SettingsRepository.MAX_EQ_BAND_LEVEL,
                        )
                    onBandsChange(updated)
                },
                valueRange = -15f..15f,
                steps = 29,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = {
                onPresetChange(EqualizerPresets.PRESET_FLAT)
                onBandsChange(List(SettingsRepository.EQUALIZER_BAND_COUNT) { 0 })
            }) { Text("重置均衡器") }
        }
    }
}

/** 均衡器预设单选弹窗。 */
@Composable
internal fun EqualizerPresetPickerDialog(
    selectedPreset: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("均衡器预设") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                EqualizerPresets.presetIds().forEach { presetId ->
                    val selected = selectedPreset == presetId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(presetId) },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Text(
                            text = equalizerPresetLabel(presetId),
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
}

/**
 * 播放页的均衡器弹窗：总开关、预设选择、5 段增益滑杆与重置。
 * 与「设置 → 播放 → 均衡器」读写同一组设置回调；系统不支持时由既有逻辑静默降级。
 */
@Composable
fun EqualizerDialog(
    enabled: Boolean,
    preset: String,
    bandLevels: List<Int>,
    onEnabledChange: (Boolean) -> Unit,
    onPresetChange: (String) -> Unit,
    onBandsChange: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    var showPresetPicker by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("均衡器") },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SwitchRow(
                    icon = Icons.Rounded.Equalizer,
                    title = "均衡器",
                    summary = "系统 5 段均衡器，部分机型或蓝牙可能不支持",
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                EqualizerPresetRow(preset = preset) { showPresetPicker = true }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                EqualizerBandSliders(
                    preset = preset,
                    bandLevels = bandLevels,
                    onPresetChange = onPresetChange,
                    onBandsChange = onBandsChange,
                )
            }
        },
    )
    if (showPresetPicker) {
        EqualizerPresetPickerDialog(
            selectedPreset = preset,
            onSelect = { presetId ->
                onPresetChange(presetId)
                showPresetPicker = false
            },
            onDismiss = { showPresetPicker = false },
        )
    }
}
