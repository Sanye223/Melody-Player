package com.melody.player

import com.melody.player.data.AppSettings
import com.melody.player.data.LibraryOrdering
import com.melody.player.data.Playlist
import com.melody.player.data.SettingsRepository
import com.melody.player.data.model.Album
import com.melody.player.data.model.Artist
import com.melody.player.data.model.Track
import com.melody.player.ui.theme.AppearanceOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 列表页 Metro 菜单：网格大小、专辑 / 艺术家 / 歌单排序与专辑艺术家视图（纯 JVM）。 */
class LibraryOrderingTest {

    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        albumId: Long = 100 + id,
        year: Int = 2000,
        dateAdded: Long = 0L,
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = 1000 + id,
        album = album,
        albumId = albumId,
        durationMs = 180_000L,
        trackNumber = id.toInt(),
        year = year,
        path = null,
        uriString = "content://x/$id",
        dateAdded = dateAdded,
    )

    private fun album(
        id: Long,
        title: String,
        artist: String,
        year: Int = 2000,
        tracks: List<Track> = listOf(track(id, title, artist, title, id, year)),
    ) = Album(id = id, title = title, artist = artist, year = year, tracks = tracks)

    private fun artist(id: Long, name: String) = Artist(
        id = id,
        name = name,
        tracks = listOf(track(id, "Song", name, "Album", id)),
        albumCount = 1,
    )

    @Test
    fun `网格大小夹在 1 到 4 且默认值保持旧排版`() {
        assertEquals(1, SettingsRepository.clampGridSize(0))
        assertEquals(4, SettingsRepository.clampGridSize(99))
        assertEquals(4, SettingsRepository.clampGridSize(8))
        assertEquals(1, LibraryOrdering.normalizeGridSize(-3))
        assertEquals(4, LibraryOrdering.normalizeGridSize(20))
        val defaults = AppSettings()
        assertEquals(1, defaults.songGridSize)
        assertEquals(2, defaults.albumGridSize)
        assertEquals(2, defaults.artistGridSize)
        assertEquals(1, defaults.playlistGridSize)
        assertEquals(0, defaults.songGridStyle)
        assertEquals(false, defaults.showAlbumArtists)
        assertEquals(4, AppearanceOptions.gridSizes.size)
        assertEquals((1..4).toList(), AppearanceOptions.gridSizes.map { it.id })
    }

    @Test
    fun `专辑排序覆盖名称正反序艺术家年份添加时间与歌曲数`() {
        val old = album(1, "Bravo", "Zed", year = 2010, tracks = listOf(
            track(1, "b", "Zed", "Bravo", 1, 2010, dateAdded = 100L),
        ))
        val new = album(2, "Alpha", "Amy", year = 2020, tracks = listOf(
            track(2, "a", "Amy", "Alpha", 2, 2020, dateAdded = 500L),
            track(3, "c", "Amy", "Alpha", 2, 2020, dateAdded = 300L),
        ))
        val third = album(3, "Charlie", "Mike", year = 2000, tracks = listOf(
            track(4, "d", "Mike", "Charlie", 3, 2000, dateAdded = 200L),
        ))
        val albums = listOf(old, new, third)

        assertEquals(listOf(2L, 1L, 3L), LibraryOrdering.sortAlbums(albums, LibraryOrdering.ALBUM_SORT_TITLE_ASC).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), LibraryOrdering.sortAlbums(albums, LibraryOrdering.ALBUM_SORT_TITLE_DESC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), LibraryOrdering.sortAlbums(albums, LibraryOrdering.ALBUM_SORT_ARTIST).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), LibraryOrdering.sortAlbums(albums, LibraryOrdering.ALBUM_SORT_YEAR).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), LibraryOrdering.sortAlbums(albums, LibraryOrdering.ALBUM_SORT_RECENT).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), LibraryOrdering.sortAlbums(albums, LibraryOrdering.ALBUM_SORT_SONG_COUNT).map { it.id })
    }

    @Test
    fun `艺术家排序支持名称正反序且选项 id 对齐`() {
        val artists = listOf(artist(1, "Zed"), artist(2, "Amy"), artist(3, "Mike"))
        assertEquals(listOf(2L, 3L, 1L), LibraryOrdering.sortArtists(artists, LibraryOrdering.ARTIST_SORT_NAME_ASC).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), LibraryOrdering.sortArtists(artists, LibraryOrdering.ARTIST_SORT_NAME_DESC).map { it.id })
        assertEquals((0..1).toList(), AppearanceOptions.artistSortOptions.map { it.id })
        assertEquals((0..5).toList(), AppearanceOptions.albumSortOptions.map { it.id })
    }

    @Test
    fun `歌单排序支持名称与创建时间`() {
        val playlists = listOf(
            Playlist(id = 1, name = "Bravo", createdAt = 300L),
            Playlist(id = 2, name = "Alpha", createdAt = 100L),
            Playlist(id = 3, name = "Charlie", createdAt = 200L),
        )
        assertEquals(listOf(2L, 1L, 3L), LibraryOrdering.sortPlaylists(playlists, LibraryOrdering.PLAYLIST_SORT_NAME_ASC).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), LibraryOrdering.sortPlaylists(playlists, LibraryOrdering.PLAYLIST_SORT_NAME_DESC).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), LibraryOrdering.sortPlaylists(playlists, LibraryOrdering.PLAYLIST_SORT_RECENT).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), LibraryOrdering.sortPlaylists(playlists, LibraryOrdering.PLAYLIST_SORT_OLDEST).map { it.id })
        assertEquals((0..3).toList(), AppearanceOptions.playlistSortOptions.map { it.id })
    }

    @Test
    fun `显示专辑艺术家时按专辑主艺术家聚合并保留歌曲`() {
        val a1 = track(1, "One", artist = "Singer A", album = "Album X", albumId = 10)
        val a2 = track(2, "Two", artist = "Singer B", album = "Album X", albumId = 10)
        val b1 = track(3, "Three", artist = "Singer C", album = "Album Y", albumId = 20)
        val albums = listOf(
            Album(10, "Album X", "Singer A", 2020, listOf(a1, a2)),
            Album(20, "Album Y", "Singer C", 2021, listOf(b1)),
        )
        val grouped = LibraryOrdering.artistsByAlbumArtist(albums, fallback = emptyList())
        assertEquals(listOf("Singer A", "Singer C"), grouped.map { it.name })
        assertEquals(2, grouped.first().tracks.size)
        assertEquals(1, grouped.first().albumCount)
        assertEquals(grouped.map { it.id }.distinct().size, grouped.size)
        assertTrue(LibraryOrdering.artistsByAlbumArtist(emptyList(), fallback = listOf(artist(9, "Fallback"))).isNotEmpty())
    }

    @Test
    fun `排序越界值回退到默认排序`() {
        val albums = listOf(album(1, "B", "x"), album(2, "A", "x"))
        assertEquals(listOf(2L, 1L), LibraryOrdering.sortAlbums(albums, 99).map { it.id })
        assertEquals(listOf(2L, 1L), LibraryOrdering.sortAlbums(albums, -1).map { it.id })
    }
}
