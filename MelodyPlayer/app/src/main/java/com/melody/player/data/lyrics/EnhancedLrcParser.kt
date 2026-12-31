package com.melody.player.data.lyrics

import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.LyricWord
import com.melody.player.data.model.Lyrics
import kotlin.math.max

/**
 * 增强型 LRC（逐字 / 逐词时间标签 `<mm:ss.xxx>`）解析器。
 *
 * 支持两种写法：
 * - 行首带行级时间，正文里再挂逐字标签：`[00:20.00]<00:20.00>逐<00:20.20>字`；
 * - 没有行级时间，整行直接以逐字标签开头（QQ 音乐等导出的形式）。
 *
 * 每个词的结束时间取下一个标签的时间；行尾没有结束标签时，最后一个词的结束时间
 * 由下一行开始时间推算（没有下一行时至少比开始晚 1ms）。这属于增强型 LRC 的标准语义，
 * 不生成任何标签之外的“假逐字”时间。没有逐字标签的带时间行按普通行级歌词保留。
 *
 * 只读文本、纯 JVM，不依赖 Android。
 */
object EnhancedLrcParser {

    private val lineTimeTag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val wordTag = Regex("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>")
    private val offsetTag = Regex("\\[offset:\\s*([+-]?\\d+)]", RegexOption.IGNORE_CASE)
    private val metaTag = Regex("^\\[[a-zA-Z#]+:.*]$")

    /** 文本是否包含逐字标签且不是 TTML。 */
    fun canParse(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        if (TtmlParser.canParse(text)) return false
        return wordTag.containsMatchIn(text)
    }

    private fun parseTime(match: MatchResult): Long {
        val minute = match.groupValues[1].toLongOrNull() ?: 0L
        val second = match.groupValues[2].toLongOrNull() ?: 0L
        val fraction = match.groupValues[3]
        val millis = when (fraction.length) {
            0 -> 0L
            1 -> fraction.toLong() * 100
            2 -> fraction.toLong() * 10
            else -> fraction.take(3).toLong()
        }
        return minute * 60_000L + second * 1_000L + millis
    }

    private data class RawWord(val startMs: Long, val text: String)

    private data class RawLine(
        val lineTimes: List<Long>,
        val words: List<RawWord>,
    )

    fun parse(text: String?): Lyrics? {
        if (text.isNullOrBlank() || !canParse(text)) return null
        val offset = offsetTag.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L

        val enhanced = ArrayList<RawLine>()
        val plainLines = ArrayList<LyricLine>()

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val wordMatches = wordTag.findAll(line).toList()
            if (wordMatches.isEmpty()) {
                val lineMarks = lineTimeTag.findAll(line).toList()
                if (lineMarks.isEmpty()) continue
                val content = line.replace(lineTimeTag, "").trim()
                if (content.isEmpty()) continue
                for (mark in lineMarks) {
                    plainLines += LyricLine(timeMs = parseTime(mark) + offset, text = content)
                }
                continue
            }

            val lineMarks = lineTimeTag.findAll(line).toList()
            val words = ArrayList<RawWord>(wordMatches.size)
            for (index in wordMatches.indices) {
                val match = wordMatches[index]
                val start = parseTime(match) + offset
                val contentStart = match.range.last + 1
                val contentEnd = if (index + 1 < wordMatches.size) {
                    wordMatches[index + 1].range.first
                } else {
                    line.length
                }
                val wordText = line.substring(
                    contentStart.coerceIn(0, line.length),
                    contentEnd.coerceIn(0, line.length),
                )
                words += RawWord(start, wordText)
            }
            val hasText = words.any { it.text.isNotBlank() }
            if (!hasText) continue

            val times = if (lineMarks.isNotEmpty()) {
                lineMarks.map { parseTime(it) + offset }
            } else {
                listOf(words.first().startMs)
            }
            enhanced += RawLine(times, words)
        }

        if (enhanced.isEmpty() && plainLines.isEmpty()) return null

        // 先把带逐字的行展开（多行时间标签 → 每个行时间一份，词时间整体平移）。
        val expanded = ArrayList<Pair<Long, List<LyricWord>>>()
        for (rawLine in enhanced) {
            val firstWordStart = rawLine.words.first().startMs
            for (lineTime in rawLine.lineTimes) {
                val shift = lineTime - firstWordStart
                val words = ArrayList<LyricWord>()
                for (index in rawLine.words.indices) {
                    val current = rawLine.words[index]
                    if (current.text.isEmpty()) continue
                    val next = rawLine.words.getOrNull(index + 1)
                    val start = current.startMs + shift
                    // 没有结束标签时先记为 0 时长，稍后用下一行开始时间补终点
                    val rawEnd = next?.startMs ?: current.startMs
                    val end = rawEnd + shift
                    words += LyricWord(startMs = start, endMs = max(start, end), text = current.text)
                }
                trimOuterWhitespace(words)
                if (words.isEmpty()) continue
                expanded += lineTime to words
            }
        }

        val timed = ArrayList<LyricLine>(expanded.size + plainLines.size)
        for ((lineTime, words) in expanded) {
            val text = words.joinToString("") { it.text }
            if (text.isBlank()) continue
            timed += LyricLine(
                timeMs = lineTime,
                text = text,
                endMs = words.maxOf { it.endMs },
                words = words,
            )
        }
        timed += plainLines
        if (timed.isEmpty()) return null

        timed.sortBy { it.timeMs }

        // 最后一行 / 最后几个词缺少结束时间时，用下一行开始时间补终点（仅用于渲染区间，不新增词）。
        for (index in timed.indices) {
            val line = timed[index]
            if (line.words.isEmpty()) continue
            val nextStart = timed.getOrNull(index + 1)?.timeMs ?: -1L
            val words = line.words
            val last = words.last()
            if (last.endMs <= last.startMs) {
                val fallbackEnd = if (nextStart > last.startMs) nextStart else last.startMs + 1
                val updated = words.toMutableList()
                updated[updated.lastIndex] = last.copy(endMs = fallbackEnd)
                timed[index] = line.copy(words = updated, endMs = max(line.endMs, fallbackEnd))
            }
        }
        return Lyrics(lines = timed, synced = true)
    }

    private fun trimOuterWhitespace(words: MutableList<LyricWord>) {
        while (words.isNotEmpty()) {
            val first = words.first()
            val trimmed = first.text.trimStart()
            if (trimmed.isEmpty()) {
                words.removeAt(0)
                continue
            }
            if (trimmed != first.text) words[0] = first.copy(text = trimmed)
            break
        }
        while (words.isNotEmpty()) {
            val last = words.last()
            val trimmed = last.text.trimEnd()
            if (trimmed.isEmpty()) {
                words.removeAt(words.lastIndex)
                continue
            }
            if (trimmed != last.text) words[words.lastIndex] = last.copy(text = trimmed)
            break
        }
    }
}
