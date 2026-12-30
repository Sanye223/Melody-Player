package com.melody.player.ui.components

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.melody.player.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melody.player.data.TrackInfo
import com.melody.player.data.TrackInfoStore
import com.melody.player.data.model.Track
import com.melody.player.util.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 歌曲详情弹窗里展示的文件 / 音频信息。
 *
 * 以 [Track] 自身字段为基础（首帧立即可用），再由 [mergedWith] 填入 MediaStore、
 * 文件系统与 [TrackInfo] 异步读到的信息；拿不到的字段保持 null，界面显示「—」。
 */
data class SongDetails(
    val fileName: String? = null,
    val path: String? = null,
    val sizeBytes: Long? = null,
    val format: String? = null,
    val durationMs: Long = 0L,
    val bitrateKbps: Int? = null,
    val bitrateEstimated: Boolean = false,
    val sampleRateHz: Int? = null,
    val bitDepth: Int? = null,
    val channels: Int? = null,
    val mimeType: String? = null,
    val dateModified: Long? = null,
    val dateAdded: Long? = null,
    val trackNumber: Int = 0,
    val year: Int = 0,
) {
    /**
     * 合并异步读到的信息：MediaStore 元数据 > 文件系统 > 基础字段；
     * 音频参数优先用 [TrackInfoStore] 的解析结果，解析失败时保留原有信息（如按后缀猜出的格式）。
     */
    internal fun mergedWith(
        media: SongMediaMeta? = null,
        file: SongFileMeta? = null,
        info: TrackInfo? = null,
    ): SongDetails = copy(
        fileName = media?.displayName ?: file?.name ?: fileName,
        sizeBytes = media?.sizeBytes ?: file?.sizeBytes ?: sizeBytes,
        format = info?.format ?: format,
        bitrateKbps = info?.bitrateKbps ?: bitrateKbps,
        bitrateEstimated = info?.bitrateEstimated ?: bitrateEstimated,
        sampleRateHz = info?.sampleRateHz ?: sampleRateHz,
        bitDepth = info?.bitDepth ?: bitDepth,
        channels = info?.channels ?: channels,
        mimeType = media?.mimeType ?: mimeType,
        dateModified = media?.dateModifiedMs ?: file?.lastModifiedMs ?: dateModified,
    )

    companion object {
        /** 只用 [Track] 自身字段构造基础详情，不访问磁盘 / MediaStore，可安全用于首帧。 */
        fun fromTrack(track: Track): SongDetails = SongDetails(
            fileName = SongDetailsLogic.fileNameFromPath(track.path),
            path = track.path?.takeIf { it.isNotBlank() },
            format = TrackInfoStore.formatFromPath(track.path),
            durationMs = track.durationMs,
            dateAdded = track.dateAdded.takeIf { it > 0L },
            trackNumber = track.trackNumber,
            year = track.year,
        )
    }
}

/** MediaStore 对单首曲目补充的元数据（任一字段可能缺失）。 */
internal data class SongMediaMeta(
    val displayName: String? = null,
    val sizeBytes: Long? = null,
    val dateModifiedMs: Long? = null,
    val mimeType: String? = null,
)

/** 文件系统（File API）补充的元数据；MediaStore 读不到时兜底。 */
internal data class SongFileMeta(
    val name: String? = null,
    val sizeBytes: Long? = null,
    val lastModifiedMs: Long? = null,
)

/**
 * 歌曲详情弹窗：展示歌名 / 艺术家 / 专辑、文件信息（文件名、路径、大小、格式、修改时间等）
 * 与音频参数（时长、码率、采样率、位深、声道）。
 *
 * 打开时先用 [Track] 字段渲染，同时在 IO 线程查询 MediaStore、文件系统，并复用
 * [TrackInfoStore] 解析容器头；任何一项失败都只是该行显示「—」，不会影响弹窗展示。
 * 内容可滚动，并支持长按选择复制文本。
 */
