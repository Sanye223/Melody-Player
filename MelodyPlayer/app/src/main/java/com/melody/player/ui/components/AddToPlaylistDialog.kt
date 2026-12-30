package com.melody.player.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import com.melody.player.ui.i18n.Text
import com.melody.player.ui.i18n.AppLanguage
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melody.player.data.Playlist
import com.melody.player.data.PlaylistRepository
import com.melody.player.data.model.Track
import kotlinx.coroutines.launch

/**
 * 「添加到歌单」对话框：把 [track] 加入已有歌单，或新建一个歌单并加入。
 *
 * - 歌单列表通过 [PlaylistRepository.playlists] 实时读取，新建后立即出现在列表里；
 * - 点击已有歌单调用 [PlaylistRepository.addTracks]，成功后 Toast 并关闭对话框；
 * - 已在歌单中的曲目会提示而不重复添加（底层 addTracks 本身也会去重）；
 * - 新建歌单先 [PlaylistRepository.create]，再 addTracks；名称全空时不允许提交。
 */
@Composable
fun AddToPlaylistDialog(
    track: Track,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playlists by remember(context) {
        PlaylistRepository.playlists(context)
    }.collectAsStateWithLifecycle(initialValue = emptyList<Playlist>())
    var newName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun toast(message: String) {
        Toast.makeText(context, AppLanguage.translate(message), Toast.LENGTH_SHORT).show()
    }

    /** 把当前歌曲加入某个已有歌单。 */
    fun addToExisting(playlist: Playlist) {
        if (busy) return
        if (track.id in playlist.trackIds) {
            toast("「${playlist.name}」里已经有这首歌了")
            onDismiss()
            return
        }
        busy = true
        scope.launch {
            val added = runCatching {
                PlaylistRepository.addTracks(context, playlist.id, listOf(track.id))
            }.getOrDefault(false)
            busy = false
            if (added) {
                toast("已添加到「${playlist.name}」")
                onDismiss()
            } else {
                toast("添加失败，请稍后重试")
            }
        }
    }

    /** 新建歌单并把当前歌曲加进去。 */
    fun createAndAdd() {
        if (busy) return
        val name = newName.trim()
        if (name.isEmpty()) {
            toast("请输入歌单名称")
            return
        }
        busy = true
        scope.launch {
            // 先新建歌单，再往新歌单里加歌；两步都失败/异常时给出可读提示
            val outcome = runCatching {
                val created = PlaylistRepository.create(context, name)
                if (created == null) {
                    null to false
                } else {
                    created to PlaylistRepository.addTracks(context, created.id, listOf(track.id))
                }
            }.getOrNull()
            busy = false
            val created = outcome?.first
            when {
                created == null || outcome == null -> toast("新建歌单失败，请稍后重试")
                outcome.second -> {
                    toast("已新建歌单「${created.name}」并添加")
                    onDismiss()
                }
                else -> toast("歌单「${created.name}」已创建，但歌曲添加失败")
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "添加到歌单",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "把《${track.title}》加入歌单",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss, enabled = !busy) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                }

                if (playlists.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "还没有歌单",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "在下方输入名称，新建一个歌单并加入这首歌。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 300.dp)
                            .padding(top = 6.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        items(playlists, key = { it.id }) { playlist ->
                            PlaylistOptionRow(
                                playlist = playlist,
                                containsTrack = track.id in playlist.trackIds,
                                enabled = !busy,
                                onClick = { addToExisting(playlist) },
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newName,
                        // 歌单名保持单行：粘贴进来的换行替换成空格
                        onValueChange = { newName = it.replace('\n', ' ').replace('\r', ' ') },
                        placeholder = { Text("新建歌单名称") },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { createAndAdd() },
                        enabled = !busy && newName.isNotBlank(),
                    ) {
                        Text("新建并加入")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss, enabled = !busy) {
                        Text("取消")
                    }
                }
            }
        }
    }
}

/** 歌单列表单行：图标 + 名称 + 曲目数（已包含时给出「已在歌单中」提示）。 */
@Composable
private fun PlaylistOptionRow(
    playlist: Playlist,
    containsTrack: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (containsTrack) {
                    "已在歌单中 · ${playlist.trackIds.size} 首"
                } else {
                    "${playlist.trackIds.size} 首"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = if (containsTrack) Icons.Rounded.Check else Icons.Rounded.Add,
            contentDescription = if (containsTrack) "已添加" else "添加到这个歌单",
            tint = if (containsTrack) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp),
        )
    }
}
