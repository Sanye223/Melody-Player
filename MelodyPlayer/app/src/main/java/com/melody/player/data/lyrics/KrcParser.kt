package com.melody.player.data.lyrics

import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.LyricWord
import com.melody.player.data.model.Lyrics

/**
 * 酷狗 KRC 逐字歌词解析。
 *
 * 明文格式（以真实样本为准，见测试夹具 `lyrics/krc_sample_decoded.txt`）：
 * ```
 * [id:$00000000]
 * [ar:歌手]
 * [ti:歌名]
 * [offset:0]
 * [language:...]
 * [行开始ms,行时长ms]<词偏移ms,词时长ms,标志>字<词偏移ms,词时长ms,标志>字...
 * ```
 *
 * 词偏移相对行开始：词绝对开始 = 行开始 + 偏移，结束 = 词绝对开始 + 词时长。
 * 行 `endMs = max(行开始 + 行时长, 最后一个词结束)`，行 `text` 为各词文本拼接后 trim。
 * 只解析真实带 `<偏移,时长,标志>` 音节的行，不生成、不均分、不伪造逐字时间。
 */
object KrcParser {

    /** KRC 行：`[开始ms,时长ms]<词...>`；元数据行（`[ti:...]` 等）不会匹配。 */
    private val KRC_LINE_REGEX = Regex("""^\[(\d+),(\d+)\](.*)$""")

    /** 兼容少数工具生成的混合形态：`[mm:ss.xx]<偏移,时长,标志>文本`（无行时长）。 */
    private val LRC_LINE_REGEX = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\](.*)$""")

    /** `<词偏移ms,词时长ms,标志>文本`；文本延续到下一个 `<` 或行尾。 */
    private val WORD_REGEX = Regex("""<(\d+),(\d+),(\d+)>([^<]*)""")

    /**
     * 是否像 KRC：文本里存在 `<偏移ms,时长ms,标志>` 形态的逐字标签
     * （真实 KRC 的 `[开始ms,时长ms]<...>` 行一定包含它）。
     * 普通 LRC（`[mm:ss.xx]`）与增强 LRC（`<mm:ss.xx>`）都不会命中。
     * 也接受 base64 加密的 KRC 字符串（自动解密后判断）。
     */
    fun canParse(text: String?): Boolean {
        val plain = toPlainText(text) ?: return false
        return WORD_REGEX.containsMatchIn(plain)
    }

    /**
     * 解析明文 KRC 文本；如果传入的是 base64 加密串（本地导入的 `.krc`）会先解密。
     *
     * 没有任何带逐字词的行时返回 null（宁可没有逐字，也不均分伪造）。
     * 结果按行 `timeMs` 升序排列，`synced = true`。
     */
    fun parse(text: String?): Lyrics? {
        val plain = toPlainText(text) ?: return null
        val lines = ArrayList<LyricLine>()
        for (raw in plain.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val parsedLine = parseLineHeader(line) ?: continue
            val lineStart = parsedLine.startMs
            val rest = parsedLine.rest
            val words = ArrayList<LyricWord>()
            for (wordMatch in WORD_REGEX.findAll(rest)) {
                val offset = wordMatch.groupValues[1].toLongOrNull() ?: continue
                val duration = wordMatch.groupValues[2].toLongOrNull() ?: continue
                val wordStart = lineStart + offset
                words += LyricWord(
                    startMs = wordStart,
                    endMs = wordStart + duration,
                    text = wordMatch.groupValues[4],
                )
            }
            if (words.isEmpty()) continue
            val lineText = words.joinToString(separator = "") { it.text }.trim()
            val wordsEnd = words.maxOf { it.endMs }
            val lineEnd = if (parsedLine.durationMs >= 0L) {
                maxOf(lineStart + parsedLine.durationMs, wordsEnd)
            } else {
                maxOf(lineStart, wordsEnd)
            }
            lines += LyricLine(
                timeMs = lineStart,
                text = lineText,
                endMs = lineEnd,
                words = words,
            )
        }
        if (lines.none { it.words.isNotEmpty() }) return null
        return Lyrics(lines = lines.sortedBy { it.timeMs }, synced = true)
    }

    private data class LineHeader(val startMs: Long, val durationMs: Long, val rest: String)

    /** 解析行首时间：KRC 的 `[开始ms,时长ms]` 优先，其次 `[mm:ss(.xx)]`（无行时长记 -1）。 */
    private fun parseLineHeader(line: String): LineHeader? {
        KRC_LINE_REGEX.matchEntire(line)?.let { match ->
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val duration = match.groupValues[2].toLongOrNull() ?: return null
            if (duration < 0L || start < 0L) return null
            return LineHeader(startMs = start, durationMs = duration, rest = match.groupValues[3])
        }
        LRC_LINE_REGEX.matchEntire(line)?.let { match ->
            val minutes = match.groupValues[1].toLongOrNull() ?: return null
            val seconds = match.groupValues[2].toLongOrNull() ?: return null
            val fraction = match.groupValues[3]
            val millis = when (fraction.length) {
                0 -> 0L
                1 -> (fraction.toLongOrNull() ?: return null) * 100L
                2 -> (fraction.toLongOrNull() ?: return null) * 10L
                else -> fraction.take(3).toLongOrNull() ?: return null
            }
            return LineHeader(
                startMs = minutes * 60_000L + seconds * 1_000L + millis,
                durationMs = -1L,
                rest = match.groupValues[4],
            )
        }
        return null
    }

    /**
     * 明文直接返回（去掉开头的 BOM 与首尾空白）；否则尝试按 base64 加密 KRC 解密。
     * base64 字母表不含 `[` / `<`，用来区分两种输入。
     */
    private fun toPlainText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim().removePrefix("\uFEFF").trimStart()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains('[') || trimmed.contains('<')) return trimmed
        return KrcCrypto.decodeBase64ToText(trimmed)?.removePrefix("\uFEFF")
    }
}
