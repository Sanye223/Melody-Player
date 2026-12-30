package com.melody.player.ui.i18n

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import java.util.Locale

/**
 * 运行时多语言引擎（不依赖 Activity 重建）。
 *
 * 设计要点：
 * - 源语言固定为简体中文（`zh-CN`），翻译资源是 `assets/i18n/<tag>.json` 的扁平
 *   `{"源中文字符串": "译文"}` 映射，键是**运行时字符串值**（`\n` 等转义已解码）。
 * - `auto` 按系统 Locale 匹配受支持语言；未匹配时回退英文。
 * - 支持模板文案：源码里 `"共 $queueSize 首"`、`"还剩 ${expr}"` 这类字符串的键保留
 *   `$name` / `${expr}` 占位符，运行时按“整句直查 → 整句模板匹配 → 片段组合”的顺序翻译，
 *   所以 `formatSummary`、`sleepTimerSummary` 之类拼出来的文案也能翻。
 * - 任意资源缺失、JSON 损坏、未调用 [init] 时都静默回退到源字符串，绝不崩溃。
 * - 切换语言只更新 [currentTag] 这个 Compose 状态；读取它的 `Text` 会重组，无需重启 Activity。
 */
object AppLanguage {

    /** 跟随系统。 */
    const val LANGUAGE_AUTO = "auto"

    /** 源语言（简体中文），不需要翻译资源。 */
    const val SOURCE_TAG = "zh-CN"

    /** 系统语言不受支持时的回退语言。 */
    private const val FALLBACK_TAG = "en"

    private const val ASSET_DIR = "i18n"

    /** 模板占位符递归翻译的最大深度（只对消息型占位符生效）。 */
    private const val MAX_DEPTH = 4

    private val current = mutableStateOf(SOURCE_TAG)

    /**
     * 当前**生效**的语言标签（解析过 `auto` 后的值，例如 `"en"` / `"zh-TW"` / `"zh-CN"`）。
     *
     * 在 `@Composable` 中读取 `AppLanguage.currentTag.value` 即可订阅语言变化；
     * 一般不需要直接读它，[LocalizedText] 包装的 `Text` 已经完成了订阅。
     */
    val currentTag: State<String> get() = current

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activePack: LanguagePack = LanguagePack.EMPTY

    private val rawMaps = HashMap<String, Map<String, String>>()
    private val packs = HashMap<String, LanguagePack>()

    /**
     * 在 `Application.onCreate` 里调用一次。
     *
     * 会按系统语言先解析一次 `auto`，这样首帧就是正确的语言；随后 AppRoot 拿到用户设置后
     * 再调用 [setLanguage] 即可覆盖。
     */
    fun init(context: Context) {
        appContext = context.applicationContext ?: context
        setLanguage(LANGUAGE_AUTO)
    }

    /**
     * 设置应用语言，`tag` 取 `auto` 或受支持标签：
     * `zh-CN` / `zh-TW` / `en` / `ja` / `ko` / `es` / `fr` / `de`。
     *
     * 允许传入 `zh_tw`、`en-US` 之类的变体（会归一化）；无法识别的值按 `auto` 处理。
     * 在 Compose 中建议放在 `LaunchedEffect(language)` 里调用，避免在组合期间写状态。
     */
    fun setLanguage(tag: String) {
        val effective = resolveTag(tag)
        val pack = ensurePack(effective)
        activePack = pack
        if (current.value != effective) current.value = effective
    }

    /**
     * 把一段源中文文案翻译成当前语言。
     *
     * - 命中当前语言译文时返回译文；
     * - 未命中、非中文、未初始化或资源不可用时原样返回 [source]；
     * - 含 `$name` / `${expr}` 的模板串按运行时值匹配；以 ` · ` 开头/结尾或 `，` 结尾的
     *   “片段键”可与其它片段组合翻译（详见 tools/i18n/README.md）。
     */
    fun translate(source: String): String {
        // 先读 Compose 状态：保证在组合中调用翻译的 Text 能订阅语言切换。
        val tag = current.value
        if (tag == SOURCE_TAG || source.isEmpty() || !containsCjk(source)) return source
        val pack = activePack.let { if (it.tag == tag) it else ensurePack(tag) }
        if (pack.isEmpty) return source
        return translateInternal(source, pack, 0, HashSet())
    }

