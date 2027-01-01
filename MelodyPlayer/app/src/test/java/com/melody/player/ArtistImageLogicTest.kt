package com.melody.player

import com.melody.player.data.artists.ArtistImageClient
import com.melody.player.data.artists.ArtistImageHit
import com.melody.player.data.artists.ArtistImageKey
import com.melody.player.data.artists.ArtistImageMatcher
import com.melody.player.data.artists.ArtistImageUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 在线艺术家图片的解析 / 匹配 / 地址加工逻辑（纯 JVM，不联网）。 */
class ArtistImageLogicTest {

    // ------------------------------------------------------------------ 归一化

    @Test
    fun `normalize folds case width and punctuation`() {
        assertEquals("gem邓紫棋", ArtistImageMatcher.normalize("G.E.M. 邓紫棋"))
        assertEquals("gem邓紫棋", ArtistImageMatcher.normalize("Ｇ．Ｅ．Ｍ．邓紫棋"))
        assertEquals("taylorswift", ArtistImageMatcher.normalize("  Taylor  Swift "))
        assertEquals("beyonce", ArtistImageMatcher.normalize("Beyoncé"))
        assertEquals("周杰伦", ArtistImageMatcher.normalize("周杰伦"))
        assertEquals("", ArtistImageMatcher.normalize("   "))
    }

    // ------------------------------------------------------------------ 名字拆分

    @Test
    fun `name variants split collaborators and strip brackets`() {
        assertEquals("周杰伦", ArtistImageMatcher.searchName("周杰伦/费玉清"))
        assertEquals("周杰伦", ArtistImageMatcher.searchName("周杰伦、费玉清"))
        assertEquals("陈奕迅", ArtistImageMatcher.searchName("陈奕迅 (Eason)"))
        assertEquals("Taylor Swift", ArtistImageMatcher.searchName("Taylor Swift feat. Bon Iver"))
        assertEquals("蔡依林", ArtistImageMatcher.searchName("蔡依林&周杰伦"))

        val variants = ArtistImageMatcher.nameVariants("周杰伦/费玉清")
        assertTrue(variants.contains("周杰伦"))
        assertTrue(variants.contains("费玉清"))
        val withBracket = ArtistImageMatcher.nameVariants("陈奕迅 (Eason)")
        assertTrue(withBracket.contains("陈奕迅"))
    }

    @Test
    fun `unknown artist placeholders are not searchable`() {
        assertFalse(ArtistImageMatcher.isSearchable(""))
        assertFalse(ArtistImageMatcher.isSearchable("未知艺术家"))
        assertFalse(ArtistImageMatcher.isSearchable("<unknown>"))
        assertFalse(ArtistImageMatcher.isSearchable("Unknown Artist"))
        assertFalse(ArtistImageMatcher.isSearchable("Various Artists"))
        assertFalse(ArtistImageMatcher.isSearchable("群星"))
        assertTrue(ArtistImageMatcher.isSearchable("周杰伦"))
        assertTrue(ArtistImageMatcher.isSearchable("Taylor Swift"))
    }

    // ------------------------------------------------------------------ 匹配打分

    @Test
    fun `exact name scores full and alias scores slightly lower`() {
        assertEquals(100, ArtistImageMatcher.matchScore("周杰伦", "周杰伦"))
        assertEquals(100, ArtistImageMatcher.matchScore("G.E.M. 邓紫棋", "G.E.M.邓紫棋"))
        assertEquals(95, ArtistImageMatcher.matchScore("Jay Chou", "周杰伦", listOf("Jay Chou", "周董")))
        assertEquals(95, ArtistImageMatcher.matchScore("Eason Chan", "陈奕迅", listOf("Eason Chan")))
    }

    @Test
    fun `containment alone is never accepted`() {
        // 「周杰伦战队」不是周杰伦本人；「Taylor Swift Tribute Band」也不是 Taylor Swift
        assertEquals(0, ArtistImageMatcher.matchScore("周杰伦", "周杰伦战队"))
        assertEquals(0, ArtistImageMatcher.matchScore("周深", "周深深"))
        assertEquals(0, ArtistImageMatcher.matchScore("Taylor Swift", "Taylor Swift Tribute Band"))
        assertEquals(0, ArtistImageMatcher.matchScore("邓紫棋", "邓紫棋的棋士"))
        assertEquals(0, ArtistImageMatcher.matchScore("周杰伦", "陈奕迅"))
    }

