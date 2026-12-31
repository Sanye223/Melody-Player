package com.melody.player.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Speed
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
import com.melody.player.data.AppSettings
import com.melody.player.data.SettingsRepository
import com.melody.player.playback.EqualizerPresets
import com.melody.player.ui.components.PlaybackSpeedDialog
import com.melody.player.ui.i18n.Text
import kotlin.math.roundToInt

/** 播放设置：上次播放续播、播放速度与音调、系统 5 段均衡器。 */
@Composable
fun PlaybackSettingsScreen(
    settings: AppSettings,
    onResumePlayback: (Boolean) -> Unit,
    onPlaybackSpeed: (Float) -> Unit,
    onPlaybackPitchSemitones: (Int) -> Unit,
    onEqualizerEnabled: (Boolean) -> Unit,
    onEqualizerPreset: (String) -> Unit,
    onEqualizerBands: (List<Int>) -> Unit,
    onBack: () -> Unit,
) {
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showPresetPicker by remember { mutableStateOf(false) }
    val effectiveBands = remember(settings.equalizerPreset, settings.equalizerBandLevels) {
        EqualizerPresets.levelsFor(settings.equalizerPreset, settings.equalizerBandLevels)
    }

    SettingsSubScreen(title = "播放", onBack = onBack) { modifier ->
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("上次播放") }

            item {
                SettingsGroup {
                    SwitchRow(
                        icon = Icons.Rounded.Restore,
                        title = "记住上次播放",
                        summary = "重新打开 App 时恢复上次的歌曲、播放队列与进度，不会自动播放",
                        checked = settings.resumePlayback,
                        onCheckedChange = onResumePlayback,
                    )
                }
            }

            item { SectionTitle("播放速度与音调") }

            item {
                SettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSpeedDialog = true }
                            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("播放速度与音调", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "播放速度 ${formatPlaybackSpeed(settings.playbackSpeed)} · " +
                                    "音调 ${signedSemitones(settings.playbackPitchSemitones)} 半音",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "打开播放速度与音调",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SectionTitle("均衡器") }

            item {
                SettingsGroup {
                    SwitchRow(
                        icon = Icons.Rounded.Equalizer,
                        title = "均衡器",
                        summary = "系统 5 段均衡器，部分机型或蓝牙可能不支持",
                        checked = settings.equalizerEnabled,
                        onCheckedChange = onEqualizerEnabled,
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPresetPicker = true }
                            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "均衡器预设",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = equalizerPresetLabel(settings.equalizerPreset),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "打开均衡器预设",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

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
                                    onEqualizerBands(updated)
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
                                onEqualizerPreset(EqualizerPresets.PRESET_FLAT)
                                onEqualizerBands(List(SettingsRepository.EQUALIZER_BAND_COUNT) { 0 })
                            }) { Text("重置均衡器") }
                        }
                    }
                }
            }
        }
    }

    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            speed = settings.playbackSpeed,
            pitchSemitones = settings.playbackPitchSemitones,
            onSpeedChange = onPlaybackSpeed,
            onPitchChange = onPlaybackPitchSemitones,
            onDismiss = { showSpeedDialog = false },
        )
    }

    if (showPresetPicker) {
        AlertDialog(
            onDismissRequest = { showPresetPicker = false },
            title = { Text("均衡器预设") },
            text = {
                Column {
                    EqualizerPresets.presetIds().forEach { presetId ->
                        val selected = settings.equalizerPreset == presetId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        onEqualizerPreset(presetId)
                                        showPresetPicker = false
                                    },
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
                TextButton(onClick = { showPresetPicker = false }) { Text("关闭") }
            },
        )
    }
}

private fun equalizerPresetLabel(presetId: String): String = when (presetId) {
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
