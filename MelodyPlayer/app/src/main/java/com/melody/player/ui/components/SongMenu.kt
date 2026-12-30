package com.melody.player.ui.components

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import com.melody.player.ui.i18n.Text
import com.melody.player.ui.i18n.AppLanguage
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.melody.player.data.model.Track
import com.melody.player.ui.LocalFavoriteIds
import com.melody.player.ui.LocalPlayerActions
import com.melody.player.ui.LocalSongMenuActions
import com.melody.player.ui.LocalToggleFavorite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 歌曲「更多」菜单（下拉菜单 + 相关对话框/系统交互）。
 *
 * 调用方负责提供菜单锚点（通常是包住「更多」按钮的 Box）并维护展开状态：
 * ```kotlin
 * var open by remember { mutableStateOf(false) }
 * Box {
 *     IconButton(onClick = { open = true }) { ... }
 *     SongMenu(track = track, expanded = open, onDismissRequest = { open = false })
 * }
 * ```
 * 更省事的写法是直接用 [SongMenuButton]。两者都要求处于 `AppRoot` 的
 * `CompositionLocalProvider` 之下（播放队列、收藏、歌单、导航与媒体库刷新都从 Local 读取）。
 *
 * 注意：删除用的 ActivityResult launcher 与铃声权限返回的生命周期监听都注册在本 composable
 * 顶层，**不要**挪进 DropdownMenuItem 的 onClick 或条件分支里，否则系统弹窗还没返回、
 * 调用方就离开组合会收不到结果。
 */
@Composable
fun SongMenu(
    track: Track,
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val actions = LocalPlayerActions.current
    val menuActions = LocalSongMenuActions.current
    val favoriteIds = LocalFavoriteIds.current
    val toggleFavorite = LocalToggleFavorite.current
    val isFavorite = track.id in favoriteIds
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var showAddToPlaylist by remember(track.id) { mutableStateOf(false) }
    var showDetails by remember(track.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember(track.id) { mutableStateOf(false) }
    // 去系统设置页授权「修改系统设置」后，回到前台自动继续设为铃声
    var pendingRingtone by remember(track.id) { mutableStateOf(false) }

    fun toast(message: String) {
        Toast.makeText(context, AppLanguage.translate(message), Toast.LENGTH_SHORT).show()
    }

    fun onDeletedFromDevice() {
        toast("已从设备删除")
        menuActions.refreshLibrary()
    }

    // Android 11+ 的系统删除确认 / Android 10 的可恢复权限异常都通过它返回结果
    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onDeletedFromDevice()
        }
    }

    /** 发起删除：Android 11+ 交给系统弹确认框；旧系统直接 contentResolver.delete。 */
    fun requestDelete() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, listOf(track.uri))
            }.getOrNull()
            val launched = pendingIntent != null && runCatching {
                deleteLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                )
            }.isSuccess
            if (!launched) toast("无法发起删除请求，请稍后重试")
        } else {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.delete(track.uri, null, null)
                    }
                }
                val rows = result.getOrNull()
                if (rows != null && rows > 0) {
                    onDeletedFromDevice()
                    return@launch
                }
                val error = result.exceptionOrNull()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    error is RecoverableSecurityException
                ) {
                    // Android 10 分区存储：系统抛出可恢复安全异常，交给系统确认后再删一次
                    val launched = runCatching {
                        deleteLauncher.launch(
                            IntentSenderRequest.Builder(
                                error.userAction.actionIntent.intentSender,
                            ).build(),
                        )
                    }.isSuccess
                    if (!launched) toast("删除失败，请稍后重试")
                } else {
                    toast(
                        if (error is SecurityException) "删除失败：没有删除权限"
                        else "删除失败，请稍后重试"
                    )
                }
            }
        }
    }

    /** 调用 RingtoneManager 把这首歌设为来电铃声；调用前应确保拥有修改系统设置权限。 */
    fun applyRingtone() {
        val result = runCatching {
            RingtoneManager.setActualDefaultRingtoneUri(
                context,
                RingtoneManager.TYPE_RINGTONE,
                track.uri,
            )
        }
        if (result.isSuccess) toast("已设为来电铃声") else toast("设置铃声失败，请稍后重试")
    }

    fun openWriteSettings(): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** 设为铃声入口：有权限直接设；没有权限先去系统授权页，回来后再继续。 */
    fun requestSetRingtone() {
        if (Settings.System.canWrite(context)) {
            pendingRingtone = false
            applyRingtone()
            return
        }
        pendingRingtone = true
        if (!openWriteSettings()) {
            pendingRingtone = false
            // 个别 ROM 没有「修改系统设置」页面，退回应用详情页让用户手动找开关
            val fallback = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val opened = runCatching { context.startActivity(fallback) }.isSuccess
            toast(
                if (opened) "请在系统设置中允许「修改系统设置」后再试"
                else "无法打开系统设置"
            )
        } else {
            toast("请允许「修改系统设置」，返回后会自动设为铃声")
        }
    }

    // 从系统授权页返回：如果之前是去申请铃声权限，且现在已授权，就直接完成设置
    DisposableEffect(lifecycleOwner, track.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingRingtone) {
                pendingRingtone = false
                if (Settings.System.canWrite(context)) {
                    applyRingtone()
                } else {
                    toast("未获得「修改系统设置」权限，无法设为铃声")
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    /** 分享音频文件本身：content:// Uri + 读权限授予，由系统选择目标应用。 */
    fun shareAudioFile() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            putExtra(Intent.EXTRA_STREAM, track.uri)
            // 带上 ClipData 与读权限，Chooser 会把授权一并转发给目标应用
            clipData = ClipData.newUri(context.contentResolver, track.title, track.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (!startChooser(context, intent, "分享歌曲文件")) {
            toast("没有可用的分享应用")
        }
    }

    /** 分享文字信息：「正在听：歌名 - 歌手」。 */
    fun shareSongInfo() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                AppLanguage.translate(SongMenuLogic.shareText(track.title, track.artist)),
            )
            putExtra(Intent.EXTRA_SUBJECT, track.title)
        }
        if (!startChooser(context, intent, "分享歌曲信息")) {
            toast("没有可用的分享应用")
        }
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        SongMenuItem(
            text = "下一首播放",
            icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
        ) {
            onDismissRequest()
            actions.playNext(track)
        }
        SongMenuItem(
            text = "加入播放队列",
            icon = Icons.Rounded.AddToQueue,
        ) {
            onDismissRequest()
            actions.addToQueue(track)
        }

        MenuDivider()

        SongMenuItem(
            text = "添加到歌单…",
            icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
        ) {
            onDismissRequest()
            showAddToPlaylist = true
        }
        SongMenuItem(
            text = if (isFavorite) "取消收藏" else "收藏",
            icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        ) {
            onDismissRequest()
            toggleFavorite(track.id)
            toast(if (isFavorite) "已取消收藏" else "已收藏")
        }
        SongMenuItem(
            text = "歌曲详情",
            icon = Icons.Rounded.Info,
        ) {
            onDismissRequest()
            showDetails = true
        }
        if (SongMenuLogic.canOpenAlbum(track.albumId)) {
            SongMenuItem(
                text = "跳到专辑",
                icon = Icons.Rounded.Album,
            ) {
                onDismissRequest()
                menuActions.openAlbum(track.albumId)
            }
        }
        if (SongMenuLogic.canOpenArtist(track.artistId)) {
            SongMenuItem(
                text = "跳到艺术家",
                icon = Icons.Rounded.Person,
            ) {
                onDismissRequest()
                menuActions.openArtist(track.artistId)
            }
        }

        MenuDivider()

        SongMenuItem(
            text = "分享歌曲文件",
            icon = Icons.Rounded.Share,
        ) {
            onDismissRequest()
            shareAudioFile()
        }
        SongMenuItem(
            text = "分享歌曲信息",
            icon = Icons.AutoMirrored.Rounded.TextSnippet,
        ) {
            onDismissRequest()
            shareSongInfo()
        }
        SongMenuItem(
            text = "设为铃声",
            icon = Icons.Rounded.RingVolume,
        ) {
            onDismissRequest()
            requestSetRingtone()
        }

        MenuDivider()

        SongMenuItem(
            text = "从设备删除",
            icon = Icons.Rounded.DeleteOutline,
            tint = MaterialTheme.colorScheme.error,
        ) {
            onDismissRequest()
            showDeleteConfirm = true
        }
    }

    if (showDetails) {
        SongDetailsDialog(
            track = track,
            onDismiss = { showDetails = false },
        )
    }

    if (showAddToPlaylist) {
        AddToPlaylistDialog(
            track = track,
            onDismiss = { showAddToPlaylist = false },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("从设备删除") },
            text = {
                Text(
                    "确定要永久删除《${track.title}》吗？\n\n" +
                        "歌曲文件会从设备存储中移除，此操作无法撤销。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        requestDelete()
                    },
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消")
                }
            },
        )
    }
}

