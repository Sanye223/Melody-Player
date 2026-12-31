package com.melody.player.data.lyrics

import com.melody.player.data.model.LyricBackground
import com.melody.player.data.model.LyricLine
import com.melody.player.data.model.LyricWord
import com.melody.player.data.model.Lyrics
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.ErrorHandler
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max

/**
 * AMLL TTML 逐字歌词解析器（纯 JVM，可在单元测试里直接跑）。
 *
 * 只解析本 App 需要的主干结构：
 * - `<p begin end>` 行，`<span begin end>` 逐字 / 逐词音节；
 * - 行内 `ttm:role="x-translation"`（翻译）、`x-roman`（音译 / 罗马音）、`x-bg`（背景和声，可逐字）；
 * - `<head>` 里 iTunesMetadata 风格的 `<translations>` / `<transliterations>`（按 `for` = `itunes:key` 关联）；
 * - `tts:ruby` 注音：只取 base 文本，用注音音节的起止时间作为该字的时长；
 * - 没有逐字 span 时退化为行级歌词（[LyricLine.words] 为空）。
 *
 * 安全：DOM 解析前拒绝 `<!DOCTYPE` / `<!ENTITY`，并尽量关闭外部实体；
 * 解析失败、根节点不是 `<tt>`、没有任何有效行时返回 null，由调用方回退到其它歌词源。
 */
object TtmlParser {

    private val UNSAFE_XML = Regex("(?i)<!\\s*(DOCTYPE|ENTITY)")
    private val WHITESPACE = Regex("\\s+")
    private val LINE_BREAKS = Regex("[\\r\\n\\t]+")

    /** 文本看起来是不是 TTML：有 `<tt` 根标签，且带 TTML 命名空间或闭合标签。 */
    fun canParse(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val head = text.take(4096)
        return head.contains("<tt") &&
            (text.contains("http://www.w3.org/ns/ttml") || text.contains("</tt>"))
    }

    /** 解析 TTML 文本；失败或没有有效歌词时返回 null。 */
    fun parse(text: String?): Lyrics? {
        if (text.isNullOrBlank() || !canParse(text)) return null
        if (UNSAFE_XML.containsMatchIn(text)) return null
        val document = parseDocument(text) ?: return null
        val root = document.documentElement ?: return null
        if (root.localNameOrName() != "tt") return null
        val body = directChildren(root).firstOrNull { it.localNameOrName() == "body" }
            ?: descendants(root).firstOrNull { it.localNameOrName() == "body" }
            ?: return null
        val head = directChildren(root).firstOrNull { it.localNameOrName() == "head" }
        val metadata = parseHeadMetadata(head)
        val lines = ArrayList<LyricLine>()
        for (element in listOf(body) + descendants(body)) {
            if (element.localNameOrName() != "p") continue
            val line = parseParagraph(element, metadata) ?: continue
            lines += line
        }
        if (lines.isEmpty()) return null
        lines.sortBy { it.timeMs }
        return Lyrics(lines = lines, synced = true)
    }

    /**
     * 解析 TTML 的 `begin` / `end` / `dur` 时间值。
     * 支持规范里的三种格式：`ss(.xxx)`、`mm:ss(.xxx)`、`hh:mm:ss(.xxx)`，分隔符只能是半角冒号。
     */
    fun parseTimeMs(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        val parts = value.split(':')
        if (parts.size !in 1..3) return null
        val secondsPart = parts.last()
        val seconds: Long
        var fractionMs = 0L
        val dot = secondsPart.indexOf('.')
        if (dot >= 0) {
            val secStr = secondsPart.substring(0, dot)
            val fracStr = secondsPart.substring(dot + 1)
            if (secStr.isEmpty() || fracStr.isEmpty()) return null
            if (!secStr.all { it.isDigit() } || !fracStr.all { it.isDigit() }) return null
            seconds = secStr.toLongOrNull() ?: return null
            fractionMs = (fracStr + "000").take(3).toLongOrNull() ?: return null
        } else {
            if (secondsPart.isEmpty() || !secondsPart.all { it.isDigit() }) return null
            seconds = secondsPart.toLongOrNull() ?: return null
        }
        val minutes = if (parts.size >= 2) {
            val s = parts[parts.size - 2]
            if (s.isEmpty() || !s.all { it.isDigit() }) return null
            s.toLongOrNull() ?: return null
        } else {
            0L
        }
        val hours = if (parts.size == 3) {
            val s = parts[0]
            if (s.isEmpty() || !s.all { it.isDigit() }) return null
            s.toLongOrNull() ?: return null
        } else {
            0L
        }
        return ((hours * 3600L + minutes * 60L + seconds) * 1000L + fractionMs)
    }