    @Test
    fun `pick best prefers exact over alias and ignores unrelated`() {
        val hits = listOf(
            ArtistImageHit("周杰伦战队", "https://x/1.jpg", "QQ音乐"),
            ArtistImageHit("周杰伦", "https://x/2.jpg", "QQ音乐"),
            ArtistImageHit("周杰伦", "https://x/3.jpg", "QQ音乐", aliases = listOf("Jay Chou")),
        )
        val best = ArtistImageMatcher.pickBest("周杰伦", hits)
        assertNotNull(best)
        assertEquals("https://x/2.jpg", best!!.url)
        assertEquals(100, best.score)

        val aliasOnly = listOf(
            ArtistImageHit("周杰伦", "https://x/ncm.jpg", "网易云音乐", aliases = listOf("Jay Chou")),
        )
        val picked = ArtistImageMatcher.pickBest("Jay Chou", aliasOnly)
        assertNotNull(picked)
        assertEquals(95, picked!!.score)

        assertNull(ArtistImageMatcher.pickBest("周杰伦", listOf(hits[0])))
        assertNull(ArtistImageMatcher.pickBest("未知艺术家", hits))
    }

    // ------------------------------------------------------------------ 缓存键

    @Test
    fun `cache key is stable across punctuation and differs between artists`() {
        val a = ArtistImageKey.forName("G.E.M. 邓紫棋")
        val b = ArtistImageKey.forName("g.e.m.邓紫棋")
        val c = ArtistImageKey.forName("周杰伦")
        assertEquals(16, a.length)
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertEquals(a, ArtistImageKey.forName("  Ｇ．Ｅ．Ｍ．邓紫棋  "))
    }

    // ------------------------------------------------------------------ 图片地址

    @Test
    fun `qq pic url upgrades to https and enlarges to 500`() {
        assertEquals(
            "https://y.gtimg.cn/music/photo_new/T001R500x500M0000025NhlN2yWrP4_11.jpg",
            ArtistImageUrls.qqPicUrl(
                "http://y.gtimg.cn/music/photo_new/T001R150x150M0000025NhlN2yWrP4_11.jpg",
                "0025NhlN2yWrP4",
            ),
        )
        assertEquals(
            "https://y.gtimg.cn/music/photo_new/T001R500x500M0000025NhlN2yWrP4.jpg",
            ArtistImageUrls.qqPicUrl(null, "0025NhlN2yWrP4"),
        )
        assertNull(ArtistImageUrls.qqPicUrl("", ""))
    }

    @Test
    fun `ncm pic url upgrades scheme and adds 500 crop param`() {
        assertEquals(
            "https://p1.music.126.net/abc==/1099.jpg?param=500y500",
            ArtistImageUrls.ncmPicUrl("http://p1.music.126.net/abc==/1099.jpg"),
        )
        assertEquals(
            "https://p1.music.126.net/abc==/1099.jpg?x=1&param=500y500",
            ArtistImageUrls.ncmPicUrl("https://p1.music.126.net/abc==/1099.jpg?x=1"),
        )
        assertEquals(
            "https://p1.music.126.net/abc==/1099.jpg?param=300y300",
            ArtistImageUrls.ncmPicUrl("https://p1.music.126.net/abc==/1099.jpg?param=300y300"),
        )
        assertNull(ArtistImageUrls.ncmPicUrl(" "))
    }

    // ------------------------------------------------------------------ 响应解析

    private val qqJson = """
        {"code":0,"data":{"singer":{"count":2,"itemlist":[
          {"docid":"4558","id":"4558","mid":"0025NhlN2yWrP4","name":"周杰伦",
           "pic":"http://y.gtimg.cn/music/photo_new/T001R150x150M0000025NhlN2yWrP4_11.jpg"},
          {"docid":"1561248","id":"1561248","mid":"00203xA13apUJN","name":"周杰伦战队",
           "pic":"http://y.gtimg.cn/music/photo_new/T001R150x150M00000203xA13apUJN_5.jpg"}
        ]}}}
    """.trimIndent()

