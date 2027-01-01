package com.melody.player.data.artists

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * 在线检索到的一位艺术家候选。
 *
 * @param name 平台返回的艺术家名（用于与本地标签严格比对）。
 * @param url 可直接下载的图片地址（已升级为 https、尺寸已放大）。
 * @param aliases 平台给出的别名（例如网易云的英文名），命中别名同样算匹配。
 * @param source 展示用数据源名（"QQ音乐" / "网易云音乐"）。
 * @param score 与本地艺术家名比对后的得分；0 表示尚未比对。
 */
data class ArtistImageHit(
    val name: String,
    val url: String,
    val source: String,
    val aliases: List<String> = emptyList(),
    val score: Int = 0,
)

/**
 * 艺术家图片的纯逻辑：名字归一化、多艺术家拆分、严格匹配与稳定缓存键。
 * 不依赖 Android，可在 JVM 单元测试里直接覆盖。
 *
 * 匹配只接受「归一化后完全相同」或「命中平台别名」，不做包含匹配 ——
 * 宁可回退到专辑封面，也不把「周杰伦战队」「Taylor Swift Tribute Band」
 * 这类同名变体/翻唱团体的图当成歌手本人。
 */
object ArtistImageMatcher {

    /** 低于该分数视为不是同一位艺术家。 */
    const val ACCEPT_SCORE = 90

    private val BRACKETS = Regex("[（(【\\[].*?[）)】\\]]")
    private val SEPARATORS = Regex(
        "\\s*(?:[/／&＆、,，;；]|\\bfeat\\.?\\s+|\\bft\\.?\\s+|\\bfeaturing\\s+|\\bwith\\s+)\\s*",
        RegexOption.IGNORE_CASE,
    )

    private val UNKNOWN_NAMES = setOf(
        "未知艺术家",
        "未知",
        "unknown",
        "unknownartist",
        "variousartists",
        "群星",
        "va",
    )

    /** 归一化：兼容分解 + 去变音符号 + 小写 + 只保留字母与数字。 */
    fun normalize(value: String): String {
        if (value.isBlank()) return ""
        val folded = Normalizer.normalize(value, Normalizer.Form.NFKD)
        val sb = StringBuilder(folded.length)
        for (ch in folded) {
            // 组合用变音符号（é → e + U+0301）丢掉，保留字母 / 数字 / 汉字
            if (ch.code in 0x0300..0x036F) continue
            if (ch.isLetterOrDigit()) sb.append(ch.lowercaseChar())
        }
        return sb.toString()
    }

    /**
     * 标签里可能的艺术家写法：[原串, 拆分出的每个主艺术家, 去掉括号说明后的版本]。
     * 例如 "周杰伦/费玉清" → ["周杰伦/费玉清", "周杰伦", "费玉清"]；
     * "陈奕迅 (Eason)" → ["陈奕迅 (Eason)", "陈奕迅"]。
     */
    fun nameVariants(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        fun add(value: String) {
            val v = value.trim()
            if (v.isNotEmpty() && isSearchable(v)) out += v
        }
        add(trimmed)
        val parts = trimmed.split(SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size > 1) parts.forEach(::add)
        for (part in listOf(trimmed) + parts) {
            val stripped = part.replace(BRACKETS, "").trim()
            if (stripped.isNotEmpty()) add(stripped)
        }
        return out.toList()
    }

    /** 是否值得联网检索（排除未知艺术家、群星等占位名）。 */
    fun isSearchable(raw: String): Boolean {
        val normalized = normalize(raw)
        if (normalized.isEmpty()) return false
        return normalized !in UNKNOWN_NAMES
    }

    /**
     * 用哪个名字去搜：优先取第一个主艺术家，并去掉括号说明；
     * 例如 "周杰伦/费玉清" → "周杰伦"，"陈奕迅 (Eason)" → "陈奕迅"。
     */
    fun searchName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val parts = trimmed.split(SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }
        val first = parts.firstOrNull() ?: trimmed
        val stripped = first.replace(BRACKETS, "").trim()
        return (if (stripped.isNotEmpty()) stripped else first).ifEmpty { trimmed }
    }

    /** 候选与本地艺术家名的匹配分：100 = 本名完全一致，95 = 命中别名，0 = 不匹配。 */
    fun matchScore(rawArtist: String, candidateName: String, aliases: List<String> = emptyList()): Int {
        val wants = nameVariants(rawArtist).map(::normalize).filter { it.isNotEmpty() }.toSet()
        if (wants.isEmpty()) return 0
        if (normalize(candidateName) in wants) return 100
        if (aliases.any { normalize(it) in wants }) return 95
        return 0
    }

    /** 在候选里挑选最可信的一位；没有达到 [ACCEPT_SCORE] 的候选时返回 null。 */
    fun pickBest(rawArtist: String, hits: List<ArtistImageHit>): ArtistImageHit? {
        var best: ArtistImageHit? = null
        var bestScore = 0
        for (hit in hits) {
            val score = matchScore(rawArtist, hit.name, hit.aliases)
            if (score >= ACCEPT_SCORE && score > bestScore) {
                best = hit.copy(score = score)
                bestScore = score
            }
        }
        return best
    }
}

/** 图片地址加工（纯函数，方便单测）。 */
object ArtistImageUrls {

    private const val QQ_SIZE = "R500x500"
    private val QQ_SIZE_PATTERN = Regex("R\\d+x\\d+")

    /** QQ 音乐歌手图：优先复用接口给的 pic（放大到 500×500、升级 https），否则按 mid 拼接。 */
    fun qqPicUrl(pic: String?, mid: String?): String? {
        val rawPic = pic?.trim().orEmpty()
        if (rawPic.isNotEmpty()) {
            val upgraded = upgradeHttps(rawPic).let { QQ_SIZE_PATTERN.replaceFirst(it, QQ_SIZE) }
            return upgraded
        }
        val safeMid = mid?.trim().orEmpty()
        if (safeMid.isEmpty()) return null
        return "https://y.gtimg.cn/music/photo_new/T001${QQ_SIZE}M000$safeMid.jpg"
    }

    /** 网易云艺术家图：升级 https，并带上 500×500 裁剪参数。 */
    fun ncmPicUrl(url: String?): String? {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val https = upgradeHttps(raw)
        if (https.contains("param=")) return https
        return if (https.contains('?')) "$https&param=500y500" else "$https?param=500y500"
    }

    private fun upgradeHttps(url: String): String =
        if (url.startsWith("http://", ignoreCase = true)) "https://" + url.substring(7) else url
}

/** 艺术家图片的稳定缓存键（自定义图与在线缓存共用）。 */
object ArtistImageKey {

    /**
     * 用归一化后的艺术家名做 SHA-256 取前 8 字节（16 位十六进制）。
     * 不依赖 MediaStore 的 artistId：列表艺术家与「专辑艺术家」视图的 id 可能不同，
     * 同名艺术家应当共用同一张图片文件。
     */
    fun forName(artistName: String): String {
        val normalized = ArtistImageMatcher.normalize(artistName)
            .ifEmpty { artistName.trim().lowercase(Locale.ROOT) }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(16)
        for (i in 0 until 8) {
            val b = digest[i].toInt() and 0xFF
            if (b < 0x10) out.append('0')
            out.append(Integer.toHexString(b))
        }
        return out.toString()
    }
}