    // ------------------------------------------------------------------
    // 语言标签解析
    // ------------------------------------------------------------------

    private fun resolveTag(tag: String): String = normalizeTag(tag) ?: detectSystemTag()

    /** 把用户/设置传入的标签归一化为受支持标签；`auto` 或无法识别时返回 null。 */
    internal fun normalizeTag(tag: String): String? {
        val trimmed = tag.trim()
        if (trimmed.isEmpty() || trimmed.equals(LANGUAGE_AUTO, ignoreCase = true)) return null
        val lower = trimmed.lowercase(Locale.ROOT).replace('_', '-')
        return when {
            lower == "zh" || lower == "zh-cn" || lower == "zh-hans" || lower == "zh-sg" ||
                lower.startsWith("zh-hans-") -> "zh-CN"

            lower == "zh-tw" || lower == "zh-hk" || lower == "zh-mo" || lower == "zh-hant" ||
                lower.startsWith("zh-hant-") -> "zh-TW"

            lower == "en" || lower.startsWith("en-") -> "en"
            lower == "ja" || lower.startsWith("ja-") -> "ja"
            lower == "ko" || lower.startsWith("ko-") -> "ko"
            lower == "es" || lower.startsWith("es-") -> "es"
            lower == "fr" || lower.startsWith("fr-") -> "fr"
            lower == "de" || lower.startsWith("de-") -> "de"
            else -> null
        }
    }

    private fun detectSystemTag(): String {
        val ctx = appContext
        val locale: Locale = if (ctx != null) {
            val locales = ctx.resources.configuration.locales
            if (locales.isEmpty) Locale.getDefault() else locales[0]
        } else {
            Locale.getDefault()
        }
        return tagForLocale(locale) ?: FALLBACK_TAG
    }

    /** 系统 Locale → 受支持标签；未匹配返回 null。 */
    internal fun tagForLocale(locale: Locale): String? =
        when (locale.language.lowercase(Locale.ROOT)) {
            "zh" -> {
                val script = locale.script
                val country = locale.country.uppercase(Locale.ROOT)
                when {
                    script.equals("Hant", ignoreCase = true) -> "zh-TW"
                    script.equals("Hans", ignoreCase = true) -> "zh-CN"
                    country == "TW" || country == "HK" || country == "MO" -> "zh-TW"
                    else -> "zh-CN"
                }
            }

            "en" -> "en"
            "ja" -> "ja"
            "ko" -> "ko"
            "es" -> "es"
            "fr" -> "fr"
            "de" -> "de"
            else -> null
        }

    // ------------------------------------------------------------------
    // 资源加载（缺文件 / 坏 JSON 都不崩）
    // ------------------------------------------------------------------

    private fun ensurePack(tag: String): LanguagePack {
        if (tag == SOURCE_TAG) return LanguagePack.EMPTY
        synchronized(packs) {
            packs[tag]?.let { return it }
            // en 与 zh-* 不拿英文做底：中文用户缺词条时回退简体中文；其它语言缺词条时回退英文。
            val base = if (tag == "en" || tag.startsWith("zh-")) emptyMap() else loadRaw("en")
            val own = loadRaw(tag)
            val merged = LinkedHashMap<String, String>(base.size + own.size)
            merged.putAll(base)
            merged.putAll(own)
            val pack = LanguagePack.compile(tag, merged)
            packs[tag] = pack
            return pack
        }
    }

