package com.melody.player

import com.melody.player.data.TrackInfo
import com.melody.player.data.model.Track
import com.melody.player.ui.components.SongDetails
import com.melody.player.ui.components.SongDetailsLogic
import com.melody.player.ui.components.SongFileMeta
import com.melody.player.ui.components.SongMediaMeta
import com.melody.player.ui.components.SongMenuLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * 歌曲菜单与歌曲详情里的纯逻辑测试（不需要设备，也不启动 Compose 运行时）。
 *
 * 覆盖：分享文案、跳到专辑/艺术家的可用性判定、歌曲详情的基础字段与合并优先级、
 * 文件大小 / 时间 / 码率 / 声道 / 文件名的格式化。
 */
class SongMenuLogicTest {

    private fun track(
        id: Long = 11L,
        title: String = "夜曲",
        artist: String = "周杰伦",
        artistId: Long = 201L,
        album: String = "十一月的萧邦",
        albumId: Long = 101L,
        durationMs: Long = 226_000L,
        trackNumber: Int = 3,
        year: Int = 2005,
        path: String? = "/storage/emulated/0/Music/周杰伦/夜曲.flac",
        uriString: String = "content://media/external/audio/media/11",
        dateAdded: Long = 1_700_000_000_000L,
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        durationMs = durationMs,
        trackNumber = trackNumber,
        year = year,
        path = path,
        uriString = uriString,
        dateAdded = dateAdded,
    )

    // ------------------------------------------------------------ 分享文案

    @Test
    fun `share text is prefixed and keeps title and artist`() {
        assertEquals("正在听：夜曲 - 周杰伦", SongMenuLogic.shareText("夜曲", "周杰伦"))
        assertEquals("正在听：晴天 - 周杰伦", SongMenuLogic.shareText("晴天", "周杰伦"))
    }

    @Test
    fun `share text trims and falls back for blank fields`() {
        assertEquals("正在听：晴天 - 周杰伦", SongMenuLogic.shareText(" 晴天 ", " 周杰伦 "))
        assertEquals("正在听：未知曲目 - 未知艺术家", SongMenuLogic.shareText("   ", " "))
        assertEquals("正在听：夜曲 - 未知艺术家", SongMenuLogic.shareText("夜曲", ""))
    }

    // ------------------------------------------------------------ 跳到专辑 / 艺术家

    @Test
    fun `album and artist jumps require positive ids`() {
        assertTrue(SongMenuLogic.canOpenAlbum(101L))
        assertFalse(SongMenuLogic.canOpenAlbum(0L))
        // 无标签曲目在媒体库里的合成 id 是负数（-trackId），不能跳转
        assertFalse(SongMenuLogic.canOpenAlbum(-11L))

        assertTrue(SongMenuLogic.canOpenArtist(201L))
        assertFalse(SongMenuLogic.canOpenArtist(0L))
        assertFalse(SongMenuLogic.canOpenArtist(-11L))
    }

    // ------------------------------------------------------------ 歌曲详情：基础字段

    @Test
    fun `details from track use path and track metadata`() {
        val details = SongDetails.fromTrack(track())

        assertEquals("夜曲.flac", details.fileName)
        assertEquals("/storage/emulated/0/Music/周杰伦/夜曲.flac", details.path)
        assertEquals("FLAC", details.format)
        assertEquals(226_000L, details.durationMs)
        assertEquals(1_700_000_000_000L, details.dateAdded)
        assertEquals(3, details.trackNumber)
        assertEquals(2005, details.year)
        // 这些字段要等异步读取后才有
        assertNull(details.sizeBytes)
        assertNull(details.bitrateKbps)
        assertNull(details.sampleRateHz)
        assertNull(details.bitDepth)
    }

    @Test
    fun `details from track tolerate missing path`() {
        val details = SongDetails.fromTrack(track(path = null))
        assertNull(details.fileName)
        assertNull(details.path)
        assertNull(details.format)
        // 其他字段仍正常
        assertEquals(226_000L, details.durationMs)
        assertEquals(1_700_000_000_000L, details.dateAdded)
    }

    @Test
    fun `details from track ignore non positive date added`() {
        val details = SongDetails.fromTrack(track(dateAdded = 0L))
        assertNull(details.dateAdded)
    }

    // ------------------------------------------------------------ 歌曲详情：合并优先级

