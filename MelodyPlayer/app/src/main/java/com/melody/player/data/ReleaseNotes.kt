package com.melody.player.data

/** 更新弹窗里的一块发布说明内容。 */
sealed interface ReleaseNoteBlock {
    data class Heading(val text: String) : ReleaseNoteBlock
    data class Bullet(val text: String) : ReleaseNoteBlock
    data class Paragraph(val text: String) : ReleaseNoteBlock
}

/**
 * 把 GitHub Release 的 Markdown 正文（`body`）整理成更新弹窗可展示的块列表。
 *
 * 本仓库的发布说明（`tools/release-notes/<version>.md`）固定包含开头简介、
 * `## <版本> 更新` 小节，以及「安装 / 文档 / 致谢」等与更新内容无关的小节。
 * 解析时优先只取「更新」小节；找不到该小节时保留除安装 / 文档 / 致谢等附加小节外的全部内容。
 * 行内 Markdown（粗体、行内代码、链接、图片）会被还原为纯文本；纯 JVM 实现，便于单测。
 */
object ReleaseNotesParser {

    private data class Section(val heading: String?, val lines: List<String>)

    private val h2Heading = Regex("^##\\s+(.+?)\\s*#*$")
    private val h3Heading = Regex("^#{3,6}\\s+(.+?)\\s*#*$")
    private val bulletLine = Regex("^[-*+]\\s+(.+)$")
    private val orderedLine = Regex("^\\d+[.)]\\s+(.+)$")
    private val horizontalRule = Regex("^([-*_])\\1{2,}$")
    private val image = Regex("!\\[([^\\]]*)\\]\\([^)]*\\)")
    private val link = Regex("\\[([^\\]]*)\\]\\(([^)]*)\\)")
    private val boldStars = Regex("\\*\\*(.+?)\\*\\*")
    private val boldUnderscores = Regex("__(.+?)__")
    private val inlineCode = Regex("`([^`]+)`")
    private val italicStars = Regex("(?<!\\*)\\*([^*\\n]+)\\*(?!\\*)")
    private val italicUnderscores = Regex("(?<!_)_([^_\\n]+)_(?!_)")
    private val codePlaceholder = Regex("\u0000(\\d+)\u0000")

    private val updateHeadingKeywords = listOf("更新", "update", "what's new", "whats new")
    private val auxiliaryHeadingKeywords = listOf(
        "安装", "下载", "文档", "致谢", "许可",
        "install", "download", "doc", "credit", "acknowledg", "licen",
    )

    /** 解析发布说明正文；正文为空或只有附加小节时返回空列表。 */
    fun parse(body: String): List<ReleaseNoteBlock> {
        if (body.isBlank()) return emptyList()
        val normalized = body.replace("\r\n", "\n").replace('\r', '\n')
        val sections = splitSections(normalized.split('\n'))
        val hasHeadings = sections.any { it.heading != null }
        val updateSections = sections.filter { it.heading != null && isUpdateHeading(it.heading) }
        val chosen = when {
            updateSections.isNotEmpty() -> updateSections
            hasHeadings -> sections.filter {
                it.heading != null && !isAuxiliaryHeading(it.heading)
            }
            else -> sections
        }
        val blocks = mutableListOf<ReleaseNoteBlock>()
        chosen.forEach { section -> blocks += parseBlocks(section.lines) }
        return blocks
    }

    /** 清理行内 Markdown：图片 / 链接只保留可见文字，去掉粗体、斜体与行内代码标记。 */
    internal fun cleanInline(raw: String): String {
        var text = raw.trim()
        // 先把行内代码整段收起来：代码里的下划线 / 星号（如 player_action_buttons）不是斜体标记。
        val codeSpans = mutableListOf<String>()
        text = inlineCode.replace(text) { match ->
            codeSpans += match.groupValues[1]
            "\u0000${codeSpans.lastIndex}\u0000"
        }
        text = image.replace(text) { match ->
            val alt = match.groupValues[1].trim()
            if (alt.isEmpty()) "" else alt
        }
        text = link.replace(text) { match ->
            val label = match.groupValues[1].trim()
            val url = match.groupValues[2].trim()
            when {
                label.isEmpty() -> url
                url.isEmpty() || label == url -> label
                else -> label
            }
        }
        text = boldStars.replace(text) { it.groupValues[1] }
        text = boldUnderscores.replace(text) { it.groupValues[1] }
        text = italicStars.replace(text) { it.groupValues[1] }
        text = italicUnderscores.replace(text) { it.groupValues[1] }
        text = text.replace(Regex("\\s+"), " ")
        text = codePlaceholder.replace(text) { match ->
            codeSpans.getOrElse(match.groupValues[1].toInt()) { "" }
        }
        return text.trim()
    }

    private fun splitSections(lines: List<String>): List<Section> {
        val sections = mutableListOf<Section>()
        var heading: String? = null
        val content = mutableListOf<String>()
        for (raw in lines) {
            val trimmed = raw.trim()
            val match = h2Heading.matchEntire(trimmed)
            if (match != null) {
                sections += Section(heading, content.toList())
                heading = cleanInline(match.groupValues[1])
                content.clear()
            } else {
                content += raw
            }
        }
        sections += Section(heading, content.toList())
        return sections
    }

    private fun isUpdateHeading(heading: String): Boolean {
        val lower = heading.lowercase()
        return updateHeadingKeywords.any { it in lower }
    }

    private fun isAuxiliaryHeading(heading: String): Boolean {
        val lower = heading.lowercase()
        return auxiliaryHeadingKeywords.any { it in lower }
    }

    private fun parseBlocks(lines: List<String>): List<ReleaseNoteBlock> {
        val blocks = mutableListOf<ReleaseNoteBlock>()
        val paragraph = mutableListOf<String>()

        fun flushParagraph() {
            if (paragraph.isEmpty()) return
            val text = cleanInline(paragraph.joinToString(" "))
            if (text.isNotEmpty()) blocks += ReleaseNoteBlock.Paragraph(text)
            paragraph.clear()
        }

        for (raw in lines) {
            var line = raw.trim()
            if (line.startsWith(">")) line = line.removePrefix(">").trim()
            when {
                line.isEmpty() -> flushParagraph()
                horizontalRule.matches(line) -> flushParagraph()
                h3Heading.matches(line) -> {
                    flushParagraph()
                    val heading = cleanInline(h3Heading.matchEntire(line)!!.groupValues[1])
                    if (heading.isNotEmpty()) blocks += ReleaseNoteBlock.Heading(heading)
                }
                bulletLine.matches(line) -> {
                    flushParagraph()
                    val text = cleanInline(bulletLine.matchEntire(line)!!.groupValues[1])
                    if (text.isNotEmpty()) blocks += ReleaseNoteBlock.Bullet(text)
                }
                orderedLine.matches(line) -> {
                    flushParagraph()
                    val text = cleanInline(orderedLine.matchEntire(line)!!.groupValues[1])
                    if (text.isNotEmpty()) blocks += ReleaseNoteBlock.Bullet(text)
                }
                line.startsWith("# ") -> flushParagraph()
                else -> paragraph += line
            }
        }
        flushParagraph()
        return blocks
    }
}