    private fun loadRaw(tag: String): Map<String, String> {
        synchronized(rawMaps) {
            rawMaps[tag]?.let { return it }
            val ctx = appContext ?: return emptyMap()
            val parsed: Map<String, String> = try {
                val text = ctx.assets.open("$ASSET_DIR/$tag.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val obj = JSONObject(text)
                val out = LinkedHashMap<String, String>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = obj.optString(key, "")
                    if (value.isNotEmpty()) out[key] = value
                }
                out
            } catch (e: Exception) {
                // 文件缺失、JSON 损坏、读取出错：当作没有译文，回退源字符串。
                emptyMap()
            }
            rawMaps[tag] = parsed
            return parsed
        }
    }

    // ------------------------------------------------------------------
    // 翻译核心
    // ------------------------------------------------------------------

    private fun translateInternal(
        source: String,
        pack: LanguagePack,
        depth: Int,
        visiting: MutableSet<String>,
    ): String {
        if (source.isEmpty() || !containsCjk(source)) return source

        // 1) 整句精确命中（绝大多数静态文案走这里）。
        pack.exact[source]?.let { return it }

        // 2) 整句模板匹配（含 $name / ${expr} / printf 占位符的完整句子）。
        for (rule in pack.fullRules) {
            val match = rule.pattern.matchEntire(source) ?: continue
            return render(rule, match, pack, depth, visiting)
        }

        if (depth >= MAX_DEPTH) return source
        if (!visiting.add(source)) return source
        try {
            // 3) 片段组合：拆出「 · 空歌单」这类片段，其余整块再翻。
            translateComposite(source, pack, depth, visiting)?.let { return it }

            // 4) 数据源名前缀：如 "QQ音乐 · 稻香 - 周杰伦" → "QQ Music · 稻香 - 周杰伦"。
            translateLabelPrefix(source, pack)?.let { return it }

            // 5) 换行拼接的整段提示（如错误信息 + "\n" + 操作提示）：逐行翻译后重新拼接。
            if (source.contains('\n')) {
                val translated = source.split('\n').joinToString("\n") { line ->
                    if (line.isEmpty()) line else translateInternal(line, pack, depth + 1, visiting)
                }
                if (translated != source) return translated
            }

            return source
        } finally {
            visiting.remove(source)
        }
    }

    /** 在已命中的片段之间，把剩余整块按精确/模板/数据源前缀翻译。 */
    private fun translateChunk(
        chunk: String,
        pack: LanguagePack,
        depth: Int,
        visiting: MutableSet<String>,
    ): String {
        if (chunk.isEmpty() || !containsCjk(chunk)) return chunk
        pack.exact[chunk]?.let { return it }
        for (rule in pack.fullRules) {
            val match = rule.pattern.matchEntire(chunk) ?: continue
            return render(rule, match, pack, depth, visiting)
        }
        translateLabelPrefix(chunk, pack)?.let { return it }
        // 换行拼接的块：按行拆开分别翻译（整段已在上面的精确/模板里命中过）。
        if (chunk.contains('\n')) {
            val translated = chunk.split('\n').joinToString("\n") { line ->
                if (line.isEmpty()) line else translateChunk(line, pack, depth, visiting)
            }
            if (translated != chunk) return translated
        }
        return chunk
    }

    private fun translateComposite(
        source: String,
        pack: LanguagePack,
        depth: Int,
        visiting: MutableSet<String>,
    ): String? {
        val matches = findFragmentMatches(source, pack.fragmentRules)
        if (matches.isEmpty()) return null
        val sb = StringBuilder()
        var cursor = 0
        for (item in matches) {
            val start = item.match.range.first
            val end = item.match.range.last + 1
            if (start > cursor) {
                sb.append(translateChunk(source.substring(cursor, start), pack, depth, visiting))
            }
            sb.append(render(item.rule, item.match, pack, depth, visiting))
            cursor = end
        }
        if (cursor < source.length) {
            sb.append(translateChunk(source.substring(cursor), pack, depth, visiting))
        }
        return sb.toString()
    }