@Composable
fun SongDetailsDialog(
    track: Track,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var details by remember(track.id) { mutableStateOf(SongDetails.fromTrack(track)) }
    var loading by remember(track.id) { mutableStateOf(true) }

    LaunchedEffect(track) {
        loading = true
        details = loadSongDetails(context, track)
        loading = false
    }

    val pending = if (loading) "读取中…" else "—"
    val audioUnavailable = !loading &&
        details.bitrateKbps == null &&
        details.sampleRateHz == null &&
        details.bitDepth == null &&
        details.channels == null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AlbumArt(
                        albumId = track.albumId,
                        modifier = Modifier.size(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "歌曲详情",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            DetailSection(
                                title = "基本信息",
                                rows = buildList {
                                    add("歌名" to track.title)
                                    add("艺术家" to track.artist)
                                    add("专辑" to track.album)
                                    if (track.trackNumber > 0) add("曲目号" to "第 ${track.trackNumber} 首")
                                    if (track.year > 0) add("年份" to "${track.year} 年")
                                },
                            )
                            DetailSection(
                                title = "文件信息",
                                rows = listOf(
                                    "文件名" to (details.fileName ?: pending),
                                    "路径" to (details.path ?: pending),
                                    "大小" to (
                                        details.sizeBytes?.let { SongDetailsLogic.formatFileSize(it) } ?: pending
                                        ),
                                    "格式" to (details.format ?: pending),
                                    "修改时间" to (
                                        details.dateModified?.let {
                                            SongDetailsLogic.formatDateTime(it)
                                        } ?: pending
                                        ),
                                    "添加时间" to (
                                        details.dateAdded?.let {
                                            SongDetailsLogic.formatDateTime(it)
                                        } ?: pending
                                        ),
                                    "MIME 类型" to (details.mimeType ?: pending),
                                ),
                            )
                            DetailSection(
                                title = "音频参数",
                                rows = listOf(
                                    "时长" to (
                                        if (details.durationMs > 0L) {
                                            formatDuration(details.durationMs)
                                        } else {
                                            pending
                                        }
                                        ),
                                    "码率" to (
                                        SongDetailsLogic.formatBitrate(
                                            details.bitrateKbps,
                                            details.bitrateEstimated,
                                        ) ?: pending
                                        ),
                                    "采样率" to (
                                        details.sampleRateHz?.let { TrackInfo.formatSampleRate(it) } ?: pending
                                        ),
                                    "位深" to (
                                        details.bitDepth?.takeIf { it in 1..64 }?.let { "$it-bit" } ?: pending
                                        ),
                                    "声道" to (SongDetailsLogic.formatChannels(details.channels) ?: pending),
                                ),
                            )
                        }
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = when {
                            loading -> "正在读取音频参数…"
                            audioUnavailable -> "部分音频参数无法读取"
                            else -> "信息读取自系统媒体库与音频文件"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismiss) {
                        Text("关闭")
                    }
                }
            }
        }
    }
}

