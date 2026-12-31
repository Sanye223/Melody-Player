package com.melody.player.data.lyrics

import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.LyricWord
import com.melody.player.data.model.Lyrics

/**
 * QQ 音乐 QRC 逐字歌词解析器。
 *
 * 实测明文（`lyric_download.fcg` 解密后的 QrcInfos XML 里 `Lyric_1` 的 `LyricContent` 属性，
 * 见夹具 `lyrics/qq_qrc_277438634.xml`）：
 * ```
 * [ti:歌名]
 * [ar:歌手]
 * [al:专辑]
 * [by:制作者]
 * [offset:0]
 * [行开始ms,行时长ms]词文本(词开始ms,词时长ms)词文本(词开始ms,词时长ms)...
 * ```
 * 与 YRC / KRC 不同，QRC 的**词文本在前、时间标签在后**；词文本里可以带空格和普通括号
 * （如 `(No Turning Back) - `、`(JJ Lin)`），所以只有 `(数字,数字)` 才当作词标签。
 * 所有时间都是绝对毫秒（词开始时间不是相对行首的偏移）。
 *
 * `parse` 只接受带真实逐字标签的行：没有逐字标签的行、空文本、元数据行都会被跳过；
 * 没有任何带逐字词的行时返回 null（绝不生成、均分或伪造逐字时间）。
 */
object QrcParser {

    /** 行首行级时间标签：`[行开始ms,行时长ms]`，只认纯数字，天然排除 `[ti:...]` 与 LRC 的 `[mm:ss.xx]`。 */
    private val LINE_TAG = Regex("""^\[\s*(-?\d+)\s*,\s*(-?\d+)\s*]""")

    /** 词时间标签：`(词开始ms,词时长ms)`；只认两个整数，文本里的 `(北京)`、YRC 的三段标签都不会命中。 */
    private val WORD_TAG = Regex("""\(\s*(-?\d+)\s*,\s*(-?\d+)\s*\)""")

    /** QrcInfos XML 里 `<Lyric_1 ... LyricContent="..."/>` 的属性（属性值可跨多行）。 */
    private val LYRIC_CONTENT_ATTR =
        Regex("""LyricContent\s*=\s*(["'])(.*?)\1""", RegexOption.DOT_MATCHES_ALL)

    private val XML_ENTITY = Regex("""&(?:#(\d+)|#[xX]([0-9a-fA-F]+)|(lt|gt|quot|apos|amp));""")

    /**
     * 判断一段文本是否是可解析的逐字 QRC。
     *
     * 接受解密后的纯 QRC 文本或 QrcInfos XML（自动提取 `LyricContent`）；
     * 普通 LRC（`[mm:ss.xx]`）、纯行级无逐字文本、空文本返回 false。等价于 `parse(text) != null`。
     */
    fun canParse(text: String?): Boolean = parse(text) != null

    /**
     * 从 QrcInfos XML 里提取 `LyricContent` 属性并做 XML 实体反转义（`&quot;` / `&amp;` / `&#10;` 等）。
     *
     * 约定：若输入里找不到 `LyricContent` 属性，则把输入当作已是纯 QRC 文本**原样返回**
     * （仅去掉开头 BOM；空白串返回 null）。这样解密结果无论是否是 XML，调用方都可以统一
     * `parse(extractLyricContent(text))`。
     */
    fun extractLyricContent(decryptedXmlOrText: String?): String? {
        if (decryptedXmlOrText.isNullOrEmpty()) return null
        val text = decryptedXmlOrText.removePrefix("\uFEFF")
        val attr = LYRIC_CONTENT_ATTR.find(text)
        if (attr != null) return unescapeXml(attr.groupValues[2])
        return text.takeIf { it.isNotBlank() }
    }

    /**
     * 解析 QRC 歌词；输入可以是纯 QRC 文本，也可以直接是解密后的 QrcInfos XML。
     *
     * 返回的 [Lyrics] 一定满足 `synced == true` 且 `hasWordTiming == true`，行按开始时间升序；
     * 每行 `text == words.joinToString("") { it.text }`（首尾空白裁剪、词间空格保留）。
     * 空文本、普通 LRC、纯行级文本或没有任何逐字词时返回 null。
     */
    fun parse(text: String?): Lyrics? {
        val content = extractLyricContent(text) ?: return null
        val parsed = ArrayList<LyricLine>()
        for (rawLine in content.lineSequence()) {
            val line = parseLine(rawLine.trim())
            if (line != null) parsed += line
        }
        if (parsed.none { it.words.isNotEmpty() }) return null
        // 按行开始时间排序；sortedBy 是稳定排序，同一时间的行保持原始顺序。
        return Lyrics(lines = parsed.sortedBy { it.timeMs }, synced = true)
    }

    /** 解析一行；无行标签、负时间、没有任何带时间的词或纯空白的行返回 null。 */
    private fun parseLine(line: String): LyricLine? {
        if (line.isEmpty()) return null
        val lineTag = LINE_TAG.find(line) ?: return null
        val lineStart = lineTag.groupValues[1].toLongOrNull() ?: return null
        val lineDuration = lineTag.groupValues[2].toLongOrNull() ?: return null
        if (lineStart < 0L || lineDuration < 0L) return null

        val body = line.substring(lineTag.range.last + 1)
        val matches = WORD_TAG.findAll(body).toList()
        if (matches.isEmpty()) return null

        // 词文本 = 上一个时间标签之后、当前时间标签之前的内容（因此文本可以包含括号与空格）。
        val words = ArrayList<LyricWord>(matches.size)
        var cursor = 0
        for (match in matches) {
            val wordStart = match.groupValues[1].toLongOrNull()
            val wordDuration = match.groupValues[2].toLongOrNull()
            val wordText = body.substring(cursor, match.range.first)
            cursor = match.range.last + 1
            if (wordStart == null || wordDuration == null || wordStart < 0L) continue
            if (wordText.isEmpty()) continue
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

        val lineEnd = maxOf(lineStart + lineDuration, cleaned.maxOf { it.endMs }, lineStart)
        return LyricLine(
            timeMs = lineStart,
            text = lineText,
            endMs = lineEnd,
            words = cleaned,
        )
    }

    /** 反转义 XML 属性值里的实体；无法识别的实体保持原样。 */
    private fun unescapeXml(value: String): String {
        if (!value.contains('&')) return value
        return XML_ENTITY.replace(value) { match ->
            val decimal = match.groupValues[1]
            val hex = match.groupValues[2]
            val named = match.groupValues[3]
            when {
                decimal.isNotEmpty() -> codePoint(decimal.toIntOrNull()) ?: match.value
                hex.isNotEmpty() -> codePoint(hex.toIntOrNull(16)) ?: match.value
                else -> when (named) {
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "amp" -> "&"
                    else -> match.value
                }
            }
        }
    }

    private fun codePoint(value: Int?): String? {
        if (value == null || value < 0 || value > 0x10FFFF) return null
        return runCatching { String(Character.toChars(value)) }.getOrNull()
    }
}