    private fun translateLabelPrefix(
        source: String,
        pack: LanguagePack,
    ): String? {
        for (prefix in pack.labelPrefixes) {
            val key = prefix.source
            if (source.length <= key.length + 3) continue
            if (!source.startsWith(key)) continue
            if (!source.startsWith(" · ", key.length)) continue
            // " · " 之后通常是歌名/艺人等用户数据（如 "QQ音乐 · 稻香 - 周杰伦"），原样保留。
            val rest = source.substring(key.length + 3)
            return prefix.translated + " · " + rest
        }
        return null
    }

    private class FragmentMatch(val rule: TemplateRule, val match: MatchResult)

    /**
     * 在 [source] 中从左到右找不重叠的片段匹配；同一位置取最长匹配。
     *
     * 片段键的判定见 [isFragmentKey]：以 ` · ` 开头/结尾，或以中文逗号等收尾。
     */
    private fun findFragmentMatches(
        source: String,
        rules: List<TemplateRule>,
    ): List<FragmentMatch> {
        if (rules.isEmpty()) return emptyList()
        val out = ArrayList<FragmentMatch>()
        var pos = 0
        while (pos < source.length) {
            var best: FragmentMatch? = null
            var bestEnd = -1
            for (rule in rules) {
                val match = rule.pattern.find(source, pos) ?: continue
                if (match.range.first != pos) continue
                if (match.range.last > bestEnd) {
                    bestEnd = match.range.last
                    best = FragmentMatch(rule, match)
                }
            }
            if (best != null) {
                out.add(best)
                pos = bestEnd + 1
            } else {
                pos++
            }
        }
        return out
    }

    /** 用译文里的占位符收集对应捕获组并渲染；名字相同优先，其次按出现顺序兜底。 */
    private fun render(
        rule: TemplateRule,
        match: MatchResult,
        pack: LanguagePack,
        depth: Int,
        visiting: MutableSet<String>,
    ): String {
        val sourceTokens = rule.sourceTokens
        val translationTokens = rule.translationTokens
        if (sourceTokens.isEmpty() || translationTokens.isEmpty()) return rule.translation
        val groups = match.groupValues
        val used = BooleanArray(sourceTokens.size)
        val sb = StringBuilder()
        var cursor = 0
        for (token in translationTokens) {
            sb.append(rule.translation, cursor, token.start)
            var index = -1
            for (i in sourceTokens.indices) {
                if (!used[i] && sourceTokens[i].name == token.name) {
                    index = i
                    break
                }
            }
            if (index < 0) {
                for (i in sourceTokens.indices) {
                    if (!used[i]) {
                        index = i
                        break
                    }
                }
            }
            if (index >= 0) {
                used[index] = true
                var value = groups.getOrNull(index + 1) ?: ""
                if (sourceTokens[index].recursive && value.isNotEmpty() && depth < MAX_DEPTH) {
                    value = translateInternal(value, pack, depth + 1, visiting)
                }
                sb.append(value)
            } else {
                sb.append(token.raw)
            }
            cursor = token.end
        }
        sb.append(rule.translation, cursor, rule.translation.length)
        return sb.toString()
    }

    // ------------------------------------------------------------------
    // 类型与解析工具
    // ------------------------------------------------------------------

