package com.melody.player.data.lyrics

import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.LyricWord
import com.melody.player.data.model.Lyrics

/**
 * 网易云 YRC（逐字歌词）解析器。
 *
 * 实测格式（`/api/song/lyric?...&yrc=true` 返回 JSON 里的 `yrc.lyric`，多行文本）：
 * ```
 * [行开始ms,行时长ms](词开始ms,词时长ms,标志)词文本 (词开始ms,...)词文本 ...
 * ```
 * - 词时间标签在词文本**之前**，文本一直延伸到下一个词标签（或行尾）；
 * - 词文本里可以带空格（英文单词通常把词间空格跟在前一个词后面），也可能出现普通括号，
 *   例如 `弦乐录音师 : 卢楠(北京)`，所以这里只把 `(数字,数字,数字)` 当作词标签，
 *   其余括号一律按普通文本保留；
 * - 所有时间都是绝对毫秒。
 *
 * 解析器只接受带至少一个逐字词的行：[Lyrics.hasWordTiming] 为 false 的纯行级歌词、
 * 空文本、`[ti:...]` / `[offset:...]` 等元数据行都会被跳过，**绝不生成或均分伪造逐字时间**。
 */
object YrcParser {

    /** 行首行级时间标签：`[行开始ms,行时长ms]`。只认纯数字，自然排除 `[ti:...]` 等元数据行。 */
    private val LINE_TAG = Regex("""^\[\s*(-?\d+)\s*,\s*(-?\d+)\s*]""")

    /** 词时间标签：`(词开始ms,词时长ms,标志)`；文本里的非数字括号（如 `(北京)`）不会被匹配。 */
    private val WORD_TAG = Regex("""\(\s*(-?\d+)\s*,\s*(-?\d+)\s*,\s*(-?\d+)\s*\)""")

    /** 文本里是否能解析出至少一行带逐字时间的 YRC 行。 */
    fun canParse(text: String?): Boolean = parse(text) != null

    /**
     * 解析 YRC 文本；空文本、纯行级歌词或没有任何带逐字的有效行时返回 null。
     * 返回的 [Lyrics] 一定满足 `synced == true` 且 `hasWordTiming == true`。
     */
    fun parse(text: String?): Lyrics? {
        if (text.isNullOrEmpty()) return null
        val parsed = ArrayList<LyricLine>()
        for (rawLine in text.lineSequence()) {
            val line = parseLine(rawLine) ?: continue
            parsed += line
        }
        if (parsed.isEmpty()) return null
        // 按行开始时间排序；sortedBy 是稳定排序，同一时间的行保持原始顺序。
        return Lyrics(lines = parsed.sortedBy { it.timeMs }, synced = true)
    }

    /** 解析一行；无行标签、行时长 <= 0、无逐字词或纯空白的行返回 null。 */
    private fun parseLine(rawLine: String): LyricLine? {
        val line = rawLine.trim().removePrefix("\uFEFF").trim()
        if (line.isEmpty()) return null
        val lineTag = LINE_TAG.find(line) ?: return null
        val lineStart = lineTag.groupValues[1].toLongOrNull() ?: return null
        val lineDuration = lineTag.groupValues[2].toLongOrNull() ?: return null
        // duration <= 0 的行是无效行（实测有些歌的作词/作曲信息行就是 [0,0](0,0,0)）。
        if (lineStart < 0L || lineDuration <= 0L) return null

        val body = line.substring(lineTag.range.last + 1)
        val matches = WORD_TAG.findAll(body).toList()
        if (matches.isEmpty()) return null

        val words = ArrayList<LyricWord>(matches.size)
        for ((index, match) in matches.withIndex()) {
            val wordStart = match.groupValues[1].toLongOrNull() ?: continue
            val wordDuration = match.groupValues[2].toLongOrNull() ?: continue
            if (wordStart < 0L) continue
            val textStart = match.range.last + 1
            val textEnd = if (index + 1 < matches.size) matches[index + 1].range.first else body.length
            val wordText = body.substring(textStart, textEnd)
            if (wordText.isBlank()) {
                // 纯空音节不产生 LyricWord；把它的空白并到前一个词尾部，保留英文词间空格。
                if (words.isNotEmpty()) {
                    val last = words[words.size - 1]
                    words[words.size - 1] = last.copy(text = last.text + wordText)
                }
                continue
            }
            // 词时长异常（<= 0）时结束时间不小于开始时间：endMs = max(ws, ws + wd)。
            val wordEnd = maxOf(wordStart, wordStart + wordDuration)
            words += LyricWord(startMs = wordStart, endMs = wordEnd, text = wordText)
        }
        if (words.isEmpty()) return null

        // 整体 trim 首尾空白，并同步裁剪首词前导 / 尾词后置空白，保证
        // line.text == words.joinToString("") { it.text }，界面按词定位字符区间时能对上。
        val cleaned = ArrayList<LyricWord>(words.size)
        for ((index, word) in words.withIndex()) {
            var wordText = word.text
            if (index == 0) wordText = wordText.trimStart()
            if (index == words.lastIndex) wordText = wordText.trimEnd()
            if (wordText.isEmpty()) continue
            cleaned += word.copy(text = wordText)
        }
        if (cleaned.isEmpty()) return null
        val lineText = buildString { cleaned.forEach { append(it.text) } }
        if (lineText.isBlank()) return null

        val lineEnd = maxOf(lineStart + lineDuration, cleaned.maxOf { it.endMs })
        return LyricLine(
            timeMs = lineStart,
            text = lineText,
            endMs = lineEnd,
            words = cleaned,
        )
    }
}
