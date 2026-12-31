package com.melody.player.data

/**
 * 从 GitHub Release 页面 HTML 中提取发布说明正文，并转换为 Markdown 文本。
 *
 * 当 GitHub API 匿名限流（拿不到 `body`）且 raw 发布说明文件也不可用时兜底：
 * 找到第一个 `class` 含 `markdown-body` 的 `<div>`，取出其中 HTML，把标题 / 列表 /
 * 段落与常见行内标签还原为 Markdown，再交给 [ReleaseNotesParser] 解析成弹窗内容。
 * 纯 JVM 实现，便于单测。
 */
object ReleaseNotesHtml {

    private val regexOptions = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    private val headingTag = Regex("""<h([1-6])[^>]*>(.*?)</h\1>""", regexOptions)
    private val listItemTag = Regex("""<li[^>]*>(.*?)</li>""", regexOptions)
    private val paragraphTag = Regex("""<p[^>]*>(.*?)</p>""", regexOptions)
    private val lineBreakTag = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val linkTag = Regex(
        """<a\s[^>]*?href\s*=\s*["']([^"']*)["'][^>]*>(.*?)</a>""",
        regexOptions,
    )
    private val strongTag = Regex("""<(?:strong|b)\b[^>]*>(.*?)</(?:strong|b)>""", regexOptions)
    private val emphasisTag = Regex("""<(?:em|i)\b[^>]*>(.*?)</(?:em|i)>""", regexOptions)
    private val codeTag = Regex("""<code\b[^>]*>(.*?)</code>""", regexOptions)
    private val imageTag = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val altAttr = Regex("""alt\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val anyTag = Regex("""<[^>]+>""")
    private val numericEntity = Regex("""&#(?:x([0-9a-fA-F]+)|(\d+));""")
    private val spaces = Regex("""[ \t]+""")
    private val blankLines = Regex("""\n{3,}""")
    private val placeholder = Regex("""\u0000(\d+)\u0000""")

    /** 页面里没有 `markdown-body` 正文容器时返回空字符串。 */
    fun extractMarkdown(html: String): String {
        if (html.isBlank()) return ""
        val body = extractBodyHtml(html) ?: return ""
        return toMarkdown(body)
    }

    /** 找到第一个 `class` 含 `markdown-body` 的 `<div>`，按 `<div>` 嵌套层数取到配对的 `</div>`。 */
    internal fun extractBodyHtml(html: String): String? {
        val marker = "markdown-body"
        var searchFrom = 0
        while (true) {
            val classIndex = indexOfIgnoreCase(html, marker, searchFrom)
            if (classIndex < 0) return null
            val tagStart = indexOfLastIgnoreCase(html, "<div", classIndex)
            val tagEnd = html.indexOf('>', classIndex)
            if (tagStart < 0 || tagEnd < 0) return null
            val tag = html.substring(tagStart, tagEnd + 1)
            val isOpeningDiv = tag.contains(marker, ignoreCase = true) && !tag.startsWith("</")
            if (isOpeningDiv) {
                val contentStart = tagEnd + 1
                var depth = 1
                var pos = contentStart
                while (pos < html.length) {
                    val nextOpen = indexOfIgnoreCase(html, "<div", pos)
                    val nextClose = indexOfIgnoreCase(html, "</div", pos)
                    if (nextClose < 0) return null
                    if (nextOpen in 0 until nextClose) {
                        depth++
                        pos = nextOpen + 4
                    } else {
                        depth--
                        if (depth == 0) return html.substring(contentStart, nextClose)
                        pos = nextClose + 5
                    }
                }
                return null
            }
            searchFrom = classIndex + marker.length
        }
    }

    /** 把 GitHub 渲染后的 HTML 片段转成 Markdown（保留标题、条目、段落与常见行内标记）。 */
    internal fun toMarkdown(bodyHtml: String): String {
        var text = bodyHtml.replace("\r\n", "\n").replace('\r', '\n')
        // 先把已经转换好的块存起来，避免最后的标签清理误伤正文里解码出来的 `<` / `>` 字符。
        val parts = mutableListOf<String>()
        fun stash(markdown: String): String {
            parts += markdown
            return "\u0000${parts.lastIndex}\u0000"
        }
        text = headingTag.replace(text) { match ->
            val level = match.groupValues[1].toInt()
            val content = cleanHtmlInline(match.groupValues[2])
            if (content.isEmpty()) "" else stash("\n\n${"#".repeat(level)} $content\n\n")
        }
        text = listItemTag.replace(text) { match ->
            val content = cleanHtmlInline(match.groupValues[1])
            if (content.isEmpty()) "" else stash("\n- $content\n")
        }
        text = paragraphTag.replace(text) { match ->
            val content = cleanHtmlInline(match.groupValues[1])
            if (content.isEmpty()) "" else stash("\n\n$content\n\n")
        }
        text = lineBreakTag.replace(text) { stash("\n") }
        text = cleanHtmlInline(text)
        text = placeholder.replace(text) { match ->
            parts.getOrElse(match.groupValues[1].toInt()) { "" }
        }
        return text.replace(blankLines, "\n\n").trim()
    }

    private fun cleanHtmlInline(raw: String): String {
        var text = raw
        text = imageTag.replace(text) { tag ->
            val alt = altAttr.find(tag.value)?.groupValues?.get(1).orEmpty()
            if (alt.isEmpty()) "" else alt
        }
        text = linkTag.replace(text) { match ->
            val href = match.groupValues[1].trim()
            val label = cleanHtmlInline(match.groupValues[2])
            if (href.isEmpty() || label.isEmpty() || label == href) label else "[$label]($href)"
        }
        text = strongTag.replace(text) { match ->
            val inner = cleanHtmlInline(match.groupValues[1])
            if (inner.isEmpty()) "" else "**$inner**"
        }
        text = emphasisTag.replace(text) { match ->
            val inner = cleanHtmlInline(match.groupValues[1])
            if (inner.isEmpty()) "" else "*$inner*"
        }
        text = codeTag.replace(text) { match ->
            val inner = cleanHtmlInline(match.groupValues[1])
            if (inner.isEmpty()) "" else "`$inner`"
        }
        text = lineBreakTag.replace(text, "\n")
        text = anyTag.replace(text, "")
        text = decodeEntities(text)
        return text.replace(spaces, " ").trim()
    }

    private fun decodeEntities(text: String): String {
        var out = numericEntity.replace(text) { match ->
            val code = match.groupValues[1].takeIf { it.isNotEmpty() }?.toIntOrNull(16)
                ?: match.groupValues[2].toIntOrNull()
            if (code != null && code > 0) String(Character.toChars(code)) else match.value
        }
        out = out.replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
        return out
    }

    private fun indexOfIgnoreCase(text: String, target: String, fromIndex: Int): Int {
        if (fromIndex < 0) return -1
        val index = text.indexOf(target, fromIndex, ignoreCase = true)
        return index
    }

    private fun indexOfLastIgnoreCase(text: String, target: String, beforeIndex: Int): Int {
        var index = text.lastIndexOf(target, beforeIndex, ignoreCase = true)
        return index
    }
}
