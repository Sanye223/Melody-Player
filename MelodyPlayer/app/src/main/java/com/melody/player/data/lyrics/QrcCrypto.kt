package com.melody.player.data.lyrics

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * QQ 音乐 QRC 加密歌词解密。
 *
 * `https://c.y.qq.com/qqmusic/fcgi-bin/lyric_download.fcg`（`lrctype=4`）返回的
 * `<content><![CDATA[<hex>]]></content>` 是 QQ 魔改版 Triple-DES-EDE（ECB，三组 8 字节密钥：
 * `!@#)(NHL` / `123ZXC!@` / `!@#)(*$%`，即 24 字节密钥 `!@#)(*$%123ZXC!@!@#)(NHL` 分成三段），
 * 解密后再 zlib inflate 得到 UTF-8 的 QrcInfos XML（`<Lyric_1 LyricType="1" LyricContent="..."/>`）。
 *
 * QQ 的 DES 与标准 FIPS 46-3 不同：S 盒（S2 / S4 各有一处取值不同）、初始 / 末置换与密钥编排
 * 都经过修改，标准 DES 库解不开。这里按公开的宽松许可（MIT）实现
 * [jixunmoe-go/qrc](https://github.com/jixunmoe-go/qrc)（Copyright (c) 2023 Jixun Wu，MIT License）
 * 的算法表与结构用 Kotlin 重写。
 *
 * 只做解密，不生成任何歌词时间；非法输入、解密或解压失败一律返回 null。
 */
object QrcCrypto {

    /** 解压结果上限，防止异常数据把内存撑爆（真实 QRC 明文一般只有几十 KB）。 */
    private const val MAX_TEXT_BYTES = 2 * 1024 * 1024

    /** 三重 DES 的三遍密钥：先 D(K1)，再 E(K2)，最后 D(K3)。 */
    private val PASS1_KEY = "!@#)(NHL".toByteArray(Charsets.US_ASCII)
    private val PASS2_KEY = "123ZXC!@".toByteArray(Charsets.US_ASCII)
    private val PASS3_KEY = "!@#)(*$%".toByteArray(Charsets.US_ASCII)

    /**
     * 把 `lyric_download.fcg` 返回的十六进制密文解密成 UTF-8 明文文本
     * （QrcInfos XML 或纯 QRC 文本）。
     *
     * 输入不区分大小写、允许夹带空白（换行 / 空格）；空串、非十六进制、字节数不是 8 的倍数、
     * 3DES 后不是合法 zlib 流、解压结果为空或超过上限都返回 null，绝不抛异常。
     */
    fun decryptHexToText(hex: String): String? {
        val bytes = decodeHex(hex) ?: return null
        val decrypted = decryptTripleDes(bytes) ?: return null
        val inflated = inflateZlib(decrypted) ?: return null
        val text = runCatching { String(inflated, Charsets.UTF_8) }.getOrNull() ?: return null
        return text.removePrefix("\uFEFF").takeIf { it.isNotBlank() }
    }

    /** 十六进制字符串 → 字节数组；含非十六进制字符或长度为奇数返回 null。 */
    internal fun decodeHex(hex: String): ByteArray? {
        val cleaned = hex.trim().filterNot { it.isWhitespace() }
        if (cleaned.isEmpty() || cleaned.length % 2 != 0) return null
        val out = ByteArray(cleaned.length / 2)
        var index = 0
        while (index < cleaned.length) {
            val high = hexDigit(cleaned[index]) ?: return null
            val low = hexDigit(cleaned[index + 1]) ?: return null
            out[index / 2] = ((high shl 4) or low).toByte()
            index += 2
        }
        return out
    }

    private fun hexDigit(char: Char): Int? = when (char) {
        in '0'..'9' -> char - '0'
        in 'a'..'f' -> char - 'a' + 10
        in 'A'..'F' -> char - 'A' + 10
        else -> null
    }

    /** QQ 专用 Triple-DES-EDE（ECB）解密：D(PASS1) → E(PASS2) → D(PASS3)。 */
    internal fun decryptTripleDes(data: ByteArray): ByteArray? {
        if (data.isEmpty() || data.size % 8 != 0) return null
        val first = transformBytes(data, PASS1_KEY, encrypt = false)
        val second = transformBytes(first, PASS2_KEY, encrypt = true)
        return transformBytes(second, PASS3_KEY, encrypt = false)
    }

    /** zlib inflate；数据损坏、需要字典或输出超过 [MAX_TEXT_BYTES] 返回 null。 */
    internal fun inflateZlib(data: ByteArray): ByteArray? {
        if (data.size < 2) return null
        val inflater = Inflater()
        try {
            inflater.setInput(data)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val count = try {
                    inflater.inflate(buffer)
                } catch (_: DataFormatException) {
                    return null
                }
                if (count > 0) {
                    if (out.size() + count > MAX_TEXT_BYTES) return null
                    out.write(buffer, 0, count)
                    continue
                }
                // 没有进展：需要更多输入 / 需要字典 / 数据损坏，避免死循环。
                return null
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    // ------------------------------------------------------------------ QQ 魔改 DES

    /** 固定 64 位掩码：下标 v < 32 对应低 32 位的 bit(31-v)，v >= 32 对应高 32 位的 bit(63-(v-32))。 */
    private val CACHE: ULongArray = ULongArray(64) { index ->
        if (index < 32) 1uL shl (31 - index) else 1uL shl (95 - index)
    }

    private const val MASK32: ULong = 0xFFFFFFFFuL

    private val KEY_RND_SHIFTS = intArrayOf(1, 1, 2, 2, 2, 2, 2, 2, 1, 2, 2, 2, 2, 2, 2, 1)

    private val LARGE_STATE_SHIFTS = intArrayOf(26, 20, 14, 8, 58, 52, 46, 40)

    private val SBOXES: Array<IntArray> = arrayOf(
        intArrayOf(
            14, 0, 4, 15, 13, 7, 1, 4, 2, 14, 15, 2, 11, 13, 8, 1,
            3, 10, 10, 6, 6, 12, 12, 11, 5, 9, 9, 5, 0, 3, 7, 8,
            4, 15, 1, 12, 14, 8, 8, 2, 13, 4, 6, 9, 2, 1, 11, 7,
            15, 5, 12, 11, 9, 3, 7, 14, 3, 10, 10, 0, 5, 6, 0, 13,
        ),
        intArrayOf(
            15, 3, 1, 13, 8, 4, 14, 7, 6, 15, 11, 2, 3, 8, 4, 15,
            9, 12, 7, 0, 2, 1, 13, 10, 12, 6, 0, 9, 5, 11, 10, 5,
            0, 13, 14, 8, 7, 10, 11, 1, 10, 3, 4, 15, 13, 4, 1, 2,
            5, 11, 8, 6, 12, 7, 6, 12, 9, 0, 3, 5, 2, 14, 15, 9,
        ),
        intArrayOf(
            10, 13, 0, 7, 9, 0, 14, 9, 6, 3, 3, 4, 15, 6, 5, 10,
            1, 2, 13, 8, 12, 5, 7, 14, 11, 12, 4, 11, 2, 15, 8, 1,
            13, 1, 6, 10, 4, 13, 9, 0, 8, 6, 15, 9, 3, 8, 0, 7,
            11, 4, 1, 15, 2, 14, 12, 3, 5, 11, 10, 5, 14, 2, 7, 12,
        ),
        intArrayOf(
            7, 13, 13, 8, 14, 11, 3, 5, 0, 6, 6, 15, 9, 0, 10, 3,
            1, 4, 2, 7, 8, 2, 5, 12, 11, 1, 12, 10, 4, 14, 15, 9,
            10, 3, 6, 15, 9, 0, 0, 6, 12, 10, 11, 10, 7, 13, 13, 8,
            15, 9, 1, 4, 3, 5, 14, 11, 5, 12, 2, 7, 8, 2, 4, 14,
        ),
        intArrayOf(
            2, 14, 12, 11, 4, 2, 1, 12, 7, 4, 10, 7, 11, 13, 6, 1,
            8, 5, 5, 0, 3, 15, 15, 10, 13, 3, 0, 9, 14, 8, 9, 6,
            4, 11, 2, 8, 1, 12, 11, 7, 10, 1, 13, 14, 7, 2, 8, 13,
            15, 6, 9, 15, 12, 0, 5, 9, 6, 10, 3, 4, 0, 5, 14, 3,
        ),
        intArrayOf(
            12, 10, 1, 15, 10, 4, 15, 2, 9, 7, 2, 12, 6, 9, 8, 5,
            0, 6, 13, 1, 3, 13, 4, 14, 14, 0, 7, 11, 5, 3, 11, 8,
            9, 4, 14, 3, 15, 2, 5, 12, 2, 9, 8, 5, 12, 15, 3, 10,
            7, 11, 0, 14, 4, 1, 10, 7, 1, 6, 13, 0, 11, 8, 6, 13,
        ),
        intArrayOf(
            4, 13, 11, 0, 2, 11, 14, 7, 15, 4, 0, 9, 8, 1, 13, 10,
            3, 14, 12, 3, 9, 5, 7, 12, 5, 2, 10, 15, 6, 8, 1, 6,
            1, 6, 4, 11, 11, 13, 13, 8, 12, 1, 3, 4, 7, 10, 14, 7,
            10, 9, 15, 5, 6, 0, 8, 15, 0, 14, 5, 2, 9, 3, 2, 12,
        ),
        intArrayOf(
            13, 1, 2, 15, 8, 13, 4, 8, 6, 10, 15, 3, 11, 7, 1, 4,
            10, 12, 9, 5, 3, 6, 14, 11, 5, 0, 0, 14, 12, 9, 7, 2,
            7, 2, 11, 1, 4, 14, 1, 7, 9, 4, 12, 10, 14, 8, 2, 13,
            0, 15, 6, 12, 10, 9, 13, 0, 15, 3, 3, 5, 5, 6, 8, 11,
        ),
    )

    private val P_BOX = intArrayOf(
        15, 6, 19, 20, 28, 11, 27, 16, 0, 14, 22, 25, 4, 17, 30, 9,
        1, 7, 23, 13, 31, 26, 2, 8, 18, 12, 29, 5, 21, 10, 3, 24,
    )

    private val IP = intArrayOf(
        57, 49, 41, 33, 25, 17, 9, 1, 59, 51, 43, 35, 27, 19, 11, 3,
        61, 53, 45, 37, 29, 21, 13, 5, 63, 55, 47, 39, 31, 23, 15, 7,
        56, 48, 40, 32, 24, 16, 8, 0, 58, 50, 42, 34, 26, 18, 10, 2,
        60, 52, 44, 36, 28, 20, 12, 4, 62, 54, 46, 38, 30, 22, 14, 6,
    )

    private val IP_INV = intArrayOf(
        39, 7, 47, 15, 55, 23, 63, 31, 38, 6, 46, 14, 54, 22, 62, 30,
        37, 5, 45, 13, 53, 21, 61, 29, 36, 4, 44, 12, 52, 20, 60, 28,
        35, 3, 43, 11, 51, 19, 59, 27, 34, 2, 42, 10, 50, 18, 58, 26,
        33, 1, 41, 9, 49, 17, 57, 25, 32, 0, 40, 8, 48, 16, 56, 24,
    )

    private val KEY_PERM = intArrayOf(
        56, 48, 40, 32, 24, 16, 8, 0, 57, 49, 41, 33, 25, 17, 9, 1,
        58, 50, 42, 34, 26, 18, 10, 2, 59, 51, 43, 35, 62, 54, 46, 38,
        30, 22, 14, 6, 61, 53, 45, 37, 29, 21, 13, 5, 60, 52, 44, 36,
        28, 20, 12, 4, 27, 19, 11, 3,
    )

    private val KEY_COMP = intArrayOf(
        13, 16, 10, 23, 0, 4, 2, 27, 14, 5, 20, 9, 22, 18, 11, 3,
        25, 7, 15, 6, 26, 19, 12, 1, 45, 56, 35, 41, 51, 59, 34, 44,
        55, 49, 37, 52, 48, 53, 43, 60, 38, 57, 50, 46, 54, 40, 33, 36,
    )

    private val KEY_EXP = intArrayOf(
        31, 0, 1, 2, 3, 4, 3, 4, 5, 6, 7, 8, 7, 8, 9, 10,
        11, 12, 11, 12, 13, 14, 15, 16, 15, 16, 17, 18, 19, 20, 19, 20,
        21, 22, 23, 24, 23, 24, 25, 26, 27, 28, 27, 28, 29, 30, 31, 0,
    )

    /** 按位表把 [src] 的位映射到结果：表前半 → 低 32 位，后半 → 高 32 位。 */
    private fun mapU64(src: ULong, table: IntArray): ULong {
        val mid = table.size / 2
        var low = 0uL
        var high = 0uL
        for (index in 0 until mid) {
            if ((src and CACHE[table[index]]) != 0uL) low = low or CACHE[index]
        }
        for (index in mid until table.size) {
            if ((src and CACHE[table[index]]) != 0uL) high = high or CACHE[index - mid]
        }
        return ((high and MASK32) shl 32) or (low and MASK32)
    }

    private fun mapU32Bits(src: ULong, table: IntArray): ULong {
        var result = 0uL
        for (index in table.indices) {
            if ((src and CACHE[table[index]]) != 0uL) result = result or CACHE[index]
        }
        return result and MASK32
    }

    private fun setKey(keyBytes: ByteArray, encrypt: Boolean): ULongArray {
        val key = readLe64(keyBytes, 0)
        val param = mapU64(key, KEY_PERM)
        var c = param and MASK32
        var d = (param shr 32) and MASK32
        val subkeys = ULongArray(16)
        for (round in 0 until 16) {
            val index = if (encrypt) round else 15 - round
            val shift = KEY_RND_SHIFTS[round]
            c = ((c shl shift) or ((c shr (28 - shift)) and 0xFFFFFFF0uL)) and MASK32
            d = ((d shl shift) or ((d shr (28 - shift)) and 0xFFFFFFF0uL)) and MASK32
            subkeys[index] = mapU64(((d and MASK32) shl 32) or c, KEY_COMP)
        }
        return subkeys
    }

    private fun sboxTransform(state: ULong): ULong {
        var result = 0uL
        for (index in 0 until 8) {
            val sboxIndex = ((state shr LARGE_STATE_SHIFTS[index]) and 0x3FuL).toInt()
            result = ((result shl 4) or SBOXES[index][sboxIndex].toULong()) and MASK32
        }
        return result
    }

    private fun cryptProc(state: ULong, key: ULong): ULong {
        val stateHigh = (state shr 32) and MASK32
        val stateLow = state and MASK32
        var expanded = mapU64((stateHigh shl 32) or stateHigh, KEY_EXP)
        expanded = expanded xor key
        var next = sboxTransform(expanded)
        next = mapU32Bits(next, P_BOX)
        next = next xor stateLow
        return ((next and MASK32) shl 32) or stateHigh
    }

    private fun transformBlock(block: ULong, subkeys: ULongArray): ULong {
        var state = mapU64(block, IP)
        for (key in subkeys) state = cryptProc(state, key)
        state = ((state shr 32) or ((state and MASK32) shl 32))
        return mapU64(state, IP_INV)
    }

    private fun transformBytes(data: ByteArray, key: ByteArray, encrypt: Boolean): ByteArray {
        val subkeys = setKey(key, encrypt)
        val out = data.copyOf()
        var offset = 0
        while (offset + 8 <= out.size) {
            val value = readLe64(out, offset)
            writeLe64(out, offset, transformBlock(value, subkeys))
            offset += 8
        }
        return out
    }

    private fun readLe64(bytes: ByteArray, offset: Int): ULong {
        var value = 0uL
        for (index in 0 until 8) {
            value = value or ((bytes[offset + index].toLong() and 0xFFL).toULong() shl (8 * index))
        }
        return value
    }

    private fun writeLe64(bytes: ByteArray, offset: Int, value: ULong) {
        for (index in 0 until 8) {
            bytes[offset + index] = ((value shr (8 * index)) and 0xFFuL).toInt().toByte()
        }
    }
}
