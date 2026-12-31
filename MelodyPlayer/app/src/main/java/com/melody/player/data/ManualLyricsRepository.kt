package com.melody.player.data

import android.content.Context
import android.net.Uri
import com.melody.player.data.model.Lyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** 手动导入歌词的结果：成功时带回解析好的 [Lyrics]，失败时带可直接展示给用户的错误文案。 */
sealed interface ManualLyricsImportResult {
    data class Success(val lyrics: Lyrics) : ManualLyricsImportResult
    data class Failure(val message: String) : ManualLyricsImportResult
}

/**
 * 用户手动导入的歌词仓库。
 *
 * 导入时把系统文件选择器选中的内容**原样**复制到 `filesDir/manual_lyrics/<trackId>.lrc`，
 * 同一首歌再次导入直接覆盖。歌词文件按曲目 id 存放，不和在线缓存（cacheDir）混在一起，
 * 清缓存不会误删用户导入的歌词；卸载应用时随应用数据一起清理。
 *
 * 解码规则与本地同名歌词一致：先按 UTF-8 严格解码，失败再回退 GB18030（覆盖中文歌词常见的
 * GBK/GB2312 文本），去掉开头的 BOM。空文件、乱码/二进制内容、解析不出任何歌词行的文件都拒绝，
 * 不会写坏已有歌词或产生一个“来源是手动但内容为空”的假结果。
 *
 * [decodeLrcBytes] / [validateImportBytes] 是不依赖 Android Context 的纯逻辑，单元测试直接覆盖；
 * 其余读写文件的方法都切到 IO 调度器并在内部吞掉 IO 异常（转为可读错误或 null）。
 */
object ManualLyricsRepository {

    /** 手动歌词目录名（位于 `context.filesDir` 下）。 */
    const val DIR_NAME = "manual_lyrics"

    /** 手动歌词来源标记：文件选择器导入。 */
    const val ORIGIN_IMPORT = "import"

    /** 手动歌词来源标记：歌词搜索弹层里手动选择。 */
    const val ORIGIN_SELECTED = "selected"

    /** 单个歌词文件的大小上限，防止误选大文件把内存撑爆。 */
    const val MAX_LRC_BYTES = 2 * 1024 * 1024

    private const val MSG_EMPTY = "文件是空的，没有可导入的歌词"
    private const val MSG_TOO_LARGE = "歌词文件太大（超过 2 MB），无法导入"
    private const val MSG_ENCODING = "无法识别文件编码，请使用 UTF-8 或 GB18030 编码的歌词文件"
    private const val MSG_BINARY = "文件看起来不是文本歌词，请选择有效的 .lrc/.ttml/.yrc/.qrc/.krc 歌词文件"
    private const val MSG_UNPARSEABLE = "没有解析出歌词内容，请确认是有效的 .lrc/.ttml/.yrc/.qrc/.krc 歌词文件"

    // ------------------------------------------------------------------ 路径与存在判断

    /** 某首歌的手动歌词文件：`filesDir/manual_lyrics/<trackId>.lrc`。 */
    fun fileFor(context: Context, trackId: Long): File =
        File(File(context.filesDir, DIR_NAME), "$trackId.lrc")

    private fun originFileFor(context: Context, trackId: Long): File =
        File(File(context.filesDir, DIR_NAME), "$trackId.origin")

    /** 读取手动歌词的来源标记；旧文件 / 缺失 / 损坏时按导入处理。 */
    suspend fun readOrigin(context: Context, trackId: Long): String = withContext(Dispatchers.IO) {
        runCatching {
            val file = originFileFor(context, trackId)
            if (file.isFile) file.readText().trim() else null
        }.getOrNull()?.takeIf { it == ORIGIN_SELECTED || it == ORIGIN_IMPORT } ?: ORIGIN_IMPORT
    }

    private fun writeOrigin(context: Context, trackId: Long, origin: String): Throwable? {
        return try {
            val file = originFileFor(context, trackId)
            file.parentFile?.mkdirs()
            file.writeText(origin)
            null
        } catch (throwable: Throwable) {
            throwable
        }
    }

    /** 这首歌是否已有手动导入的歌词文件（只判断存在，不解析内容）。 */
    fun exists(context: Context, trackId: Long): Boolean = fileFor(context, trackId).isFile

    // ------------------------------------------------------------------ 纯逻辑：解码与校验

