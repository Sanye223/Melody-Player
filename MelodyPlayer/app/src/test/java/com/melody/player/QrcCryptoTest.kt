package com.melody.player

import com.melody.player.data.lyrics.QqQrcClient
import com.melody.player.data.lyrics.QrcCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * QRC 解密（QQ 魔改 Triple-DES + zlib）：全部离线，用真实 `lyric_download.fcg` 响应夹具。
 * 夹具位于 `app/src/test/resources/lyrics/qq_qrc_<songId>.xml`。
 */
class QrcCryptoTest {

    private fun fixture(name: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("lyrics/$name")) {
            "缺少夹具 $name"
        }
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    @Test
    fun `真实夹具 刀马旦 解密出 XML 与逐字明文`() {
        val xml = fixture("qq_qrc_105421735.xml")
        val hex = requireNotNull(QqQrcClient.extractContentHex(xml))
        assertEquals(3680, hex.length)

        val text = requireNotNull(QrcCrypto.decryptHexToText(hex))
        assertTrue(text.startsWith("<?xml"))
        assertTrue(text.contains("<QrcInfos>"))
        assertTrue(text.contains("<Lyric_1 LyricType=\"1\" LyricContent=\""))
        assertTrue(text.contains("[ti:刀马旦 (上半首)]"))
        assertTrue(text.contains("[ar:李玟]"))
        assertTrue(text.contains("[al:隐藏的歌手 王中王争霸战]"))
        assertTrue(text.contains("[offset:0]"))
        assertTrue(text.contains("[0,4420]刀(0,200)马(200,200)旦(400,200)"))
        assertTrue(text.contains("(1400,200)Live(1600,200))(1800,200)"))
        assertFalse(text.contains("<![CDATA["))
    }

    @Test
    fun `真实夹具 说爱你 解密出已知歌词`() {
        val hex = requireNotNull(QqQrcClient.extractContentHex(fixture("qq_qrc_13413.xml")))
        assertEquals(7504, hex.length)

        val text = requireNotNull(QrcCrypto.decryptHexToText(hex))
        assertTrue(text.contains("[ti:说爱你 (《空中拜金女》电影主题曲)]"))
        assertTrue(text.contains("[ar:蔡依林]"))
        assertTrue(text.contains("[al:看我72变]"))
        assertTrue(text.contains("[0,5220]说(0,348)爱(348,348)你(696,348)"))
        assertTrue(text.contains("[5220,5220]"))
    }

    @Test
    fun `真实夹具 交换余生 与 再见深海 也能解密`() {
        val exchange = requireNotNull(
            QrcCrypto.decryptHexToText(
                requireNotNull(QqQrcClient.extractContentHex(fixture("qq_qrc_277438634.xml"))),
            ),
        )
        assertTrue(exchange.contains("[ti:交换余生]"))
        assertTrue(exchange.contains("[0,1323]交(0,147)换(147,147)余(294,147)生 (441,147)"))
        assertTrue(exchange.contains("(No Turning Back) - (588,147)"))

        val deepSea = requireNotNull(
            QrcCrypto.decryptHexToText(
                requireNotNull(QqQrcClient.extractContentHex(fixture("qq_qrc_395980800.xml"))),
            ),
        )
        assertTrue(deepSea.contains("[ti:再见深海 (微亮的瞬间)]"))
        assertTrue(deepSea.contains("[0,280]再(0,20)见(20,20)深(40,20)海(60,20)"))
    }

    @Test
    fun `十六进制大小写与夹杂空白均可接受`() {
        val hex = requireNotNull(QqQrcClient.extractContentHex(fixture("qq_qrc_105421735.xml")))
        val lower = requireNotNull(QrcCrypto.decryptHexToText(hex.lowercase()))
        val spaced = requireNotNull(QrcCrypto.decryptHexToText("  " + hex.chunked(64).joinToString("\n") + "  "))
        assertEquals(lower, spaced)
        assertTrue(lower.contains("[ti:刀马旦 (上半首)]"))
    }

    @Test
    fun `非法输入返回 null 而不抛异常`() {
        assertNull(QrcCrypto.decryptHexToText(""))
        assertNull(QrcCrypto.decryptHexToText("   "))
        assertNull(QrcCrypto.decryptHexToText("zz"))
        assertNull(QrcCrypto.decryptHexToText("abc")) // 奇数长度
        assertNull(QrcCrypto.decryptHexToText("AABBCC")) // 不是 8 字节倍数
        assertNull(QrcCrypto.decryptHexToText("0x1234")) // 非十六进制字符
        // 合法长度但解密后不是 zlib 流（结果确定性，已离线核对）
        assertNull(QrcCrypto.decryptHexToText("0000000000000000"))
        assertNull(QrcCrypto.decryptHexToText("00112233445566778899AABBCCDDEEFF"))
    }
}
