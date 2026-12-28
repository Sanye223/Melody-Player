package com.melody.player

import com.melody.player.data.AppSettings
import com.melody.player.data.MediaLibraryRepository
import com.melody.player.data.SettingsRepository
import com.melody.player.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 媒体库扫描相关的纯函数测试：排序、最短时长过滤、排除目录、目录提取，
 * 以及新增设置项的默认值 / 夹取 / 步进。
 *
 * 全部不依赖 Android Context，可在 JVM 上直接运行。
 */
class LibrarySortFilterTest {

    private fun track(
        id: Long,
        title: String = "track-$id",
        artist: String = "artist-$id",
        artistId: Long = id,
        album: String = "album-$id",
        albumId: Long = id,
        durationMs: Long = 200_000L,
        trackNumber: Int = 1,
        year: Int = 0,
        path: String? = "/music/$id.mp3",
        dateAdded: Long = 0L,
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
        uriString = "content://media/external/audio/media/$id",
        dateAdded = dateAdded,
    )

    // ---------- 排序 ----------

    @Test
    fun `sort constants keep their persisted values`() {
        assertEquals(0, MediaLibraryRepository.SORT_TITLE)
        assertEquals(1, MediaLibraryRepository.SORT_RECENT)
        assertEquals(2, MediaLibraryRepository.SORT_ARTIST)
        assertEquals(3, MediaLibraryRepository.SORT_ALBUM)
        assertEquals(4, MediaLibraryRepository.SORT_DURATION)
        assertEquals(5, MediaLibraryRepository.SORT_YEAR)
    }

    @Test
    fun `title sort is ascending`() {
        val input = listOf(track(1, "C"), track(2, "A"), track(3, "B"))
        val sorted = MediaLibraryRepository.sortTracks(input, MediaLibraryRepository.SORT_TITLE)
        assertEquals(listOf("A", "B", "C"), sorted.map { it.title })
    }

    @Test
    fun `unknown sort order falls back to title ascending`() {
        val input = listOf(track(1, "C"), track(2, "A"))
        val sorted = MediaLibraryRepository.sortTracks(input, 99)
        assertEquals(listOf("A", "C"), sorted.map { it.title })
    }