/**
 * 带「更多」图标按钮的 [SongMenu] 组合：图标 + 下拉菜单 + 对话框/系统交互。
 *
 * 内部自己维护展开状态，列表行（[SongRow]、歌单详情曲目行）直接调用即可。
 * 菜单/删除确认框/详情弹窗都在此处关闭后再执行动作，避免多层窗口叠在一起。
 */
@Composable
fun SongMenuButton(
    track: Track,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 32.dp,
    iconSize: Dp = 20.dp,
    contentDescription: String = "更多操作",
) {
    var expanded by remember(track.id) { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(buttonSize),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize),
            )
        }
        SongMenu(
            track = track,
            expanded = expanded,
            onDismissRequest = { expanded = false },
        )
    }
}

/** 菜单项统一样式：默认跟随菜单内容色，删除等危险操作可传入 error 色。 */
@Composable
private fun SongMenuItem(
    text: String,
    icon: ImageVector,
    tint: Color = LocalContentColor.current,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(text = text, color = tint) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 4.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

/** 拉起系统分享选择器；没有可用目标（或上下文不合法）时返回 false。 */
private fun startChooser(context: Context, target: Intent, title: String): Boolean {
    return runCatching {
        val chooser = Intent.createChooser(target, AppLanguage.translate(title))
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }.isSuccess
}

/**
 * 歌曲菜单里不依赖 Android / Compose 的纯逻辑，方便 JVM 单元测试覆盖。
 */
internal object SongMenuLogic {

    /** 分享歌曲信息时的文案：「正在听：歌名 - 歌手」；空字段给兜底文案。 */
    fun shareText(title: String, artist: String): String {
        val safeTitle = title.trim().ifEmpty { "未知曲目" }
        val safeArtist = artist.trim().ifEmpty { "未知艺术家" }
        return "正在听：$safeTitle - $safeArtist"
    }

    /**
     * 是否允许「跳到专辑」。只有媒体库里真实存在的正数 albumId 才可跳转；
     * 0 表示缺失，负数可能是 [com.melody.player.data.MediaLibraryRepository] 为无标签曲目合成的 id。
     */
    fun canOpenAlbum(albumId: Long): Boolean = albumId > 0L

    /** 是否允许「跳到艺术家」。判定规则同 [canOpenAlbum]。 */
    fun canOpenArtist(artistId: Long): Boolean = artistId > 0L
}
