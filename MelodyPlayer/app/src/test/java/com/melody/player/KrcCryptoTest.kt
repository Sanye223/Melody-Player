package com.melody.player

import com.melody.player.data.lyrics.KrcCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater

/**
 * KRC 解密（纯 JVM，离线）。
 * 夹具 `lyrics/krc_sample_base64.txt` / `krc_sample_decoded.txt` 是真实酷狗接口抓到的
 * 「刀马旦 - CoCo李玟、周杰伦」：songsearch → krcs → download(fmt=krc) → base64 → krc1+XOR+zlib。
 */
class KrcCryptoTest {

    private fun readResource(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("lyrics/$name")) { "缺少测试夹具 lyrics/$name" }
            .use { it.readBytes().toString(Charsets.UTF_8) }

    private val sampleBase64: String by lazy { readResource("krc_sample_base64.txt").trim() }
    private val sampleDecoded: String by lazy { readResource("krc_sample_decoded.txt") }

    private val key = byteArrayOf(
        0x40, 0x47, 0x61, 0x77, 0x5E, 0x32, 0x74, 0x47,
        0x51, 0x36, 0x31, 0x2D, 0xCE.toByte(), 0xD2.toByte(), 0x6E, 0x69,
    )

    /** 按公开算法打包一个 KRC：`krc1` + 16 字节循环 XOR + zlib(UTF-8)。 */
    private fun encrypt(plain: String): String {
        val deflater = Deflater()
        deflater.setInput(plain.toByteArray(Charsets.UTF_8))
        deflater.finish()
        val compressed = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buffer)
            compressed.write(buffer, 0, count)
        }
        deflater.end()
        val zip = compressed.toByteArray()
        val body = ByteArray(4 + zip.size)
        "krc1".toByteArray(Charsets.US_ASCII).copyInto(body, 0)
        for (index in zip.indices) {
            body[4 + index] = (zip[index].toInt() xor key[index % key.size].toInt()).toByte()
        }
        return Base64.getEncoder().encodeToString(body)
    }

    @Test
    fun `真实酷狗样本能解出明文 KRC`() {
        val text = KrcCrypto.decodeBase64ToText(sampleBase64)
        assertNotNull("真实样本应能解密", text)
        requireNotNull(text)
        assertTrue("应包含标题元数据", text.contains("[ti:刀马旦]"))
        assertTrue("应包含歌手元数据", text.contains("[ar:CoCo李玟、周杰伦]"))
        assertTrue("应包含逐字行", text.contains("[0,10729]<0,282,0>刀<282,282,0>马"))
        assertEquals("与抓包时解出的明文完全一致", sampleDecoded, text)
        assertFalse("开头的 UTF-8 BOM 应被去掉", text.startsWith("\uFEFF"))
    }

    @Test
    fun `真实样本的 base64 带换行时也能解密`() {
        val wrapped = sampleBase64.chunked(64).joinToString("\n")
        assertEquals(sampleDecoded, KrcCrypto.decodeBase64ToText(wrapped))
    }

    @Test
    fun `自造样本能走通 krc1 校验与循环 XOR 与 zlib`() {
        val plain = "[ti:测试]\r\n[0,1000]<0,100,0>你<100,200,0>好\r\n"
        assertEquals(plain, KrcCrypto.decodeBase64ToText(encrypt(plain)))
        // 多个块长度验证 XOR key 按 16 字节循环（明文超过 100 字节）。
        val longer = "[ti:长文本]\r\n" + "[0,10000]" + (0 until 30).joinToString("") { "<${it * 100},100,0>字" }
        assertEquals(longer, KrcCrypto.decodeBase64ToText(encrypt(longer)))
    }

    @Test
    fun `解密会去掉明文开头的 BOM`() {
        val text = KrcCrypto.decodeBase64ToText(encrypt("\uFEFF[ti:带BOM]\r\n"))
        assertEquals("[ti:带BOM]\r\n", text)
    }

    @Test
    fun `非法输入返回 null`() {
        assertNull(KrcCrypto.decodeBase64ToText(""))
        assertNull(KrcCrypto.decodeBase64ToText("   "))
        assertNull(KrcCrypto.decodeBase64ToText("这不是base64!!!"))
        assertNull(KrcCrypto.decodeBase64ToText("a3JjMQ==")) // base64("krc1")：只有魔数没有数据
        assertNull("普通 base64 没有 krc1 魔数", KrcCrypto.decodeBase64ToText(Base64.getEncoder().encodeToString("hello".toByteArray())))
        assertNull("截断的样本应解压失败", KrcCrypto.decodeBase64ToText(sampleBase64.dropLast(40)))
        assertNull("魔数正确但 payload 不是 zlib", KrcCrypto.decodeBase64ToText(Base64.getEncoder().encodeToString("krc1".toByteArray() + ByteArray(32) { 0x7F })))
    }

    @Test
    fun `缺少 krc1 魔数返回 null`() {
        val withoutMagic = Base64.getEncoder().encodeToString(
            ByteArray(16) { index -> (key[index].toInt() xor 0x55).toByte() },
        )
        assertNull(KrcCrypto.decodeBase64ToText(withoutMagic))
    }
}
