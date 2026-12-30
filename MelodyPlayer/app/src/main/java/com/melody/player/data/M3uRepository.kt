package com.melody.player.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.melody.player.data.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

sealed interface M3uImportResult {
    data class Success(
        val playlist: Playlist,
        val importedCount: Int,
        val skippedCount: Int,
    ) : M3uImportResult

    data class Failure(val message: String) : M3uImportResult
}

/** M3U 歌单文件的系统文件选择器读写（SAF），不申请存储权限。 */
object M3uRepository {

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        tracks: List<Track>,
    ): M3uImportResult = withContext(Dispatchers.IO) {
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                readLimited(input, M3uCodec.MAX_BYTES)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }
        if (bytes == null) {
            return@withContext M3uImportResult.Failure(
                "无法读取所选 M3U 文件（文件可能已不可访问或超过 2 MB）",
            )
        }
        if (bytes.isEmpty()) {
            return@withContext M3uImportResult.Failure("M3U 文件是空的")
        }
        val text = M3uCodec.decodeBytes(bytes)
            ?: return@withContext M3uImportResult.Failure(
                "无法识别 M3U 文件编码，请使用 UTF-8 或 GB18030 编码的文件",
            )
        val parsed = M3uCodec.parse(text)
        if (parsed.entries.isEmpty()) {
            return@withContext M3uImportResult.Failure("M3U 文件里没有歌曲")
        }
        val match = M3uCodec.match(parsed, tracks)
        if (match.trackIds.isEmpty()) {
            return@withContext M3uImportResult.Failure(
                "没有找到匹配的本地歌曲（跳过 ${match.skippedCount} 首）",
            )
        }
        val fallbackName = displayName(context, uri)
            ?.removeSuffix(".m3u8")
            ?.removeSuffix(".M3U8")
            ?.removeSuffix(".m3u")
            ?.removeSuffix(".M3U")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "导入的歌单"
        val playlist = PlaylistRepository.createWithTracks(
            context = context,
            rawName = parsed.name ?: fallbackName,
            trackIds = match.trackIds,
        ) ?: return@withContext M3uImportResult.Failure("保存歌单失败")
        M3uImportResult.Success(
            playlist = playlist,
            importedCount = match.matchedCount,
            skippedCount = match.skippedCount,
        )
    }

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        playlistName: String,
        tracks: List<Track>,
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val content = M3uCodec.encode(playlistName, tracks)
            context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.flush()
            } ?: return@withContext false
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            false
        }
    }

    private fun displayName(context: Context, uri: Uri): String? {
        val fromProvider = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
