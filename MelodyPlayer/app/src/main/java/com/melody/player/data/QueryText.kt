package com.melody.player.data

/**
 * 搜索词清洗与变体生成。
 *
 * 音乐库里的标题经常带版本说明，例如：
 * `再见深海 (微亮的瞬间) (cover: 唐汉霄)`
 * 原样拿去 QQ 音乐 / LRCLIB 搜索经常是 0 条；去掉括号补充后只搜「再见深海」就能命中。
 * 这里统一生成「原值优先、然后逐步精简」的候选，调用方逐个尝试，原样能搜到就先用原样。
 */
object QueryText {

    private val extraSpaces = Regex("\\s+")
    private val featuring = Regex("\\s*(?:feat\\.?|ft\\.?)\\s+.*$", RegexOption.IGNORE_CASE)
    private val dashSuffix = Regex("\\s[-–—_]\\s.*$")

    /** 标题候选：原值 → 去掉括号内容 → 去掉 feat. 尾巴 → 去掉「 - 版本说明」尾巴。 */
    fun titleVariants(title: String): List<String> {
        val raw = cleanSpaces(title)
        if (raw.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out += raw
        val noBrackets = cleanSpaces(stripBrackets(raw))
        if (noBrackets.isNotEmpty()) out += noBrackets
        val noFeat = cleanSpaces(featuring.replace(noBrackets, ""))
        if (noFeat.isNotEmpty()) out += noFeat
        val noDash = cleanSpaces(dashSuffix.replace(noFeat, ""))
        if (noDash.isNotEmpty()) out += noDash
        return out.toList()
    }

    /** 艺术家候选：原值 → 去掉括号内容 → 合唱时取第一位。 */
    fun artistVariants(artist: String): List<String> {
        val raw = cleanSpaces(artist)
        if (raw.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out += raw
        val noBrackets = cleanSpaces(stripBrackets(raw))
        if (noBrackets.isNotEmpty()) out += noBrackets
        val first = noBrackets.split('/', '&', '、', ',', '，', ';', '；')
            .map { cleanSpaces(it) }
            .firstOrNull { it.isNotEmpty() }
        if (first != null) out += first
        return out.toList()
    }

    /**
     * 生成 (标题, 艺术家) 组合，按优先级去重。
     * 标题为空时才退到专辑名；艺术家为空则每个标题只配一次空艺术家。
     */
    fun pairs(title: String, artist: String, album: String = ""): List<Pair<String, String>> {
        val titles = titleVariants(title).ifEmpty { titleVariants(album) }
        val artists = artistVariants(artist)
        val out = LinkedHashSet<Pair<String, String>>()
        for (t in titles) {
            if (artists.isEmpty()) {
                out += t to ""
            } else {
                for (a in artists) out += t to a
            }
        }
        return out.toList()
    }

    fun keyword(title: String, artist: String): String =
        listOf(cleanSpaces(title), cleanSpaces(artist))
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    /** 只去掉成对括号里的补充说明；全角/半角括号、方括号都按同一层处理。 */
    private fun stripBrackets(value: String): String {
        val out = StringBuilder(value.length)
        var depth = 0
        for (ch in value) {
            when (ch) {
                '(', '（', '[', '【', '{', '｛' -> depth++
                ')', '）', ']', '】', '}', '｝' -> if (depth > 0) depth--
                else -> if (depth == 0) out.append(ch)
            }
        }
        return out.toString()
    }

    private fun cleanSpaces(value: String): String = extraSpaces.replace(value, " ").trim()
}