/** 一个信息分组：小标题 + 若干「标签：值」行（值可换行）。 */
@Composable
private fun DetailSection(
    title: String,
    rows: List<Pair<String, String>>,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        rows.forEach { (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(72.dp),
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 异步读取歌曲详情：MediaStore 元数据 + 文件系统元数据 + [TrackInfoStore] 音频参数。
 * 每一步都单独兜底，任何失败都退化为「对应字段为空」，不会抛到 Compose 层。
 */
private suspend fun loadSongDetails(context: Context, track: Track): SongDetails {
    val base = SongDetails.fromTrack(track)
    val media = withContext(Dispatchers.IO) {
        runCatching { queryMediaMeta(context, track) }.getOrNull()
    }
    val file = withContext(Dispatchers.IO) {
        runCatching { readFileMeta(track.path) }.getOrNull()
    }
    // 同一首歌可能正在被播放页解析（inFlight 时返回 null）：稍等重试一次，
    // 避免详情弹窗在并发解析时误显示「无法读取音频参数」
    val info = runCatching {
        TrackInfoStore.info(context, track.id, track.path, track.durationMs)
    }.getOrNull() ?: runCatching {
        delay(200)
        TrackInfoStore.info(context, track.id, track.path, track.durationMs)
    }.getOrNull()
    return base.mergedWith(media = media, file = file, info = info)
}

/**
 * 按单曲 content:// Uri 查询 MediaStore 补充元数据。
 * 只查询各版本都稳定存在的列；DISPLAY_NAME 在 Android 10 起才提供。
 */
private fun queryMediaMeta(context: Context, track: Track): SongMediaMeta? {
    val projection = mutableListOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.SIZE,
        MediaStore.Audio.Media.DATE_MODIFIED,
        MediaStore.Audio.Media.MIME_TYPE,
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        projection += MediaStore.MediaColumns.DISPLAY_NAME
    }
    context.contentResolver.query(
        track.uri,
        projection.toTypedArray(),
        null,
        null,
        null,
    )?.use { cursor ->
        if (!cursor.moveToFirst()) return null

        fun longOrNull(column: String): Long? {
            val index = cursor.getColumnIndex(column)
            if (index < 0 || cursor.isNull(index)) return null
            return cursor.getLong(index)
        }

        fun stringOrNull(column: String): String? {
            val index = cursor.getColumnIndex(column)
            if (index < 0 || cursor.isNull(index)) return null
            return cursor.getString(index)?.takeIf { it.isNotBlank() }
        }

        val displayName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            stringOrNull(MediaStore.MediaColumns.DISPLAY_NAME)
        } else {
            null
        }
        val modifiedSeconds = longOrNull(MediaStore.Audio.Media.DATE_MODIFIED)?.takeIf { it > 0L }
        return SongMediaMeta(
            displayName = displayName,
            sizeBytes = longOrNull(MediaStore.Audio.Media.SIZE)?.takeIf { it > 0L },
            dateModifiedMs = modifiedSeconds?.let { it * 1000L },
            mimeType = stringOrNull(MediaStore.Audio.Media.MIME_TYPE),
        )
    }
    return null
}

/** 读取真实文件的元数据；路径不可访问 / 文件不存在时返回 null（仅作兜底）。 */
private fun readFileMeta(path: String?): SongFileMeta? {
    val clean = path?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val file = File(clean)
    return SongFileMeta(
        name = file.name.takeIf { it.isNotBlank() },
        sizeBytes = file.length().takeIf { it > 0L },
        lastModifiedMs = file.lastModified().takeIf { it > 0L },
    )
}

/**
 * 歌曲详情里不依赖 Android / Compose 的格式化与基础数据逻辑，方便 JVM 单元测试覆盖。
 */
internal object SongDetailsLogic {

    /** 从路径取文件名（同时兼容 `/` 与 `\` 分隔符）；空路径或只有目录时返回 null。 */
    fun fileNameFromPath(path: String?): String? {
        val clean = path?.trim() ?: return null
        // 以分隔符结尾的是目录而不是文件路径，取不出文件名
        if (clean.isEmpty() || clean.endsWith('/') || clean.endsWith('\\')) return null
        return clean.substringAfterLast('/').substringAfterLast('\\').takeIf { it.isNotBlank() }
    }

    /** 文件大小：800 B / 1.0 KB / 52.9 MB / 1.00 GB；非正数返回 null。 */
    fun formatFileSize(bytes: Long): String? {
        if (bytes <= 0L) return null
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L ->
                String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    /** 毫秒时间戳 → `yyyy-MM-dd HH:mm`（按给定/本地时区）；用于修改时间与添加时间。 */
    fun formatDateTime(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        // 固定 Locale.US：只输出数字，避免某些语言环境（如佛历/非拉丁数字）把年份和数字改掉
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        format.timeZone = timeZone
        return format.format(Date(millis))
    }

    /** 码率文案；由「体积 ÷ 时长」估算出来的值追加「（估算）」提示。 */
    fun formatBitrate(kbps: Int?, estimated: Boolean = false): String? {
        val value = kbps?.takeIf { it > 0 } ?: return null
        return if (estimated) "$value kb/s（估算）" else "$value kb/s"
    }

    /** 声道文案：1 → 单声道，2 → 立体声，其余 → N 声道；非正数返回 null。 */
    fun formatChannels(channels: Int?): String? = when {
        channels == null || channels <= 0 -> null
        channels == 1 -> "单声道"
        channels == 2 -> "立体声"
        else -> "$channels 声道"
    }
}
