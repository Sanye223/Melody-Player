package com.melody.player

import com.melody.player.data.M3uCodec
import com.melody.player.data.M3uEntry
import com.melody.player.data.M3uPlaylist
import com.melody.player.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class M3uCodecTest {

    private fun track(
        id: Long,
        title: String,
        artist: String,
        album: String = "专辑",
        durationMs: Long = 200_000L,
        path: String? = "/storage/emulated/0/Music/$title.mp3",
        uriString: String = "content://media/external/audio/media/$id",
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = id * 10,
        album = album,
        albumId = id * 100,
        durationMs = durationMs,
        trackNumber = 1,
        year = 2020,
        path = path,
        uriString = uriString,
        dateAdded = 0L,
    )

    @Test
    fun `解析 M3U 的播放列表名 EXTINF 与条目`() {
        val text = """
            #EXTM3U
            #PLAYLIST:通勤歌单
            #EXTINF:223,周杰伦 - 稻香
            /storage/emulated/0/Music/稻香.mp3
            #EXTINF:-1 tvg-id="x",Some Artist - Some Song
            content://media/external/audio/media/2
            /storage/emulated/0/Music/plain.mp3
        """.trimIndent()

        val parsed = M3uCodec.parse(text)

        assertEquals("通勤歌单", parsed.name)
        assertEquals(3, parsed.entries.size)
        assertEquals("/storage/emulated/0/Music/稻香.mp3", parsed.entries[0].location)
        assertEquals("周杰伦", parsed.entries[0].artist)
        assertEquals("稻香", parsed.entries[0].title)
        assertEquals(223, parsed.entries[0].durationSec)
        assertEquals("Some Artist", parsed.entries[1].artist)
        assertEquals("Some Song", parsed.entries[1].title)
        assertEquals(-1, parsed.entries[1].durationSec)
        assertNull(parsed.entries[2].title)
        assertNull(parsed.entries[2].artist)
    }

    @Test
    fun `解析没有逗号的 EXTINF 只取时长`() {
        val parsed = M3uCodec.parse("#EXTINF:120\n/song.mp3")
        assertEquals(1, parsed.entries.size)
        assertEquals(120, parsed.entries[0].durationSec)
        assertNull(parsed.entries[0].title)
    }

    @Test
    fun `解码兼容 UTF8 BOM 与 GB18030`() {
        val text = "#EXTM3U\n#PLAYLIST:中文歌单\n/song.mp3\n"
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            text.toByteArray(Charsets.UTF_8)
        assertEquals(text, M3uCodec.decodeBytes(utf8Bom))

        val gb = text.toByteArray(Charset.forName("GB18030"))
        assertEquals(text, M3uCodec.decodeBytes(gb))
        assertNull(M3uCodec.decodeBytes(ByteArray(0)))
    }

    @Test
    fun `按路径 URI 文件名与标题艺术家时长匹配`() {
        val t1 = track(1, "稻香", "周杰伦", path = "/storage/emulated/0/Music/稻香.mp3")
        val t2 = track(2, "晴天", "周杰伦", path = "/storage/emulated/0/Music/晴天.flac")
        val t3 = track(3, "夜曲", "周杰伦", path = "/storage/emulated/0/Download/夜曲.mp3", durationMs = 230_000L)
        val t4 = track(4, "夜曲 (Live)", "周杰伦", path = "/storage/emulated/0/Music/夜曲 Live.mp3", durationMs = 250_000L)
        val playlist = M3uPlaylist(
            entries = listOf(
                // 绝对路径（反斜杠 + 多余斜杠也规范化）
                M3uEntry("/storage/emulated/0//Music/稻香.mp3"),
                // content URI
                M3uEntry(t2.uriString),
                // 文件名唯一
                M3uEntry("/other/place/夜曲.mp3"),
                // 标题 + 艺术家 + 时长消歧
                M3uEntry("relative/unknown.flac", title = "夜曲", artist = "周杰伦", durationSec = 230),
                // 重复曲目
                M3uEntry("/storage/emulated/0/Music/稻香.mp3"),
                // 找不到
                M3uEntry("/missing/不存在.mp3", title = "不存在", artist = "某人"),
            ),
        )

        val result = M3uCodec.match(playlist, listOf(t1, t2, t3, t4))

        assertEquals(listOf(1L, 2L, 3L), result.trackIds)
        assertEquals(6, result.totalEntries)
        assertEquals(3, result.matchedCount)
        assertEquals(2, result.duplicateCount)
        assertEquals(1, result.unmatchedCount)
        assertEquals(3, result.skippedCount)
    }

    @Test
    fun `标题艺术家匹配到多个且时长无法消歧时不乱选`() {
        val t1 = track(1, "夜曲", "周杰伦", path = "/a/1.mp3", durationMs = 230_000L)
        val t2 = track(2, "夜曲", "周杰伦", path = "/b/2.mp3", durationMs = 250_000L)
        val playlist = M3uPlaylist(
            entries = listOf(
                M3uEntry("/missing.mp3", title = "夜曲", artist = "周杰伦", durationSec = 10),
            ),
        )
        val result = M3uCodec.match(playlist, listOf(t1, t2))
        assertTrue(result.trackIds.isEmpty())
        assertEquals(1, result.unmatchedCount)
    }

    @Test
    fun `文件名重复时不按文件名乱选`() {
        val t1 = track(1, "A", "X", path = "/dir1/same.mp3")
        val t2 = track(2, "B", "Y", path = "/dir2/same.mp3")
        val result = M3uCodec.match(
            M3uPlaylist(entries = listOf(M3uEntry("/other/same.mp3"))),
            listOf(t1, t2),
        )
        assertTrue(result.trackIds.isEmpty())
    }

    @Test
    fun `导出 M3U 含 EXTINF 与路径 回读可匹配`() {
        val t1 = track(1, "稻香", "周杰伦", durationMs = 223_000L, path = "/storage/emulated/0/Music/稻香.mp3")
        val t2 = track(2, "无路径", "某人", durationMs = 180_000L, path = null, uriString = "content://media/external/audio/media/2")
        val encoded = M3uCodec.encode("我的\n歌单", listOf(t1, t2))

        assertTrue(encoded.startsWith("#EXTM3U\n"))
        assertTrue(encoded.contains("#PLAYLIST:我的 歌单\n"))
        assertTrue(encoded.contains("#EXTINF:223,周杰伦 - 稻香\n"))
        assertTrue(encoded.contains("content://media/external/audio/media/2\n"))
        assertTrue(!encoded.contains("\n\n"))

        val parsed = M3uCodec.parse(encoded)
        val matched = M3uCodec.match(parsed, listOf(t1, t2))
        assertEquals(listOf(1L, 2L), matched.trackIds)
        assertEquals(0, matched.unmatchedCount)
    }

    @Test
    fun `文件名与歌单重名处理`() {
        assertEquals("playlist.m3u", M3uCodec.exportFileName("   "))
        assertEquals("a_b_c.m3u", M3uCodec.exportFileName("a/b:c"))
        assertEquals("通勤.m3u", M3uCodec.exportFileName("通勤.m3u"))
        assertEquals("导入的歌单", M3uCodec.uniquePlaylistName("  ", emptyList()))
        assertEquals("通勤", M3uCodec.uniquePlaylistName("通勤", listOf("其它")))
        assertEquals("通勤 (2)", M3uCodec.uniquePlaylistName("通勤", listOf("通勤")))
        assertEquals("通勤 (3)", M3uCodec.uniquePlaylistName("通勤", listOf("通勤", "通勤 (2)")))
        assertNotNull(M3uCodec.parse("#EXTM3U"))
    }
}
