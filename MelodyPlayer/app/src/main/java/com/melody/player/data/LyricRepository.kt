package com.melody.player.data

import android.content.Context
import com.melody.player.data.lyrics.AmllFetchResult
import com.melody.player.data.lyrics.AmllTtmlClient
import com.melody.player.data.lyrics.EnhancedLrcParser
import com.melody.player.data.lyrics.KrcParser
import com.melody.player.data.lyrics.KugouKrcClient
import com.melody.player.data.lyrics.LrclibClient
import com.melody.player.data.lyrics.LyricsException
import com.melody.player.data.lyrics.NeteaseYrcClient
import com.melody.player.data.lyrics.QqMusicClient
import com.melody.player.data.lyrics.QqQrcClient
import com.melody.player.data.lyrics.QrcParser
import com.melody.player.data.lyrics.TtmlParser
import com.melody.player.data.lyrics.WordLyricFetchResult
import com.melody.player.data.lyrics.YrcParser
import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.Lyrics
import com.melody.player.data.model.LyricsQuery
import com.melody.player.data.model.LyricsResult
import com.melody.player.data.model.LyricsSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 歌词加载，按以下顺序尝试：
 *
 * 0. **用户手动导入 / 手动选择的歌词**（`filesDir/manual_lyrics/<trackId>.lrc`，显式导入优先）；
 *    支持 LRC / 增强型 LRC / TTML / YRC / QRC 明文 / KRC（含 base64 加密）；
 * 1. 与音频同目录同名的 `.lrc` / `.ttml` / `.yrc` / `.qrc` / `.krc`（本地歌词，最快且离线可用）；
 * 2. **音频文件内嵌的歌词标签**（FLAC 的 `LYRICS`、MP3 的 `USLT`）——带时间轴的直接用；
 * 3. **逐字在线源**（按优先级）：AMLL TTML → 网易云 YRC → QQ QRC → 酷狗 KRC；
 * 4. **行级在线源**：QQ 音乐 → LRCLIB；
 * 5. 都没有 → 返回 [LyricsSource.NONE] 并带上可读的失败原因。
 *
 * **渐进显示（Q5-A）**：如果本地/磁盘已有行级歌词（包括旧版本缓存的 QQ / LRCLIB 歌词），
 * 会先通过 [onPartial] 立刻交给界面显示，同时在后台并行尝试逐字源；逐字命中后持久化并返回，
 * 界面用逐字结果无缝替换行级结果。没有行级缓存时，逐字源与行级源并行竞速：
 * 行级先到先显示，逐字先到就直接用逐字；逐字结果始终优先于行级结果。
 *
 * 在线结果按明文写入 `cacheDir/lyrics/`：逐字缓存后缀 `.ttml/.yrc/.qrc/.krc`，
 * 行级缓存 `.lrc`（只保留一份最新缓存）；每个逐字源的未命中记录单独负缓存 7 天，
 * 避免冷启动反复等待；`forceRefresh`（重试 / 手动刷新）会绕过所有缓存与负缓存重新请求。
 */
object LyricRepository {

    private val timeTag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")

    /**
     * 增强型 LRC 的逐字时间标签：`<00:12.34>`。
     * `parseLrc` 保持旧行为（只当行级、剥掉标签）；`parseAny` 会优先交给 [EnhancedLrcParser]
     * 解析成逐字时间，保证旧单测与增强 LRC 支持互不冲突。
     */
    private val wordTag = Regex("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>")

    private val offsetTag = Regex("\\[offset:\\s*([+-]?\\d+)]", RegexOption.IGNORE_CASE)
    private val metaTag = Regex("^\\[[a-zA-Z#]+:.*]$")

    /** 行级或逐字级时间轴都算「能滚动」。 */
    private val timeAxis = Regex("[\\[<]\\d{1,3}:\\d{1,2}")

    /** 一次最多试几个 QQ 候选：太少容易停在翻唱上，太多会拖慢首屏。 */
    private const val QQ_LYRIC_TRIES = 4

    /** 逐字歌词源未收录的负缓存有效期（7 天）。 */
    private const val MISS_TTL_MS = 7L * 24 * 60 * 60 * 1000L

    /** 逐字缓存可能的后缀，按读取优先级排列。 */
    private val WORD_CACHE_EXTENSIONS = listOf("ttml", "yrc", "qrc", "krc")