    // ------------------------------------------------------------------ 行解析

    private fun parseParagraph(p: Element, meta: HeadMeta): LyricLine? {
        val begin = parseTimeMs(attr(p, "begin")) ?: return null
        val paragraphEnd = parseTimeMs(attr(p, "end"))
        val agent = attr(p, "agent")?.takeIf { it.isNotBlank() }
        val itunesKey = attr(p, "key")?.takeIf { it.isNotBlank() }

        val words = ArrayList<LyricWord>()
        val backgrounds = ArrayList<LyricBackground>()
        val inlineTranslations = ArrayList<Pair<String, String>>()
        val inlineRomans = ArrayList<String>()
        val looseText = StringBuilder()
        var pendingSpace = StringBuilder()

        fun attachPendingToPrevious() {
            if (pendingSpace.isEmpty()) return
            if (words.isNotEmpty()) {
                val lastIdx = words.lastIndex
                val last = words[lastIdx]
                words[lastIdx] = last.copy(text = last.text + pendingSpace.toString())
            }
            pendingSpace = StringBuilder()
        }

        fun addWord(word: LyricWord) {
            if (word.text.isBlank()) return
            attachPendingToPrevious()
            words += word
        }

        for (node in childNodes(p)) {
            when (node.nodeType) {
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                    val raw = node.nodeValue.orEmpty()
                    if (raw.isEmpty()) continue
                    if (raw.isBlank()) {
                        // 只保留同一行内的空格；换行 / 缩进属于格式化空白，按规范丢弃
                        if (!raw.contains('\n') && !raw.contains('\r') && !raw.contains('\t')) {
                            pendingSpace.append(raw)
                        }
                    } else {
                        looseText.append(WHITESPACE.replace(raw, " "))
                    }
                }

                Node.ELEMENT_NODE -> {
                    val el = node as Element
                    when (attr(el, "role")) {
                        "x-translation" -> {
                            val value = el.textContent?.trim().orEmpty()
                            if (value.isNotEmpty()) {
                                inlineTranslations += attr(el, "lang").orEmpty() to value
                            }
                        }
                        "x-roman" -> {
                            val value = el.textContent?.trim().orEmpty()
                            if (value.isNotEmpty()) inlineRomans += value
                        }
                        "x-bg" -> parseBackground(el)?.let { backgrounds += it }
                        else -> {
                            val ruby = attr(el, "ruby")
                            if (ruby == "container") {
                                parseRubyContainer(el)?.let { addWord(it) }
                            } else if (ruby == null) {
                                val start = parseTimeMs(attr(el, "begin"))
                                if (start != null) {
                                    val end = parseTimeMs(attr(el, "end")) ?: start
                                    val rawText = cleanSpanText(plainText(el))
                                    if (rawText.isNotBlank()) {
                                        addWord(LyricWord(start, max(end, start), rawText))
                                    }
                                } else {
                                    val plain = plainText(el)
                                    if (plain.isNotBlank()) looseText.append(WHITESPACE.replace(plain, " "))
                                }
                            }
                        }
                    }
                }
            }
        }

        val translated = pickLocalized(inlineTranslations)
            ?: pickLocalized(itunesKey?.let { meta.translations[it] })
        val roman = inlineRomans.firstOrNull()
            ?: itunesKey?.let { meta.transliterations[it]?.firstOrNull()?.second }

        if (words.isNotEmpty()) {
            trimOuterWhitespace(words)
            if (words.isEmpty()) return null
            val text = words.joinToString("") { it.text }
            if (text.isBlank()) return null
            val lineEnd = paragraphEnd ?: words.maxOf { it.endMs }
            return LyricLine(
                timeMs = begin,
                text = text,
                endMs = max(lineEnd, begin),
                words = words.toList(),
                translation = translated,
                roman = roman,
                backgrounds = backgrounds.toList(),
                agent = agent,
            )
        }