    @Test
    fun `parse qq singers returns candidates with enlarged https pics`() {
        val hits = ArtistImageClient.parseQqSingers(qqJson)
        assertNotNull(hits)
        assertEquals(2, hits!!.size)
        assertEquals("周杰伦", hits[0].name)
        assertEquals(ArtistImageClient.SOURCE_QQ, hits[0].source)
        assertEquals(
            "https://y.gtimg.cn/music/photo_new/T001R500x500M0000025NhlN2yWrP4_11.jpg",
            hits[0].url,
        )
        assertNull(ArtistImageClient.parseQqSingers("not json"))
        assertNull(ArtistImageClient.parseQqSingers("""{"code":-1}"""))
        assertEquals(emptyList<ArtistImageHit>(), ArtistImageClient.parseQqSingers("""{"code":0,"data":{}}"""))
    }

    private val ncmJson = """
        {"result":{"artistCount":2,"artists":[
          {"id":6452,"name":"周杰伦","picUrl":"http://p1.music.126.net/NWv.jpg",
           "alias":["Jay Chou","周董"],"img1v1Url":"https://p1.music.126.net/head.jpg"},
          {"id":999,"name":"无名氏","picUrl":"https://p1.music.126.net/x.jpg","alias":null}
        ]}}
    """.trimIndent()

    @Test
    fun `parse ncm artists keeps aliases and crop param`() {
        val hits = ArtistImageClient.parseNcmArtists(ncmJson)
        assertNotNull(hits)
        assertEquals(2, hits!!.size)
        assertEquals("周杰伦", hits[0].name)
        assertEquals(ArtistImageClient.SOURCE_NCM, hits[0].source)
        assertEquals(listOf("Jay Chou", "周董"), hits[0].aliases)
        assertEquals("https://p1.music.126.net/NWv.jpg?param=500y500", hits[0].url)
        assertTrue(hits[1].aliases.isEmpty())
        assertNull(ArtistImageClient.parseNcmArtists("not json"))
        assertNull(ArtistImageClient.parseNcmArtists("""{"code":400}"""))
    }

    @Test
    fun `ncm artist without picUrl falls back to img1v1Url`() {
        val json = """
            {"result":{"artists":[{"name":"某人","picUrl":"","img1v1Url":"https://p1.music.126.net/head.jpg"}]}}
        """.trimIndent()
        val hits = ArtistImageClient.parseNcmArtists(json)
        assertEquals(1, hits!!.size)
        assertEquals("https://p1.music.126.net/head.jpg?param=500y500", hits[0].url)
    }

    // ------------------------------------------------------------------ 图片校验

    @Test
    fun `looks like image accepts padded jpeg png webp and rejects junk`() {
        val pad = ByteArray(4096)

        val jpeg = ByteArray(4096).also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte(); it[2] = 0xFF.toByte() }
        val png = pad.copyOf().also {
            it[0] = 0x89.toByte(); it[1] = 0x50; it[2] = 0x4E; it[3] = 0x47
        }
        val webp = pad.copyOf().also {
            it[0] = 'R'.code.toByte(); it[1] = 'I'.code.toByte(); it[2] = 'F'.code.toByte()
            it[3] = 'F'.code.toByte(); it[8] = 'W'.code.toByte(); it[9] = 'E'.code.toByte()
            it[10] = 'B'.code.toByte(); it[11] = 'P'.code.toByte()
        }
        assertTrue(ArtistImageClient.looksLikeImage(jpeg))
        assertTrue(ArtistImageClient.looksLikeImage(png))
        assertTrue(ArtistImageClient.looksLikeImage(webp))

        // 体积过小（占位图 / 1px）
        assertFalse(ArtistImageClient.looksLikeImage(jpeg.copyOf(100)))
        // HTML 错误页
        val html = ("<html><body>404 not found</body></html>").repeat(200).toByteArray()
        assertFalse(ArtistImageClient.looksLikeImage(html))
    }
}