    /**
     * 解码歌词字节：UTF-8 严格解码（非法字节直接失败）→ 回退 GB18030 → 去 BOM。
     *
     * 返回的文本可能为空白，是否可导入由 [validateImportBytes] 判断；
     * 只有两种编码都解码失败（或输入为空）时才返回 null。
     * 不依赖 Android，可在 JVM 单元测试里直接调用。
     */
    fun decodeLrcBytes(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        val utf8 = runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        }.getOrNull()
        val fallback = if (utf8 == null) {
            runCatching { String(bytes, Charset.forName("GB18030")) }.getOrNull()
        } else {
            null
        }
        val text = utf8 ?: fallback ?: return null
        return text.removePrefix("\uFEFF")
    }

    /**
     * 校验并解析“待导入的字节”，不触碰文件系统也不依赖 Android Context。
     *
     * 顺序：空文件 → 过大 → 编码无法识别 → 空白 → 二进制/乱码 → LRC 解析不出内容。
     * 返回 [ManualLyricsImportResult.Success] 时 [ManualLyricsImportResult.Success.lyrics] 已解析完成。
     */
    fun validateImportBytes(bytes: ByteArray): ManualLyricsImportResult {
        if (bytes.isEmpty()) return ManualLyricsImportResult.Failure(MSG_EMPTY)
        if (bytes.size > MAX_LRC_BYTES) return ManualLyricsImportResult.Failure(MSG_TOO_LARGE)

        val decoded = decodeLrcBytes(bytes)
            ?: return ManualLyricsImportResult.Failure(MSG_ENCODING)
        val text = decoded.trim()
        if (text.isEmpty()) return ManualLyricsImportResult.Failure(MSG_EMPTY)
        if (looksBinary(text)) return ManualLyricsImportResult.Failure(MSG_BINARY)

        val lyrics = LyricRepository.parseAny(text)
            ?: return ManualLyricsImportResult.Failure(MSG_UNPARSEABLE)
        return ManualLyricsImportResult.Success(lyrics)
    }

    /**
     * 粗略判断文本是否像乱码/二进制：出现 NUL，或控制字符 / 替换符占比过高。
     * 正常 LRC（含中文、英文、时间标签）不会触发。
     */
    private fun looksBinary(text: String): Boolean {
        if (text.isEmpty()) return false
        var control = 0
        var replacement = 0
        for (ch in text) {
            when {
                ch == '\u0000' -> return true
                ch == '\t' || ch == '\n' || ch == '\r' -> Unit
                ch.code < 0x20 || ch.code == 0x7F -> control++
                ch == '\uFFFD' -> replacement++
            }
        }
        return control * 50 > text.length || replacement * 50 > text.length
    }

    // ------------------------------------------------------------------ 读取

    /**
     * 读取某首歌的手动歌词文本；不存在、读失败或内容无效时返回 null（调用方回退到正常加载链）。
     * 不抛异常（IO 错误转为 null）。
     */
    suspend fun readText(context: Context, trackId: Long): String? = withContext(Dispatchers.IO) {
        readStoredText(context, trackId)
    }

    /**
     * 读取并解析某首歌的手动歌词；不存在、损坏或解析失败时返回 null（调用方回退到正常加载链）。
     */
    suspend fun readLyrics(context: Context, trackId: Long): Lyrics? = withContext(Dispatchers.IO) {
        val text = readStoredText(context, trackId) ?: return@withContext null
        runCatching { LyricRepository.parseAny(text) }.getOrNull()
    }

    private fun readStoredText(context: Context, trackId: Long): String? {
        return try {
            val file = fileFor(context, trackId)
            if (!file.isFile || !file.canRead()) return null
            val bytes = file.readBytes()
            if (bytes.isEmpty() || bytes.size > MAX_LRC_BYTES) return null
            val decoded = decodeLrcBytes(bytes) ?: return null
            val text = decoded.trim()
            if (text.isEmpty() || looksBinary(text)) return null
            text
        } catch (throwable: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------ 导入

    /**
     * 从系统文件选择器返回的 [Uri] 导入歌词到 `filesDir/manual_lyrics/<trackId>.lrc`。
     *
     * 任何错误（打不开、超过 2 MB、空文件、编码/内容无效、写盘失败）都转成
     * [ManualLyricsImportResult.Failure] 并带可读中文原因；取消协程时正常抛出取消异常。
     */
    suspend fun importFromUri(
        context: Context,
        trackId: Long,
        uri: Uri,
    ): ManualLyricsImportResult = withContext(Dispatchers.IO) {
        val bytes: ByteArray? = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                readLimited(input, MAX_LRC_BYTES)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Exception) {
            null
        }
        if (bytes == null) {
            return@withContext ManualLyricsImportResult.Failure(
                "无法读取所选文件（文件可能已不可访问或超过 2 MB），请重新选择",
            )
        }
        importBytes(context, trackId, bytes)
    }

    /**
     * 把已经读入内存的歌词字节校验后写入 `filesDir/manual_lyrics/<trackId>.lrc`（重导入覆盖）。
     * 先校验再落盘，失败的导入不会破坏已有歌词文件。
     */
    suspend fun importBytes(
        context: Context,
        trackId: Long,
        bytes: ByteArray,
    ): ManualLyricsImportResult = withContext(Dispatchers.IO) {
        when (val validated = validateImportBytes(bytes)) {
            is ManualLyricsImportResult.Failure -> validated
            is ManualLyricsImportResult.Success -> {
                val failure = runCatching {
                    writeAtomically(fileFor(context, trackId), bytes)
                }.getOrElse { it }
                if (failure == null) {
                    writeOrigin(context, trackId, ORIGIN_IMPORT)
                    validated
                } else {
                    ManualLyricsImportResult.Failure(
                        "保存歌词失败：${failure.message ?: failure.javaClass.simpleName}",
                    )
                }
            }
        }
    }

    /**
     * 把歌词搜索弹层里选中的歌词文本按曲目保存为手动覆盖（与文件导入共用存储，
     * 备份会自动包含；来源标记为 [ORIGIN_SELECTED]，来源行显示“手动选择的歌词”）。
     */
    suspend fun saveSelectedText(
        context: Context,
        trackId: Long,
        text: String,
    ): ManualLyricsImportResult = withContext(Dispatchers.IO) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        when (val validated = validateImportBytes(bytes)) {
            is ManualLyricsImportResult.Failure -> validated
            is ManualLyricsImportResult.Success -> {
                val failure = runCatching {
                    writeAtomically(fileFor(context, trackId), bytes)
                }.getOrElse { it }
                if (failure == null) {
                    writeOrigin(context, trackId, ORIGIN_SELECTED)
                    validated
                } else {
                    ManualLyricsImportResult.Failure(
                        "保存歌词失败：${failure.message ?: failure.javaClass.simpleName}",
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------ 删除

    /**
     * 删除某首歌的手动歌词文件。文件本来就不存在也算成功（幂等）；
     * 只有真正删除失败（例如 IO 异常或删不掉）才返回 false。
     */
    suspend fun delete(context: Context, trackId: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = fileFor(context, trackId)
            val existed = file.exists()
            runCatching { originFileFor(context, trackId).delete() }
            if (!existed) return@withContext true
            file.delete() || !file.exists()
        } catch (throwable: Exception) {
            false
        }
    }

    // ------------------------------------------------------------------ 备份与恢复

    /** 备份用：读取全部有效的手动歌词（曲目 id → 原始 LRC 文本）。 */
    suspend fun exportAll(context: Context): Map<Long, String> = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.isDirectory) return@withContext emptyMap()
        val out = LinkedHashMap<Long, String>()
        dir.listFiles()?.forEach { file ->
            if (!file.isFile || !file.name.endsWith(".lrc")) return@forEach
            val trackId = file.name.removeSuffix(".lrc").toLongOrNull() ?: return@forEach
            if (trackId <= 0L) return@forEach
            readStoredText(context, trackId)?.let { out[trackId] = it }
        }
        out
    }

    /**
     * 备份恢复用：用 [lyrics] 整体替换手动歌词目录。
     * 会清理目录里备份中不存在的旧歌词；单条内容无效时跳过该条。返回成功写入的条数。
     */
    suspend fun restoreAll(context: Context, lyrics: Map<Long, String>): Int = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) return@withContext 0
        var written = 0
        val validIds = HashSet<Long>()
        lyrics.forEach { (trackId, text) ->
            if (trackId <= 0L || text.isBlank()) return@forEach
            val bytes = text.toByteArray(Charsets.UTF_8)
            when (validateImportBytes(bytes)) {
                is ManualLyricsImportResult.Failure -> return@forEach
                is ManualLyricsImportResult.Success -> {
                    val failure = runCatching {
                        writeAtomically(fileFor(context, trackId), bytes)
                    }.getOrElse { it }
                    if (failure == null) {
                        writeOrigin(context, trackId, ORIGIN_IMPORT)
                        written++
                        validIds.add(trackId)
                    }
                }
            }
        }
        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val trackId = when {
                file.name.endsWith(".lrc") -> file.name.removeSuffix(".lrc").toLongOrNull()
                file.name.endsWith(".origin") -> file.name.removeSuffix(".origin").toLongOrNull()
                else -> null
            }
            if (trackId == null || trackId !in validIds) runCatching { file.delete() }
        }
        written
    }

    // ------------------------------------------------------------------ 内部工具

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

    /**
     * 先写同目录临时文件再重命名，尽量避免写到一半留下半截歌词；
     * 平台不允许 rename 覆盖时退回直接覆盖写。返回 null 表示成功，否则返回异常。
     */
    private fun writeAtomically(target: File, bytes: ByteArray): Throwable? {
        val dir = target.parentFile
            ?: return IllegalStateException("歌词目录不可用")
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) {
            return IllegalStateException("无法创建歌词目录")
        }
        return try {
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (target.exists() && !target.delete()) {
                target.writeBytes(bytes)
                tmp.delete()
            } else if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            if (!target.isFile || target.length() != bytes.size.toLong()) {
                IllegalStateException("写入后的歌词文件不完整")
            } else {
                null
            }
        } catch (throwable: Exception) {
            throwable
        }
    }
}