    @Test
    fun `details merge prefers media store and track info`() {
        val merged = SongDetails.fromTrack(track()).mergedWith(
            media = SongMediaMeta(
                displayName = "夜曲 (Live).flac",
                sizeBytes = 32_000_000L,
                dateModifiedMs = 1_700_000_100_000L,
                mimeType = "audio/flac",
            ),
            file = SongFileMeta(
                name = "夜曲.flac",
                sizeBytes = 31_000_000L,
                lastModifiedMs = 1_600_000_000_000L,
            ),
            info = TrackInfo(
                format = "FLAC",
                bitDepth = 24,
                bitrateKbps = 1411,
                sampleRateHz = 96000,
                channels = 2,
            ),
        )

        assertEquals("夜曲 (Live).flac", merged.fileName)
        assertEquals(32_000_000L, merged.sizeBytes)
        assertEquals(1_700_000_100_000L, merged.dateModified)
        assertEquals("audio/flac", merged.mimeType)
        assertEquals("FLAC", merged.format)
        assertEquals(24, merged.bitDepth)
        assertEquals(1411, merged.bitrateKbps)
        assertFalse(merged.bitrateEstimated)
        assertEquals(96000, merged.sampleRateHz)
        assertEquals(2, merged.channels)
    }

    @Test
    fun `details merge falls back to file meta when media store is empty`() {
        val merged = SongDetails.fromTrack(track()).mergedWith(
            media = null,
            file = SongFileMeta(
                name = "夜曲.flac",
                sizeBytes = 31_000_000L,
                lastModifiedMs = 1_600_000_000_000L,
            ),
            info = null,
        )

        assertEquals("夜曲.flac", merged.fileName)
        assertEquals(31_000_000L, merged.sizeBytes)
        assertEquals(1_600_000_000_000L, merged.dateModified)
        // TrackInfo 解析失败时，仍保留按后缀猜出来的格式
        assertEquals("FLAC", merged.format)
        assertNull(merged.bitrateKbps)
        assertNull(merged.sampleRateHz)
        assertNull(merged.bitDepth)
    }

    @Test
    fun `details merge keeps base when everything is unavailable`() {
        val base = SongDetails.fromTrack(track())
        val merged = base.mergedWith(media = null, file = null, info = null)
        assertEquals(base, merged)
    }

    @Test
    fun `details merge marks estimated bitrate`() {
        val merged = SongDetails.fromTrack(track()).mergedWith(
            info = TrackInfo(bitrateKbps = 990, bitrateEstimated = true),
        )
        assertEquals(990, merged.bitrateKbps)
        assertTrue(merged.bitrateEstimated)
    }

    // ------------------------------------------------------------ 格式化

    @Test
    fun `file name from path handles both separators and blanks`() {
        assertEquals(
            "夜曲.flac",
            SongDetailsLogic.fileNameFromPath("/storage/emulated/0/Music/夜曲.flac"),
        )
        assertEquals("song.mp3", SongDetailsLogic.fileNameFromPath("C:\\Music\\song.mp3"))
        assertNull(SongDetailsLogic.fileNameFromPath(null))
        assertNull(SongDetailsLogic.fileNameFromPath("  "))
        assertNull(SongDetailsLogic.fileNameFromPath("/storage/emulated/0/Music/"))
    }

    @Test
    fun `format file size uses readable units`() {
        assertNull(SongDetailsLogic.formatFileSize(0L))
        assertNull(SongDetailsLogic.formatFileSize(-1L))
        assertEquals("800 B", SongDetailsLogic.formatFileSize(800L))
        assertEquals("1.0 KB", SongDetailsLogic.formatFileSize(1024L))
        assertEquals("52.9 MB", SongDetailsLogic.formatFileSize(55_500_000L))
        assertEquals("1.00 GB", SongDetailsLogic.formatFileSize(1_073_741_824L))
    }

    @Test
    fun `format date time honors the given time zone`() {
        val millis = 1_700_000_000_000L
        assertEquals(
            "2023-11-15 06:13",
            SongDetailsLogic.formatDateTime(millis, TimeZone.getTimeZone("Asia/Shanghai")),
        )
        assertEquals(
            "2023-11-14 22:13",
            SongDetailsLogic.formatDateTime(millis, TimeZone.getTimeZone("UTC")),
        )
    }

    @Test
    fun `format bitrate marks estimated values`() {
        assertNull(SongDetailsLogic.formatBitrate(null))
        assertNull(SongDetailsLogic.formatBitrate(0))
        assertNull(SongDetailsLogic.formatBitrate(-5))
        assertEquals("320 kb/s", SongDetailsLogic.formatBitrate(320))
        assertEquals("990 kb/s（估算）", SongDetailsLogic.formatBitrate(990, estimated = true))
        // 0 / 负数即使带估算标记也不展示
        assertNull(SongDetailsLogic.formatBitrate(0, estimated = true))
    }

    @Test
    fun `format channels`() {
        assertNull(SongDetailsLogic.formatChannels(null))
        assertNull(SongDetailsLogic.formatChannels(0))
        assertNull(SongDetailsLogic.formatChannels(-2))
        assertEquals("单声道", SongDetailsLogic.formatChannels(1))
        assertEquals("立体声", SongDetailsLogic.formatChannels(2))
        assertEquals("6 声道", SongDetailsLogic.formatChannels(6))
    }
}