    /** 逐字源负缓存文件后缀。 */
    // 注意：AMLL 的负缓存用 v2 名称，旧版（只按网易云 ID 直取、没有 Hub 跨平台兜底）
    // 留下的 `amll-miss` 不能沿用，否则「倒带」这类只能靠 Hub 命中的歌会被旧负缓存压制 7 天。
    private val WORD_MISS_FILES = listOf("amll2-miss", "yrc-miss", "qqqrc-miss", "kugou-miss")

    /** 歌词里有没有时间轴，决定它能不能跟着播放滚动。 */
    private fun hasTimeTags(text: String): Boolean = timeAxis.containsMatchIn(text)

    private val memoryCache = object : LinkedHashMap<String, LyricsResult>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsResult>?): Boolean =
            size > 24
    }

    /**
     * 加载歌词。
     *
     * @param onPartial 渐进显示回调：先拿到的行级结果（缓存或在线竞速先行到达）会通过它立即交出，
     *        之后 [load] 的返回值可能是升级后的逐字结果；回调可能在同一协程的 IO 线程上调用。
     */
    suspend fun load(
        context: Context,
        query: LyricsQuery,
        onlineEnabled: Boolean,
        forceRefresh: Boolean = false,
        onPartial: ((LyricsResult) -> Unit)? = null,
    ): LyricsResult = withContext(Dispatchers.IO) {
        // 0. 手动导入 / 手动选择的歌词优先于本地文件、内嵌标签和在线源。
        //    不读内存缓存、也不把手动结果写进内存缓存：移除后正常加载链自然恢复。
        ManualLyricsRepository.readLyrics(context, query.id)?.let {
            val source = if (ManualLyricsRepository.readOrigin(context, query.id) ==
                ManualLyricsRepository.ORIGIN_SELECTED
            ) {
                LyricsSource.MANUAL_SELECTED
            } else {
                LyricsSource.MANUAL
            }
            return@withContext LyricsResult(it, source)
        }

        val memoryKey = "${cacheKey(query)}|$onlineEnabled"
        val memoryHit = if (!forceRefresh) {
            synchronized(memoryCache) { memoryCache[memoryKey] }
        } else {
            null
        }
        if (memoryHit != null && !memoryHit.isEmpty &&
            memoryHit.source != LyricsSource.MANUAL &&
            memoryHit.source != LyricsSource.MANUAL_SELECTED &&
            memoryHit.lyrics?.hasWordTiming == true
        ) {
            return@withContext memoryHit
        }

        // 1. 本地同名歌词文件（与音频同目录、同名；Android 13 起可能因分区存储读不到）。
        val local = runCatching { readLocalFile(query.path) }.getOrNull()
        if (local != null) {
            return@withContext LyricsResult(local, LyricsSource.LOCAL_FILE).also { saveMemory(memoryKey, it) }
        }

        // 2. 音频内嵌的歌词标签。内嵌的**真实逐字**直接用，连网都不用上；
        //    内嵌的普通行级歌词不再截断在线逐字源（只作为先显示的 quickLine 与最终兜底）。
        val embedded = runCatching { EmbeddedLyrics.read(query.path) }
            .getOrNull()
            ?.let { parseAny(it) }
        if (embedded != null && embedded.hasWordTiming) {
            return@withContext LyricsResult(embedded, LyricsSource.EMBEDDED).also { saveMemory(memoryKey, it) }
        }

        if (!onlineEnabled) {
            if (embedded != null) {
                return@withContext LyricsResult(embedded, LyricsSource.EMBEDDED).also { saveMemory(memoryKey, it) }
            }
            return@withContext LyricsResult(null, LyricsSource.NONE, message = "在线歌词已在设置中关闭")
        }

        val key = cacheKey(query)

        // 3. 磁盘缓存：逐字缓存优先（.ttml/.yrc/.qrc/.krc）。
        if (!forceRefresh) {
            readWordCache(context, key)?.let {
                saveMemory(memoryKey, it)
                return@withContext it
            }
        }

        // 4. 快速行级结果：内存里已有的行级结果，或旧的 .lrc 磁盘缓存。先交给界面，再在后台求逐字。
        var quickLine: LyricsResult? = memoryHit?.takeIf {
            !it.isEmpty && it.source != LyricsSource.MANUAL && it.source != LyricsSource.MANUAL_SELECTED
        } ?: (if (!forceRefresh) readLineCache(context, key) else null)
            ?: embedded?.takeIf { it.synced }?.let { LyricsResult(it, LyricsSource.EMBEDDED) }
        if (quickLine != null && quickLine.lyrics?.hasWordTiming == true) {
            // 增强型 LRC 缓存本身就是逐字，直接返回。
            saveMemory(memoryKey, quickLine)
            return@withContext quickLine
        }
        if (!forceRefresh && quickLine != null && allWordSourcesExhausted(context, key)) {
            saveMemory(memoryKey, quickLine)
            return@withContext quickLine
        }
        if (quickLine != null) onPartial?.invoke(quickLine)

        return@withContext coroutineScope {
            val wordJob = async { findWordLevel(context, key, query, forceRefresh) }
            if (quickLine != null) {
                val word = wordJob.await()
                if (word is Attempt.Found) {
                    val upgraded = persist(context, key, word).also { saveMemory(memoryKey, it) }
                    if (!upgraded.isEmpty) upgraded else quickLine
                } else {
                    quickLine
                }
            } else {
                // 没有行级缓存：逐字与行级并行；行级先到先显示，逐字始终优先。
                val lineJob = async { findLineLevel(query) }
                val wordDone = AtomicBoolean(false)
                val watcher = launch {
                    val line = lineJob.await()
                    if (line is Attempt.Found && !wordDone.get()) {
                        val partial = persist(context, key, line)
                        if (!partial.isEmpty) {
                            saveMemory(memoryKey, partial)
                            onPartial?.invoke(partial)
                        }
                    }
                }
                try {
                    val word = wordJob.await()
                    if (word is Attempt.Found) {
                        wordDone.set(true)
                        lineJob.cancel()
                        watcher.cancel()
                        persist(context, key, word).also { saveMemory(memoryKey, it) }
                    } else {
                        val line = lineJob.await()
                        if (line is Attempt.Found) {
                            persist(context, key, line).also { saveMemory(memoryKey, it) }
                        } else {
                            val failure = line as? Attempt.Failed
                            val message = listOfNotNull(
                                word.messageOrNull(),
                                failure?.message,
                            ).filter { it.isNotBlank() }.distinct().joinToString("；")
                            if (embedded != null) {
                                LyricsResult(embedded, LyricsSource.EMBEDDED).also { saveMemory(memoryKey, it) }
                            } else {
                                LyricsResult(
                                    lyrics = null,
                                    source = LyricsSource.NONE,
                                    message = message.ifBlank { "没有找到这首歌的歌词" },
                                )
                            }
                        }
                    }
                } finally {
                    if (!lineJob.isCompleted) runCatching { lineJob.cancel() }
                    if (!watcher.isCompleted) runCatching { watcher.cancel() }
                }
            }
        }
    }

    fun clearCache(context: Context) {
        synchronized(memoryCache) { memoryCache.clear() }
        runCatching { File(context.cacheDir, "lyrics").deleteRecursively() }
    }

    // ------------------------------------------------------------------ 各数据源

    private sealed interface Attempt {
        data class Found(
            val text: String,
            val provider: String,
            val matched: String?,
            /** 已经解析好的结果，避免持久化时重复解析。 */
            val lyrics: Lyrics? = null,
            /** 缓存后缀：ttml / yrc / qrc / krc / lrc。 */
            val extension: String = "lrc",
        ) : Attempt

        data class NotFound(val message: String) : Attempt
        data class Failed(val message: String, val isNetwork: Boolean = false) : Attempt
    }

    private fun Attempt.messageOrNull(): String? = when (this) {
        is Attempt.NotFound -> message
        is Attempt.Failed -> message
        is Attempt.Found -> null
    }

    private suspend fun findWordLevel(
        context: Context,
        key: String,
        query: LyricsQuery,
        forceRefresh: Boolean,
    ): Attempt {
        var lastFailure: Attempt.Failed? = null
        suspend fun trySource(
            missName: String,
            extension: String,
            fetch: suspend () -> WordLyricFetchResult,
        ): Attempt.Found? {
            val missFile = cacheFile(context, key, missName)
            if (!forceRefresh && missFresh(missFile)) return null
            return when (val result = fetch()) {
                is WordLyricFetchResult.Found -> {
                    val hit = result.hit
                    if (hit.lyrics.hasWordTiming) {
                        clearWordMisses(context, key)
                        Attempt.Found(
                            text = hit.rawText,
                            provider = hit.provider,
                            matched = hit.matched,
                            lyrics = hit.lyrics,
                            extension = extension,
                        )
                    } else {
                        markMiss(missFile, context)
                        null
                    }
                }
                WordLyricFetchResult.NotFound -> {
                    markMiss(missFile, context)
                    null
                }
                is WordLyricFetchResult.Failed -> {
                    lastFailure = Attempt.Failed(result.message, result.isNetwork)
                    null
                }
            }
        }

        // 1) AMLL TTML
        run {
            val missFile = cacheFile(context, key, "amll2-miss")
            if (forceRefresh || !missFresh(missFile)) {
                when (val outcome = AmllTtmlClient.fetch(query)) {
                    is AmllFetchResult.Found -> {
                        if (outcome.lyrics.hasWordTiming) {
                            clearWordMisses(context, key)
                            return Attempt.Found(
                                text = outcome.rawText,
                                provider = AmllTtmlClient.LABEL,
                                matched = outcome.matched,
                                lyrics = outcome.lyrics,
                                extension = "ttml",
                            )
                        }
                        markMiss(missFile, context)
                    }
                    AmllFetchResult.NotFound -> markMiss(missFile, context)
                    is AmllFetchResult.Failed -> lastFailure = Attempt.Failed(outcome.message, outcome.isNetwork)
                }
            }
        }

        // 2) 网易云 YRC
        trySource("yrc-miss", "yrc") { NeteaseYrcClient.fetch(query) }?.let { return it }
        // 3) QQ QRC
        trySource("qqqrc-miss", "qrc") { QqQrcClient.fetch(query) }?.let { return it }
        // 4) 酷狗 KRC
        trySource("kugou-miss", "krc") { KugouKrcClient.fetch(query) }?.let { return it }

        return lastFailure ?: Attempt.NotFound("逐字歌词暂无收录")
    }

    private suspend fun findLineLevel(query: LyricsQuery): Attempt {
        val qqAttempt = tryQq(query)
        if (qqAttempt is Attempt.Found) return qqAttempt
        // 网络整体不可用时不再尝试第二个源，避免让用户多等一个超时。
        if (qqAttempt is Attempt.Failed && qqAttempt.isNetwork) return qqAttempt
        val lrclibAttempt = tryLrclib(query)
        if (lrclibAttempt is Attempt.Found) return lrclibAttempt
        return mergeFailure(qqAttempt, lrclibAttempt)
    }

    private suspend fun tryQq(query: LyricsQuery): Attempt {
        return try {
            // 歌词只需要 songmid；标题带 (Live)/(cover: xxx) 等括号说明时，会自动换成精简关键词再搜。
            val songs = QqMusicClient.searchByMeta(
                title = query.title,
                artist = query.artist,
                album = query.album.orEmpty(),
                withDetails = false,
            )
            if (songs.isEmpty()) {
                return Attempt.NotFound("QQ音乐没有搜到「${query.title}」")
            }
            val candidates = QqMusicClient.pickCandidates(
                songs = songs,
                title = query.title,
                artist = query.artist,
                durationSec = (query.durationMs / 1000L).toInt(),
            )
            if (candidates.isEmpty()) return Attempt.NotFound("QQ音乐没有可用的搜索结果")

            // 逐个候选取歌词：拿到带时间轴的立刻返回；
            // 只有纯文本的先记下来，继续试下一个 —— 否则会停在翻唱/山寨条目上，歌词永远不滚动。
            var unsyncedFallback: Attempt.Found? = null
            for (song in candidates.take(QQ_LYRIC_TRIES)) {
                val text = try {
                    QqMusicClient.fetchLyric(song.mid)
                } catch (exception: LyricsException) {
                    if (exception.isNetwork) throw exception
                    null
                } ?: continue

                val found = Attempt.Found(
                    text = text,
                    provider = QqMusicClient.label,
                    matched = buildString {
                        append(song.name)
                        if (song.singers.isNotBlank()) append(" - ").append(song.singers)
                    },
                )
                if (hasTimeTags(text)) return found
                if (unsyncedFallback == null) unsyncedFallback = found
            }
            unsyncedFallback ?: Attempt.NotFound("QQ音乐里这首歌暂无可用歌词")
        } catch (exception: LyricsException) {
            Attempt.Failed(exception.message ?: "QQ音乐请求失败", exception.isNetwork)
        } catch (throwable: Exception) {
            Attempt.Failed("QQ音乐请求失败：${throwable.javaClass.simpleName}")
        }
    }

    private suspend fun tryLrclib(query: LyricsQuery): Attempt = try {
        val durationSec = (query.durationMs / 1000L).toInt()
        val records = LrclibClient.search(
            title = query.title,
            artist = query.artist,
            album = query.album,
            durationSec = durationSec,
        )
        val best = LrclibClient.pickBest(
            records = records,
            title = query.title,
            artist = query.artist,
            durationSec = durationSec,
        ) ?: return Attempt.NotFound("LRCLIB 没有找到匹配歌词")

        val text = best.bestText ?: return Attempt.NotFound("LRCLIB 歌词内容为空")
        Attempt.Found(
            text = text,
            provider = LrclibClient.label,
            matched = "${best.trackName} - ${best.artistName}",
        )
    } catch (exception: LyricsException) {
        Attempt.Failed(exception.message ?: "LRCLIB 请求失败", exception.isNetwork)
    } catch (throwable: Exception) {
        Attempt.Failed("LRCLIB 请求失败：${throwable.javaClass.simpleName}")
    }

    private fun mergeFailure(qq: Attempt, lrclib: Attempt): Attempt.Failed {
        val networkFailed = (qq as? Attempt.Failed)?.isNetwork == true ||
            (lrclib as? Attempt.Failed)?.isNetwork == true
        if (networkFailed) {
            return Attempt.Failed("网络请求失败，请检查网络后重试", isNetwork = true)
        }
        val detail = listOfNotNull(
            qq.messageOrNull(),
            lrclib.messageOrNull(),
        ).joinToString("；")
        return Attempt.Failed(detail.ifBlank { "没有找到这首歌的歌词" })
    }

    // ------------------------------------------------------------------ 缓存

    private fun persist(
        context: Context,
        key: String,
        found: Attempt.Found,
    ): LyricsResult {
        val lyrics = found.lyrics ?: parseAny(found.text)
            ?: return LyricsResult(null, LyricsSource.NONE, message = "歌词内容解析失败")

        runCatching {
            val file = cacheFile(context, key, found.extension)
            file.parentFile?.mkdirs()
            file.writeText(found.text)
            metaFile(context, key).writeText("${found.provider}|${found.matched.orEmpty()}")
            // 逐字结果覆盖旧的行级 / 其它逐字缓存；行级回退只写 .lrc，绝不动已有的逐字缓存
            // （例如强制刷新时网络失败，不能把之前已缓存的逐字歌词删掉）。
            if (found.extension != "lrc") {
                for (ext in WORD_CACHE_EXTENSIONS + "lrc") {
                    if (ext != found.extension) runCatching { cacheFile(context, key, ext).delete() }
                }
                clearWordMisses(context, key)
            }
        }

        return LyricsResult(
            lyrics = lyrics,
            source = LyricsSource.ONLINE,
            matched = found.matched,
            provider = found.provider,
        )
    }

    private fun readWordCache(context: Context, key: String): LyricsResult? {
        for (extension in WORD_CACHE_EXTENSIONS) {
            val parsed = readCached(context, key, extension) ?: continue
            if (parsed.lyrics?.hasWordTiming == true) return parsed
        }
        return null
    }

    private fun readLineCache(context: Context, key: String): LyricsResult? =
        readCached(context, key, "lrc")

    private fun readCached(context: Context, key: String, extension: String): LyricsResult? {
        val text = runCatching {
            cacheFile(context, key, extension).takeIf { it.exists() }?.readText()
        }.getOrNull()
        if (text.isNullOrBlank()) return null
        val lyrics = parseAny(text) ?: return null
        if (lyrics.lines.isEmpty()) return null
        val meta = runCatching {
            metaFile(context, key).takeIf { it.exists() }?.readText()
        }.getOrNull()?.split('|', limit = 2)
        return LyricsResult(
            lyrics = lyrics,
            source = LyricsSource.ONLINE,
            matched = meta?.getOrNull(1)?.takeIf { it.isNotBlank() },
            provider = meta?.getOrNull(0)?.takeIf { it.isNotBlank() },
        )
    }

    private fun missFresh(file: File): Boolean {
        if (!file.exists()) return false
        val age = System.currentTimeMillis() - file.lastModified()
        return age in 0 until MISS_TTL_MS
    }

    private fun markMiss(file: File, context: Context) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText("")
        }
    }

    private fun clearWordMisses(context: Context, key: String) {
        for (name in WORD_MISS_FILES) runCatching { cacheFile(context, key, name).delete() }
    }

    private fun allWordSourcesExhausted(context: Context, key: String): Boolean =
        WORD_MISS_FILES.all { missFresh(cacheFile(context, key, it)) }

    private fun saveMemory(key: String, result: LyricsResult) {
        if (!result.isEmpty) synchronized(memoryCache) { memoryCache[key] = result }
    }

    private fun cacheFile(context: Context, key: String, extension: String = "lrc"): File =
        File(File(context.cacheDir, "lyrics"), "$key.$extension")

    private fun metaFile(context: Context, key: String): File =
        File(File(context.cacheDir, "lyrics"), "$key.source")

    private fun cacheKey(query: LyricsQuery): String {
        val raw = "${query.artist.lowercase()}|${query.title.lowercase()}|${query.album.orEmpty().lowercase()}"
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    // ------------------------------------------------------------------ 本地歌词

    private fun readLocalFile(audioPath: String?): Lyrics? {
        if (audioPath.isNullOrBlank()) return null
        val audio = File(audioPath)
        val dir = audio.parentFile ?: return null
        val base = audio.nameWithoutExtension
        val candidate = listOf(
            "$base.lrc", "$base.LRC", "$base.Lrc",
            "$base.ttml", "$base.TTML", "$base.Ttml",
            "$base.yrc", "$base.YRC", "$base.qrc", "$base.QRC", "$base.krc", "$base.KRC",
            "$base.txt",
        )
            .map { File(dir, it) }
            .firstOrNull { it.exists() && it.isFile && it.canRead() }
            ?: return null

        return parseAny(decode(candidate.readBytes()))
    }

    /** 优先按 UTF-8 严格解码，失败后回退 GB18030（覆盖大部分中文歌词文件）。 */
    private fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val utf8 = runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        }.getOrNull()
        val text = utf8 ?: runCatching {
            String(bytes, Charset.forName("GB18030"))
        }.getOrElse { String(bytes, Charsets.UTF_8) }
        return text.removePrefix("\uFEFF")
    }

    // ------------------------------------------------------------------ 解析入口

    /**
     * 自动识别歌词格式并解析：TTML → KRC → YRC → QRC → 增强型 LRC → 普通 LRC。
     * 识别不出的文本按普通 LRC 处理（保持旧行为）；解析失败返回 null。
     */
    fun parseAny(text: String?): Lyrics? {
        if (text.isNullOrBlank()) return null
        return when {
            TtmlParser.canParse(text) -> TtmlParser.parse(text)
            KrcParser.canParse(text) -> KrcParser.parse(text)
            YrcParser.canParse(text) -> YrcParser.parse(text)
            QrcParser.canParse(text) -> QrcParser.parse(text)
            EnhancedLrcParser.canParse(text) -> EnhancedLrcParser.parse(text)
            else -> parseLrc(text)
        }
    }

    fun parseLrc(text: String?): Lyrics? {
        if (text.isNullOrBlank()) return null
        val offset = offsetTag.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L

        val timed = ArrayList<LyricLine>(128)
        val plain = ArrayList<String>(64)

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue

            // 行级 [mm:ss.xx] 优先；整行都没有的话，退回用第一个逐字 <mm:ss.xxx> 当行时间。
            // 注意只取第一个：逐字标签是每字一个，全拿来会解析出「一行拆成几十行」。
            val lineMarks = timeTag.findAll(line).toList()
            val marks: List<MatchResult> =
                if (lineMarks.isNotEmpty()) lineMarks
                else listOfNotNull(wordTag.find(line))
            if (marks.isEmpty()) {
                if (metaTag.matches(line)) continue
                plain += line
                continue
            }

            // 两种标签都要从正文里剔掉，否则会原样显示成 <00:00.245>周 这种噪音。
            val content = line.replace(timeTag, "").replace(wordTag, "").trim()
            if (content.isEmpty()) continue
            for (match in marks) {
                val minute = match.groupValues[1].toLongOrNull() ?: 0L
                val second = match.groupValues[2].toLongOrNull() ?: 0L
                val fraction = match.groupValues[3]
                val millis = when (fraction.length) {
                    0 -> 0L
                    1 -> fraction.toLong() * 100
                    2 -> fraction.toLong() * 10
                    else -> fraction.take(3).toLong()
                }
                timed += LyricLine(
                    timeMs = minute * 60_000 + second * 1_000 + millis + offset,
                    text = content,
                )
            }
        }

        if (timed.isNotEmpty()) {
            timed.sortBy { it.timeMs }
            return Lyrics(lines = timed, synced = true)
        }
        if (plain.isNotEmpty()) {
            return Lyrics(
                lines = plain.mapIndexed { index, line -> LyricLine(index.toLong(), line) },
                synced = false,
            )
        }
        return null
    }
}
