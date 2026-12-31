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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melody.player.data.AppSettings
import com.melody.player.ui.components.EqualizerBandSliders
import com.melody.player.ui.components.EqualizerPresetPickerDialog
import com.melody.player.ui.components.EqualizerPresetRow
import com.melody.player.ui.components.PlaybackSpeedDialog
import com.melody.player.ui.i18n.Text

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

                    EqualizerPresetRow(preset = settings.equalizerPreset) {
                        showPresetPicker = true
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    EqualizerBandSliders(
                        preset = settings.equalizerPreset,
                        bandLevels = settings.equalizerBandLevels,
                        onPresetChange = onEqualizerPreset,
                        onBandsChange = onEqualizerBands,
                    )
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
        EqualizerPresetPickerDialog(
            selectedPreset = settings.equalizerPreset,
            onSelect = { presetId ->
                onEqualizerPreset(presetId)
                showPresetPicker = false
            },
            onDismiss = { showPresetPicker = false },
        )
    }
}