    @Test
    fun `recent sort puts newest first`() {
        val input = listOf(
            track(1, dateAdded = 100L),
            track(2, dateAdded = 300L),
            track(3, dateAdded = 200L),
        )
        val sorted = MediaLibraryRepository.sortTracks(input, MediaLibraryRepository.SORT_RECENT)
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun `artist sort groups by artist then title`() {
        val input = listOf(
            track(1, title = "z", artist = "Bob"),
            track(2, title = "b", artist = "Alice"),
            track(3, title = "a", artist = "Alice"),
        )
        val sorted = MediaLibraryRepository.sortTracks(input, MediaLibraryRepository.SORT_ARTIST)
        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `album sort orders by album then track number then title`() {
        val input = listOf(
            track(1, title = "b", album = "B", trackNumber = 1),
            track(2, title = "z", album = "A", trackNumber = 2),
            track(3, title = "c", album = "A", trackNumber = 1),
            track(4, title = "a", album = "A", trackNumber = 2),
        )
        val sorted = MediaLibraryRepository.sortTracks(input, MediaLibraryRepository.SORT_ALBUM)
        // A 专辑：曲目 1（id3）→ 曲目 2（同曲目号按标题：a=id4 在 z=id2 前）→ B 专辑（id1）
        assertEquals(listOf(3L, 4L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `duration sort is longest first and breaks ties by title`() {
        val input = listOf(
            track(1, title = "a", durationMs = 100L),
            track(2, title = "z", durationMs = 300L),
            track(3, title = "b", durationMs = 300L),
            track(4, title = "c", durationMs = 200L),
        )
        val sorted = MediaLibraryRepository.sortTracks(input, MediaLibraryRepository.SORT_DURATION)
        // 300ms 两首按标题 b=id3 在 z=id2 前
        assertEquals(listOf(3L, 2L, 4L, 1L), sorted.map { it.id })
    }

    @Test
    fun `year sort is newest first with unknown year last and title tiebreak`() {
        val input = listOf(
            track(1, title = "old", year = 2000),
            track(2, title = "new", year = 2024),
            track(3, title = "unknown", year = 0),
            track(4, title = "b", year = 2010),
            track(5, title = "a", year = 2010),
        )
        val sorted = MediaLibraryRepository.sortTracks(input, MediaLibraryRepository.SORT_YEAR)
        assertEquals(listOf(2L, 5L, 4L, 1L, 3L), sorted.map { it.id })
    }

    // ---------- 最短时长过滤 ----------

    @Test
    fun `duration filter keeps tracks at or above threshold`() {
        val input = listOf(
            track(1, durationMs = 0L),
            track(2, durationMs = 14_999L),
            track(3, durationMs = 15_000L),
            track(4, durationMs = 60_000L),
        )
        val filtered = MediaLibraryRepository.filterTracks(input, minDurationMs = 15_000L)
        assertEquals(listOf(3L, 4L), filtered.map { it.id })
    }

    @Test
    fun `zero threshold keeps zero duration tracks`() {
        val input = listOf(track(1, durationMs = 0L), track(2, durationMs = 1L))
        val filtered = MediaLibraryRepository.filterTracks(input, minDurationMs = 0L)
        assertEquals(listOf(1L, 2L), filtered.map { it.id })
    }

    @Test
    fun `default duration filter matches legacy fifteen seconds`() {
        val input = listOf(track(1, durationMs = 15_000L), track(2, durationMs = 15_001L))
        assertEquals(input.map { it.id }, MediaLibraryRepository.filterTracks(input).map { it.id })
        assertEquals(15_000L, MediaLibraryRepository.DEFAULT_MIN_DURATION_MS)
        assertEquals(15_000L, SettingsRepository.DEFAULT_SCAN_DURATION_MS)
    }

    // ---------- 排除目录 ----------

    @Test
    fun `excluded folder removes its tracks including nested subfolders`() {
        val input = listOf(
            track(1, path = "/storage/Music/Rock/a.mp3"),
            track(2, path = "/storage/Music/Rock/Live/b.mp3"),
            track(3, path = "/storage/Music/Rock2/c.mp3"),
            track(4, path = "/storage/Music/Pop/d.mp3"),
        )
        val filtered = MediaLibraryRepository.filterTracks(
            input,
            minDurationMs = 0L,
            excludedDirs = setOf("/storage/Music/Rock"),
        )
        // Rock2 只是前缀相近，不能被误伤
        assertEquals(listOf(3L, 4L), filtered.map { it.id })
    }

    @Test
    fun `excluded folder tolerates trailing slash`() {
        val input = listOf(
            track(1, path = "/storage/Music/Rock/a.mp3"),
            track(2, path = "/storage/Music/Pop/b.mp3"),
        )
        val filtered = MediaLibraryRepository.filterTracks(
            input,
            minDurationMs = 0L,
            excludedDirs = setOf("/storage/Music/Rock/"),
        )
        assertEquals(listOf(2L), filtered.map { it.id })
    }

    @Test
    fun `track without path survives folder exclusion`() {
        val input = listOf(
            track(1, path = "/storage/Music/Rock/a.mp3"),
            track(2, path = null),
            track(3, path = ""),
        )
        val filtered = MediaLibraryRepository.filterTracks(
            input,
            minDurationMs = 0L,
            excludedDirs = setOf("/storage/Music/Rock"),
        )
        assertEquals(listOf(2L, 3L), filtered.map { it.id })
    }

    @Test
    fun `excluding every folder leaves no tracks`() {
        val input = listOf(
            track(1, path = "/storage/Music/A/a.mp3"),
            track(2, path = "/storage/Music/B/b.mp3"),
            track(3, path = "/storage/Music/A/sub/c.mp3"),
        )
        val filtered = MediaLibraryRepository.filterTracks(
            input,
            minDurationMs = 0L,
            excludedDirs = setOf("/storage/Music/A", "/storage/Music/B"),
        )
        assertTrue(filtered.isEmpty())
    }

    @Test
    fun `duration and folder filters apply together`() {
        val input = listOf(
            track(1, path = "/Music/Keep/short.mp3", durationMs = 5_000L),
            track(2, path = "/Music/Keep/long.mp3", durationMs = 20_000L),
            track(3, path = "/Music/Blocked/long.mp3", durationMs = 30_000L),
        )
        val filtered = MediaLibraryRepository.filterTracks(
            input,
            minDurationMs = 15_000L,
            excludedDirs = setOf("/Music/Blocked"),
        )
        assertEquals(listOf(2L), filtered.map { it.id })
    }

    @Test
    fun `folder boundary prevents prefix false positives`() {
        assertTrue(MediaLibraryRepository.isFolderExcluded("/Music", "/Music"))
        assertTrue(MediaLibraryRepository.isFolderExcluded("/Music/Rock", "/Music"))
        assertTrue(MediaLibraryRepository.isFolderExcluded("/Music/Rock", "/Music/"))
        assertTrue(MediaLibraryRepository.isFolderExcluded("/anything", "/"))
        assertFalse(MediaLibraryRepository.isFolderExcluded("/Music2", "/Music"))
        assertFalse(MediaLibraryRepository.isFolderExcluded("/Music/Rock", "/Music/Ro"))
    }

    // ---------- 目录提取 ----------

    @Test
    fun `extract folders dedupes and sorts parent directories`() {
        val tracks = listOf(
            track(1, path = "/music/rock/a.mp3"),
            track(2, path = "/music/pop/b.mp3"),
            track(3, path = "/music/rock/c.mp3"),
            track(4, path = "/music/rock/live/d.mp3"),
            track(5, path = null),
            track(6, path = ""),
            track(7, path = "theme.mp3"),
            track(8, path = "/top.mp3"),
        )
        val folders = MediaLibraryRepository.extractFolders(tracks)
        // 取的是每首曲目的直接父目录：没有曲目直接放在 /music 下，所以 /music 不单独出现
        assertEquals(
            listOf("/", "/music/pop", "/music/rock", "/music/rock/live"),
            folders,
        )
    }

    @Test
    fun `folderOf handles separators and empty paths`() {
        assertEquals("/music", MediaLibraryRepository.folderOf("/music/a.mp3"))
        assertEquals("/", MediaLibraryRepository.folderOf("/a.mp3"))
        assertEquals("C:/Music", MediaLibraryRepository.folderOf("C:\\Music\\a.mp3"))
        assertEquals("/music/album", MediaLibraryRepository.folderOf("/music/album/"))
        assertNull(MediaLibraryRepository.folderOf(null))
        assertNull(MediaLibraryRepository.folderOf(""))
        assertNull(MediaLibraryRepository.folderOf("   "))
        assertNull(MediaLibraryRepository.folderOf("a.mp3"))
    }

    @Test
    fun `no tracks means no folders`() {
        assertTrue(MediaLibraryRepository.extractFolders(emptyList()).isEmpty())
    }

    // ---------- 完整构建流程（纯函数） ----------

    @Test
    fun `buildLibraryData filters tracks and aggregates but keeps all folders`() {
        val raw = listOf(
            track(
                1,
                title = "keep",
                album = "Keep Album",
                albumId = 10L,
                artist = "Keep Artist",
                artistId = 100L,
                path = "/Music/Keep/a.mp3",
                durationMs = 30_000L,
            ),
            track(
                2,
                title = "short",
                album = "Short Album",
                albumId = 20L,
                artist = "Short Artist",
                artistId = 200L,
                path = "/Music/Short/b.mp3",
                durationMs = 5_000L,
            ),
            track(
                3,
                title = "blocked",
                album = "Blocked Album",
                albumId = 30L,
                artist = "Blocked Artist",
                artistId = 300L,
                path = "/Music/Blocked/c.mp3",
                durationMs = 60_000L,
            ),
            track(
                4,
                title = "keep2",
                album = "Keep Album",
                albumId = 10L,
                artist = "Keep Artist",
                artistId = 100L,
                path = "/Music/Keep/d.mp3",
                durationMs = 40_000L,
            ),
        )
        val data = MediaLibraryRepository.buildLibraryData(
            rawTracks = raw,
            sortOrder = MediaLibraryRepository.SORT_TITLE,
            minDurationMs = 15_000L,
            excludedDirs = setOf("/Music/Blocked"),
        )
        assertEquals(listOf(1L, 4L), data.tracks.map { it.id })
        // 目录从「未过滤的原始扫描结果」提取：被排除的、只有短曲的目录都要保留，
        // 否则用户在排除文件夹对话框里没法重新勾选它们
        assertEquals(
            listOf("/Music/Blocked", "/Music/Keep", "/Music/Short"),
            data.folders,
        )
        // 专辑 / 艺术家聚合只使用过滤后的曲目
        assertEquals(listOf(10L), data.albums.map { it.id })
        assertEquals(listOf(100L), data.artists.map { it.id })
    }

    @Test
    fun `buildLibraryData with zero threshold includes zero duration tracks`() {
        val raw = listOf(
            track(1, title = "zero", durationMs = 0L),
            track(2, title = "normal", durationMs = 20_000L),
        )
        val data = MediaLibraryRepository.buildLibraryData(
            rawTracks = raw,
            sortOrder = MediaLibraryRepository.SORT_DURATION,
            minDurationMs = 0L,
        )
        assertEquals(listOf(2L, 1L), data.tracks.map { it.id })
        // 两首曲目同在 /music 目录下，目录只出现一次
        assertEquals(listOf("/music"), data.folders)
    }

    // ---------- 设置项默认值 / 夹取 / 步进 ----------

    @Test
    fun `new settings defaults preserve legacy behavior`() {
        val defaults = AppSettings()
        assertEquals(0, defaults.lyricOffsetMs)
        assertEquals(15_000L, defaults.minDurationMs)
        assertTrue(defaults.excludedDirs.isEmpty())
        assertEquals(0, SettingsRepository.DEFAULT_LYRIC_OFFSET_MS)
        assertEquals(15_000L, SettingsRepository.DEFAULT_SCAN_DURATION_MS)
    }

    @Test
    fun `lyric offset is clamped and stepped in 500ms`() {
        assertEquals(-5_000, SettingsRepository.clampLyricOffsetMs(-9_999))
        assertEquals(5_000, SettingsRepository.clampLyricOffsetMs(9_999))
        assertEquals(250, SettingsRepository.clampLyricOffsetMs(250))
        assertEquals(500, SettingsRepository.stepLyricOffsetMs(0, 1))
        assertEquals(-500, SettingsRepository.stepLyricOffsetMs(0, -1))
        assertEquals(5_000, SettingsRepository.stepLyricOffsetMs(5_000, 1))
        assertEquals(-5_000, SettingsRepository.stepLyricOffsetMs(-5_000, -1))
        assertEquals(5_000, SettingsRepository.stepLyricOffsetMs(4_800, 1))
    }

    @Test
    fun `min duration is clamped and stepped in five seconds`() {
        assertEquals(0L, SettingsRepository.clampMinDurationMs(-1L))
        assertEquals(300_000L, SettingsRepository.clampMinDurationMs(300_001L))
        assertEquals(15_000L, SettingsRepository.clampMinDurationMs(15_000L))
        assertEquals(10_000L, SettingsRepository.stepMinDurationMs(15_000L, -1))
        assertEquals(20_000L, SettingsRepository.stepMinDurationMs(15_000L, 1))
        assertEquals(0L, SettingsRepository.stepMinDurationMs(0L, -1))
        assertEquals(300_000L, SettingsRepository.stepMinDurationMs(300_000L, 1))
        assertEquals(300_000L, SettingsRepository.stepMinDurationMs(298_000L, 1))
    }

    @Test
    fun `blank excluded dirs are dropped`() {
        assertEquals(
            setOf("/Music/Rock"),
            SettingsRepository.sanitizeExcludedDirs(setOf("", "  ", "/Music/Rock")),
        )
        assertTrue(SettingsRepository.sanitizeExcludedDirs(emptySet()).isEmpty())
    }
}