        val plain = WHITESPACE.replace(looseText.toString(), " ").trim()
        if (plain.isEmpty()) return null
        val lineEnd = paragraphEnd ?: begin
        return LyricLine(
            timeMs = begin,
            text = plain,
            endMs = max(lineEnd, begin),
            translation = translated,
            roman = roman,
            backgrounds = backgrounds.toList(),
            agent = agent,
        )
    }

    private fun parseBackground(el: Element): LyricBackground? {
        val words = ArrayList<LyricWord>()
        val loose = StringBuilder()
        var translation: String? = null
        var roman: String? = null
        var pending = StringBuilder()

        fun attachPending() {
            if (pending.isEmpty()) return
            if (words.isNotEmpty()) {
                val lastIdx = words.lastIndex
                words[lastIdx] = words[lastIdx].copy(text = words[lastIdx].text + pending.toString())
            }
            pending = StringBuilder()
        }

        for (node in childNodes(el)) {
            when (node.nodeType) {
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                    val raw = node.nodeValue.orEmpty()
                    if (raw.isEmpty()) continue
                    if (raw.isBlank()) {
                        if (!raw.contains('\n') && !raw.contains('\r') && !raw.contains('\t')) {
                            pending.append(raw)
                        }
                    } else {
                        loose.append(WHITESPACE.replace(raw, " "))
                    }
                }

                Node.ELEMENT_NODE -> {
                    val child = node as Element
                    when (attr(child, "role")) {
                        "x-translation" -> translation = child.textContent?.trim().orEmpty()
                        "x-roman" -> roman = child.textContent?.trim().orEmpty()
                        "x-bg" -> Unit
                        else -> {
                            val ruby = attr(child, "ruby")
                            if (ruby == "container") {
                                parseRubyContainer(child)?.let { word ->
                                    if (word.text.isNotBlank()) {
                                        attachPending()
                                        words += word
                                    }
                                }
                            } else if (ruby == null) {
                                val start = parseTimeMs(attr(child, "begin"))
                                if (start != null) {
                                    val end = parseTimeMs(attr(child, "end")) ?: start
                                    val text = cleanSpanText(plainText(child))
                                    if (text.isNotBlank()) {
                                        attachPending()
                                        words += LyricWord(start, max(end, start), text)
                                    }
                                } else {
                                    val plain = plainText(child)
                                    if (plain.isNotBlank()) loose.append(WHITESPACE.replace(plain, " "))
                                }
                            }
                        }
                    }
                }
            }
        }

        trimOuterWhitespace(words)
        val text = if (words.isNotEmpty()) {
            words.joinToString("") { it.text }
        } else {
            WHITESPACE.replace(loose.toString(), " ").trim()
        }
        if (text.isEmpty()) return null
        val start = parseTimeMs(attr(el, "begin")) ?: words.minOfOrNull { it.startMs } ?: -1L
        val end = parseTimeMs(attr(el, "end")) ?: words.maxOfOrNull { it.endMs } ?: -1L
        return LyricBackground(
            startMs = start,
            endMs = end,
            text = text,
            words = words.toList(),
            translation = translation?.takeIf { it.isNotBlank() },
            roman = roman?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * `<span tts:ruby="container">`：base 文本是没有时间戳的主文本，时间取内部
     * `textContainer` 下带 begin/end 的注音音节；返回一个音节。
     */
    private fun parseRubyContainer(el: Element): LyricWord? {
        val base = directChildren(el).firstOrNull { attr(it, "ruby") == "base" }
        val textContainer = directChildren(el).firstOrNull { attr(it, "ruby") == "textContainer" }
        val timed = descendants(textContainer ?: el).filter { parseTimeMs(attr(it, "begin")) != null }
        val baseText = base?.let { plainText(it).trim() }.orEmpty()
        if (timed.isEmpty()) {
            val start = parseTimeMs(attr(el, "begin")) ?: return null
            val end = parseTimeMs(attr(el, "end")) ?: start
            val text = baseText.ifEmpty { plainText(el).trim() }
            if (text.isEmpty()) return null
            return LyricWord(start, max(end, start), text)
        }
        val start = timed.mapNotNull { parseTimeMs(attr(it, "begin")) }.minOrNull() ?: return null
        val end = timed.mapNotNull {
            parseTimeMs(attr(it, "end")) ?: parseTimeMs(attr(it, "begin"))
        }.maxOrNull() ?: start
        val text = baseText.ifEmpty { timed.joinToString("") { plainText(it) } }.trim()
        if (text.isEmpty()) return null
        return LyricWord(start, max(end, start), text)
    }

    // ------------------------------------------------------------------ head 元数据

    private data class HeadMeta(
        val translations: Map<String, List<Pair<String, String>>> = emptyMap(),
        val transliterations: Map<String, List<Pair<String, String>>> = emptyMap(),
    )

    private fun parseHeadMetadata(head: Element?): HeadMeta {
        if (head == null) return HeadMeta()
        val translations = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        val transliterations = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        for (el in descendants(head)) {
            val name = el.localNameOrName()
            if (name != "translation" && name != "transliteration") continue
            val lang = attr(el, "lang").orEmpty()
            val target = if (name == "translation") translations else transliterations
            for (child in directChildren(el)) {
                if (child.localNameOrName() != "text") continue
                val key = attr(child, "for")?.takeIf { it.isNotBlank() } ?: continue
                val value = plainText(child).trim()
                if (value.isEmpty()) continue
                target.getOrPut(key) { ArrayList() } += lang to value
            }
        }
        return HeadMeta(translations, transliterations)
    }

    /** 翻译优先中文（zh / zh-Hans / zh-CN …），否则取第一条。 */
    private fun pickLocalized(entries: List<Pair<String, String>>?): String? {
        if (entries.isNullOrEmpty()) return null
        val zh = entries.firstOrNull { it.first.lowercase().startsWith("zh") }
        return (zh ?: entries.first()).second.takeIf { it.isNotBlank() }
    }

    // ------------------------------------------------------------------ DOM 工具

    private fun parseDocument(text: String): Document? = runCatching {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { factory.isExpandEntityReferences = false }
        val builder = factory.newDocumentBuilder()
        builder.setErrorHandler(object : ErrorHandler {
            override fun warning(exception: SAXParseException) = Unit
            override fun error(exception: SAXParseException) {
                throw exception
            }

            override fun fatalError(exception: SAXParseException) {
                throw exception
            }
        })
        builder.parse(InputSource(StringReader(text)))
    }.getOrNull()

    private fun childNodes(element: Element): List<Node> {
        val list = element.childNodes ?: return emptyList()
        val out = ArrayList<Node>(list.length)
        for (i in 0 until list.length) list.item(i)?.let { out += it }
        return out
    }

    private fun directChildren(element: Element): List<Element> =
        childNodes(element).filter { it.nodeType == Node.ELEMENT_NODE }.map { it as Element }

    private fun descendants(element: Element): List<Element> {
        val out = ArrayList<Element>()
        fun walk(current: Element) {
            for (child in directChildren(current)) {
                out += child
                walk(child)
            }
        }
        walk(element)
        return out
    }

    /**
     * 按本地名取属性：`ttm:role` → `role`、`xml:lang` → `lang`、`itunes:key` → `key` 等。
     * 不同歌词文件的前缀可能不同，按本地名匹配更稳。
     */
    private fun attr(element: Element, localName: String): String? {
        val attrs = element.attributes ?: return null
        for (i in 0 until attrs.length) {
            val attribute = attrs.item(i) ?: continue
            val name = attribute.localName ?: attribute.nodeName?.substringAfter(':')
            if (name != null && name.equals(localName, ignoreCase = true)) {
                return attribute.nodeValue
            }
        }
        return null
    }

    private fun Element.localNameOrName(): String = localName ?: nodeName.substringAfter(':')

    /**
     * 只取主文本：跳过翻译 / 音译 / 背景和声以及 ruby 的注音部分，保留普通文本。
     */
    private fun plainText(element: Element): String {
        val sb = StringBuilder()
        fun walk(node: Node) {
            when (node.nodeType) {
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> sb.append(node.nodeValue.orEmpty())
                Node.ELEMENT_NODE -> {
                    val el = node as Element
                    val role = attr(el, "role")
                    if (role == "x-translation" || role == "x-roman" || role == "x-bg") return
                    val ruby = attr(el, "ruby")
                    if (ruby == "textContainer" || ruby == "text") return
                    for (child in childNodes(el)) walk(child)
                }
            }
        }
        walk(element)
        return sb.toString()
    }

    private fun cleanSpanText(raw: String): String =
        if (raw.contains('\n') || raw.contains('\r') || raw.contains('\t')) {
            LINE_BREAKS.replace(raw, " ")
        } else {
            raw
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