    /**
     * 一个语言包（已合并回退语言）。
     *
     * @param exact 无占位符的整句静态映射
     * @param fullRules 含占位符的整句模板（按字面量长度降序，避免短模板抢先命中）
     * @param fragmentRules 可参与组合的片段规则（精确片段也在其中）
     * @param labelPrefixes 无占位符、可以后接 `" · "` 的数据源名/短标签
     */
    private class LanguagePack(
        val tag: String,
        val exact: Map<String, String>,
        val fullRules: List<TemplateRule>,
        val fragmentRules: List<TemplateRule>,
        val labelPrefixes: List<LabelPrefix>,
    ) {
        val isEmpty: Boolean get() = exact.isEmpty() && fullRules.isEmpty()

        companion object {
            val EMPTY = LanguagePack(SOURCE_TAG, emptyMap(), emptyList(), emptyList(), emptyList())

            fun compile(tag: String, map: Map<String, String>): LanguagePack {
                val exact = LinkedHashMap<String, String>()
                val fullRules = ArrayList<TemplateRule>()
                val fragmentRules = ArrayList<TemplateRule>()
                val labelPrefixes = ArrayList<LabelPrefix>()

                for ((key, translation) in map) {
                    if (key.isEmpty() || translation.isEmpty()) continue
                    val keyTokens = findPlaceholders(key)
                    val valueTokens = findPlaceholders(translation)
                    val fragment = isFragmentKey(key)

                    if (keyTokens.isEmpty()) {
                        exact[key] = translation
                        if (fragment) {
                            fragmentRules.add(
                                TemplateRule(
                                    sourceKey = key,
                                    translation = translation,
                                    pattern = Regex(Regex.escape(key)),
                                    sourceTokens = emptyList(),
                                    translationTokens = emptyList(),
                                    literalWeight = key.length,
                                )
                            )
                        } else {
                            labelPrefixes.add(LabelPrefix(key, translation))
                        }
                    } else {
                        // 占位符数量对不上的坏译文直接跳过：宁可不翻，也不能吞掉数字/变量。
                        if (valueTokens.size != keyTokens.size) continue
                        fullRules.add(
                            TemplateRule(
                                sourceKey = key,
                                translation = translation,
                                pattern = Regex(buildPattern(key, keyTokens, fragment = false)),
                                sourceTokens = keyTokens,
                                translationTokens = valueTokens,
                                literalWeight = literalWeight(key, keyTokens),
                            )
                        )
                        if (fragment) {
                            fragmentRules.add(
                                TemplateRule(
                                    sourceKey = key,
                                    translation = translation,
                                    pattern = Regex(buildPattern(key, keyTokens, fragment = true)),
                                    sourceTokens = keyTokens,
                                    translationTokens = valueTokens,
                                    literalWeight = literalWeight(key, keyTokens),
                                )
                            )
                        }
                    }
                }

                fullRules.sortByDescending { it.literalWeight }
                fragmentRules.sortByDescending { it.literalWeight }
                labelPrefixes.sortByDescending { it.source.length }
                return LanguagePack(tag, exact, fullRules, fragmentRules, labelPrefixes)
            }
        }
    }

    private class LabelPrefix(val source: String, val translated: String)

    private class TemplateRule(
        val sourceKey: String,
        val translation: String,
        val pattern: Regex,
        val sourceTokens: List<Placeholder>,
        val translationTokens: List<Placeholder>,
        val literalWeight: Int,
    )

    /** 源码/译文里的一个占位符。 */
    private class Placeholder(
        val raw: String,
        val name: String,
        val recursive: Boolean,
        val start: Int,
        val end: Int,
    )

    private val PRINTF_PATTERN = Regex("""%(\d+\$)?[-+#0,( ]*\d*(\.\d+)?[a-zA-Z]""")

    private fun isIdentStart(c: Char): Boolean =
        c == '_' || c in 'a'..'z' || c in 'A'..'Z'

    private fun isIdentPart(c: Char): Boolean =
        isIdentStart(c) || c in '0'..'9'

