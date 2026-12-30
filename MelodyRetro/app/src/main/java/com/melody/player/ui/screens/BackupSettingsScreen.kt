package com.melody.player.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.melody.player.BuildConfig
import com.melody.player.data.BackupData
import com.melody.player.data.BackupRepository
import com.melody.player.data.RestoreResult
import com.melody.player.ui.i18n.AppLanguage
import com.melody.player.ui.i18n.Text
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PendingBackup(
    val raw: String,
    val data: BackupData,
)

/** 备份与恢复：单个 JSON 文件通过系统文件选择器导出 / 导入。 */
@Composable
fun BackupSettingsScreen(
    onBack: () -> Unit,
    onRestored: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<PendingBackup?>(null) }

    fun toast(message: String) {
        Toast.makeText(
            context.applicationContext,
            AppLanguage.translate(message),
            Toast.LENGTH_SHORT,
        ).show()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val json = runCatching { BackupRepository.export(context, BuildConfig.VERSION_NAME) }
                .getOrNull()
            val ok = json != null && BackupRepository.writeToUri(context, uri, json)
            busy = false
            toast(if (ok) "已导出备份" else "导出备份失败")
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val raw = BackupRepository.readFromUri(context, uri)
            busy = false
            if (raw == null) {
                toast("读取备份文件失败")
                return@launch
            }
            val data = BackupRepository.decode(raw)
            if (data == null) {
                toast("备份文件格式不正确或版本不受支持")
            } else {
                pendingRestore = PendingBackup(raw, data)
            }
        }
    }

    SettingsSubScreen(title = "备份与恢复", onBack = onBack) { modifier ->
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("备份与恢复") }

            item {
                SettingsGroup {
                    BackupEntryRow(
                        icon = Icons.Rounded.Backup,
                        title = "导出备份",
                        summary = "把设置、歌单、收藏、播放历史与手动歌词保存为 JSON 文件",
                        enabled = !busy,
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                            exportLauncher.launch("melody-backup-$stamp.json")
                        },
                    )
                    BackupEntryRow(
                        icon = Icons.Rounded.SettingsBackupRestore,
                        title = "恢复备份",
                        summary = "从 JSON 备份文件恢复数据",
                        enabled = !busy,
                        onClick = { openLauncher.launch(arrayOf("*/*")) },
                    )
                }
            }

            item {
                SettingsGroup {
                    Text(
                        text = "备份包含设置、歌单、收藏、播放历史与手动导入歌词；不包含音乐文件与封面缓存。恢复后主题、语言与媒体库会自动刷新。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }

    pendingRestore?.let { pending ->
        AlertDialog(
            onDismissRequest = { if (!busy) pendingRestore = null },
            title = { Text("恢复备份？") },
            text = {
                Column {
                    Text(
                        text = "备份文件包含 ${pending.data.playlists.size} 个歌单、" +
                            "${pending.data.favorites.size} 首收藏、" +
                            "${pending.data.playStats.size} 首播放历史与 " +
                            "${pending.data.manualLyrics.size} 份手动歌词。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "设置将被备份内容覆盖。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "合并恢复会合并歌单、收藏与播放历史并去重；覆盖恢复会替换当前全部数据。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            val raw = pending.raw
                            pendingRestore = null
                            busy = true
                            scope.launch {
                                val result = BackupRepository.restore(context, raw, merge = true)
                                busy = false
                                when (result) {
                                    is RestoreResult.Success -> {
                                        onRestored()
                                        toast("恢复完成")
                                    }
                                    is RestoreResult.Failure -> toast(result.message)
                                }
                            }
                        },
                    ) { Text("合并恢复") }
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            val raw = pending.raw
                            pendingRestore = null
                            busy = true
                            scope.launch {
                                val result = BackupRepository.restore(context, raw, merge = false)
                                busy = false
                                when (result) {
                                    is RestoreResult.Success -> {
                                        onRestored()
                                        toast("恢复完成")
                                    }
                                    is RestoreResult.Failure -> toast(result.message)
                                }
                            }
                        },
                    ) { Text("覆盖恢复") }
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { pendingRestore = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun BackupEntryRow(
    icon: ImageVector,
    title: String,
    summary: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "打开$title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
