package com.melody.player.data.lyrics

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * 酷狗 KRC 歌词解密（纯 JVM 实现，JVM 单元测试与 Android 均可直接使用）。
 *
 * 酷狗「歌词下载」接口返回的 `content` 是 KRC 的 base64 编码：
 * 1. base64 解码后前 4 字节为魔数 `krc1`；
 * 2. 其后是 16 字节循环 XOR（密钥从下标 0 开始）；
 * 3. XOR 还原后是 zlib 流（样本以 `78 9C` 开头），解压得到 UTF-8 明文。
 *
 * 说明：这里不使用 `java.util.Base64`（Android API 26+ 才提供，本工程 minSdk 24），
 * 也不使用 `android.util.Base64`（JVM 单元测试里是空实现），而是自带一个小的解码器。
 */
object KrcCrypto {

    private const val MAGIC = "krc1"

    /** 公开资料里的 KRC 循环 XOR 密钥（样本已验证：还原后为 `78 9C` 的 zlib 头）。 */
    private val KEY = byteArrayOf(
        0x40, 0x47, 0x61, 0x77, 0x5E, 0x32, 0x74, 0x47,
        0x51, 0x36, 0x31, 0x2D, 0xCE.toByte(), 0xD2.toByte(), 0x6E, 0x69,
    )

    /** 解压后明文上限，防止异常输入撑爆内存。 */
    private const val MAX_DECOMPRESSED_BYTES = 8 shl 20

    /**
     * 把酷狗接口返回的 base64 `content` 解密成明文 KRC 文本。
     *
     * 任一环节失败（非法 base64、魔数不是 `krc1`、XOR 后不是合法 zlib、解压超限）返回 null。
     * 明文开头的 UTF-8 BOM（真实样本带 `\uFEFF`）会被去掉。
     */
    fun decodeBase64ToText(base64: String): String? {
        val raw = decodeBase64(base64) ?: return null
        if (raw.size <= MAGIC.length) return null
        for (index in MAGIC.indices) {
            if (raw[index].toInt() != MAGIC[index].code) return null
        }
        val payload = ByteArray(raw.size - MAGIC.length)
        for (index in payload.indices) {
            payload[index] = (raw[index + MAGIC.length].toInt() xor KEY[index % KEY.size].toInt()).toByte()
        }
        val inflated = inflate(payload) ?: return null
        val text = String(inflated, Charsets.UTF_8)
        return text.removePrefix("\uFEFF")
    }

    /** 解压 zlib 流；失败返回 null。 */
    private fun inflate(data: ByteArray): ByteArray? {
        val inflater = Inflater()
        try {
            inflater.setInput(data)
            val out = ByteArrayOutputStream(data.size.coerceAtLeast(64) * 4)
            val buffer = ByteArray(8192)
            var total = 0
            while (!inflater.finished()) {
                val count = try {
                    inflater.inflate(buffer)
                } catch (exception: DataFormatException) {
                    return null
                }
                if (count == 0) {
                    // 没有进展（数据不完整 / 需要预置字典）都按失败处理，避免死循环。
                    if (!inflater.finished()) return null
                    break
                }
                total += count
                if (total > MAX_DECOMPRESSED_BYTES) return null
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    /**
     * 宽松的 base64 解码：忽略空白与 `=` 填充，兼容 URL-safe 字母表。
     * 遇到非法字符或长度不合法返回 null。
     */
    private fun decodeBase64(value: String): ByteArray? {
        val cleaned = StringBuilder(value.length)
        for (ch in value) {
            when {
                ch.isWhitespace() || ch == '=' -> Unit
                ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                    ch == '+' || ch == '/' || ch == '-' || ch == '_' -> cleaned.append(ch)
                else -> return null
            }
        }
        if (cleaned.isEmpty() || cleaned.length % 4 == 1) return null
        val out = ByteArray(cleaned.length / 4 * 3 + 2)
        var outIndex = 0
        var accumulator = 0
        var bits = 0
        for (ch in cleaned) {
            val digit = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '+', '-' -> 62
                '/', '_' -> 63
                else -> return null
            }
            accumulator = (accumulator shl 6) or digit
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[outIndex++] = ((accumulator shr bits) and 0xFF).toByte()
                accumulator = accumulator and ((1 shl bits) - 1)
            }
        }
        // 末尾不足一字节的填充位必须为 0。
        if (bits > 0 && accumulator != 0) return null
        return out.copyOf(outIndex)
    }
}