    /**
     * 找出文本中所有占位符（按出现顺序）：
     * - `${expr}`：Kotlin 字符串模板表达式；
     * - `$name`：Kotlin 字符串模板变量；
     * - `%s` / `%d` / `%1$s` / `%.1f` 等 printf 占位符（当前文案没用到，预留给后续）。
     */
    private fun findPlaceholders(text: String): List<Placeholder> {
        val out = ArrayList<Placeholder>()
        val n = text.length
        var i = 0
        while (i < n) {
            val c = text[i]
            if (c == '$' && i + 1 < n) {
                val next = text[i + 1]
                if (next == '{') {
                    var depth = 1
                    var j = i + 2
                    while (j < n && depth > 0) {
                        val ch = text[j]
                        if (ch == '{') depth++ else if (ch == '}') depth--
                        j++
                    }
                    if (depth == 0) {
                        val raw = text.substring(i, j)
                        val expr = text.substring(i + 2, j - 1)
                        out.add(Placeholder(raw, raw, isMessageExpr(expr), i, j))
                        i = j
                        continue
                    }
                } else if (isIdentStart(next)) {
                    var j = i + 1
                    while (j < n && isIdentPart(text[j])) j++
                    val raw = text.substring(i, j)
                    out.add(Placeholder(raw, raw, isMessageExpr(text.substring(i + 1, j)), i, j))
                    i = j
                    continue
                }
            }
            if (c == '%' && i + 1 < n) {
                val match = PRINTF_PATTERN.find(text, i)
                if (match != null && match.range.first == i) {
                    val raw = match.value
                    out.add(Placeholder(raw, raw, false, i, match.range.last + 1))
                    i = match.range.last + 1
                    continue
                }
            }
            i++
        }
        return out
    }

    /**
     * 哪些占位符的运行时值本身也是“文案”，需要递归翻译？
     * 例如 `"当前：${sleepTimerSummary(state)}"` 捕获到 `"还剩 12:34"`；
     * `"导入歌词失败：${currentNotice.message}"` 捕获到具体错误文案。
     * 歌名/歌单名/数字等用户数据不递归，避免把歌曲名当界面词条翻译。
     * 无障碍描述 `"打开$title"` 里的 `$title` 是设置项标题（如“应用语言”），也要跟着翻。
     */
    private fun isMessageExpr(expr: String): Boolean =
        expr == "title" || expr.contains("sleepTimerSummary") || expr.contains(".message")

    private fun containsCjk(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF' || ch in '\uF900'..'\uFAFF') {
                return true
            }
        }
        return false
    }

    /** 片段键：首尾带 `" · "` 分隔符，或以中文逗号等收尾/开头，会被拼进更大的句子。 */
    private fun isFragmentKey(key: String): Boolean =
        key.startsWith(" · ") || key.endsWith(" · ") ||
            key.endsWith("，") || key.endsWith("、") || key.endsWith("；") ||
            key.startsWith("，") || key.startsWith("；") || key.startsWith("。")

    private fun literalWeight(key: String, tokens: List<Placeholder>): Int =
        key.length - tokens.sumOf { it.raw.length }

    /** 把 key 编译为正则：字面量转义，占位符变捕获组。 */
    private fun buildPattern(key: String, tokens: List<Placeholder>, fragment: Boolean): String {
        val sb = StringBuilder()
        var cursor = 0
        for (index in tokens.indices) {
            val token = tokens[index]
            sb.append(Regex.escape(key.substring(cursor, token.start)))
            // 只有“占位符就在 key 末尾”时才贪心吃到底；后面还有字面量（如 " 张，"）
            // 时必须非贪心，否则会把后面的内容一起吞进捕获组。
            val trailing = token.end == key.length
            sb.append(
                when {
                    !fragment -> "(.*?)"
                    // 片段内的占位符不能跨过 " · " 边界：否则 " · $n 首已失效" 会从
                    // "3 首 · 12 分钟 · 2 首已失效" 最左边的 " · " 开始吞掉中间整段。
                    trailing -> "((?:(?! · ).)+)"
                    else -> "((?:(?! · ).)+?)"
                }
            )
            cursor = token.end
        }
        sb.append(Regex.escape(key.substring(cursor)))
        return sb.toString()
    }
}
