package com.melody.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.melody.player.data.SettingsRepository
import com.melody.player.ui.i18n.Text
import com.melody.player.ui.screens.formatPlaybackSpeed
import com.melody.player.ui.screens.signedSemitones
import kotlin.math.roundToInt

private val speedPresets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val pitchPresets = listOf(-6, -3, 0, 3, 6)

/** 播放速度与音调调节弹窗：播放页操作行与设置 → 播放共用。 */
@Composable
fun PlaybackSpeedDialog(
    speed: Float,
    pitchSemitones: Int,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("播放速度与音调") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "播放速度 ${formatPlaybackSpeed(speed)}",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Slider(
                    value = speed,
                    onValueChange = { raw ->
                        val stepped = (raw * 20f).roundToInt() / 20f
                        onSpeedChange(
                            stepped.coerceIn(
                                SettingsRepository.MIN_PLAYBACK_SPEED,
                                SettingsRepository.MAX_PLAYBACK_SPEED,
                            )
                        )
                    },
                    valueRange = SettingsRepository.MIN_PLAYBACK_SPEED..SettingsRepository.MAX_PLAYBACK_SPEED,
                    steps = 29,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    speedPresets.take(3).forEach { preset ->
                        PresetChip(
                            text = formatPlaybackSpeed(preset),
                            selected = kotlin.math.abs(speed - preset) < 0.001f,
                            onClick = { onSpeedChange(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    speedPresets.drop(3).forEach { preset ->
                        PresetChip(
                            text = formatPlaybackSpeed(preset),
                            selected = kotlin.math.abs(speed - preset) < 0.001f,
                            onClick = { onSpeedChange(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "音调 ${signedSemitones(pitchSemitones)} 半音",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Slider(
                    value = pitchSemitones.toFloat(),
                    onValueChange = { raw ->
                        onPitchChange(
                            raw.roundToInt().coerceIn(
                                SettingsRepository.MIN_PITCH_SEMITONES,
                                SettingsRepository.MAX_PITCH_SEMITONES,
                            )
                        )
                    },
                    valueRange = SettingsRepository.MIN_PITCH_SEMITONES.toFloat()..
                        SettingsRepository.MAX_PITCH_SEMITONES.toFloat(),
                    steps = (SettingsRepository.MAX_PITCH_SEMITONES -
                        SettingsRepository.MIN_PITCH_SEMITONES - 1),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    pitchPresets.forEach { preset ->
                        PresetChip(
                            text = signedSemitones(preset),
                            selected = pitchSemitones == preset,
                            onClick = { onPitchChange(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
        dismissButton = {
            TextButton(onClick = {
                onSpeedChange(1.0f)
                onPitchChange(0)
            }) { Text("重置") }
        },
    )
}

/**
 * 预设档位胶囊：单行不折行，水平内边距收紧，避免 5 档等宽平分时在系统字体偏宽的机型（如 vivo）上把「+6」拆成两行。
 */
@Composable
private fun PresetChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = FilterChipDefaults.shape
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = FilterChipDefaults.Height)
            .clip(shape)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .border(
                border = FilterChipDefaults.filterChipBorder(enabled = true, selected = selected),
                shape = shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}
