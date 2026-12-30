package com.melody.player.data

import com.melody.player.data.model.Album
import com.melody.player.data.model.Artist
import java.text.Collator
import java.util.Locale

/**
 * 专辑 / 艺术家 / 歌单页的排序与「专辑艺术家」视图（纯 JVM，便于单测）。
 *
 * 歌曲排序和扫描仍由 [MediaLibraryRepository] 负责；这里只处理各列表页右上角
 * Metro 菜单里的排序选项，不改媒体库数据本身。中文排序沿用扫描时的
 * `Collator(Locale.SIMPLIFIED_CHINESE)`，保证和歌曲列表口径一致。
 */
object LibraryOrdering {

    // 专辑排序：与 `AppearanceOptions.albumSortOptions` 的 id 一一对应。
    const val ALBUM_SORT_TITLE_ASC = 0
    const val ALBUM_SORT_TITLE_DESC = 1
    const val ALBUM_SORT_ARTIST = 2
    const val ALBUM_SORT_YEAR = 3
    const val ALBUM_SORT_RECENT = 4
    const val ALBUM_SORT_SONG_COUNT = 5

    // 艺术家排序：A-Z / Z-A。
    const val ARTIST_SORT_NAME_ASC = 0
    const val ARTIST_SORT_NAME_DESC = 1

    // 歌单排序：名称正反序 / 最近创建 / 最早创建。
    const val PLAYLIST_SORT_NAME_ASC = 0
    const val PLAYLIST_SORT_NAME_DESC = 1
    const val PLAYLIST_SORT_RECENT = 2
    const val PLAYLIST_SORT_OLDEST = 3

    const val MIN_GRID_SIZE = 1
    /** 列表页右上角「网格大小」只提供 1~4 列（对齐上游可见的 4 档），超过 4 的旧值夹回 4。 */
    const val MAX_GRID_SIZE = 4

    fun normalizeGridSize(size: Int): Int = size.coerceIn(MIN_GRID_SIZE, MAX_GRID_SIZE)

    fun normalizeAlbumSort(order: Int): Int = order.coerceIn(ALBUM_SORT_TITLE_ASC, ALBUM_SORT_SONG_COUNT)

    fun normalizeArtistSort(order: Int): Int = order.coerceIn(ARTIST_SORT_NAME_ASC, ARTIST_SORT_NAME_DESC)

    fun normalizePlaylistSort(order: Int): Int = order.coerceIn(PLAYLIST_SORT_NAME_ASC, PLAYLIST_SORT_OLDEST)

    private fun defaultCollator(): Collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)

    /**
     * 排序专辑：
     * - 0 A-Z（标题升序）
     * - 1 Z-A（标题降序）
     * - 2 按艺术家（艺术家升序，再标题）
     * - 3 按年份（新→旧，同年份按标题）
     * - 4 按添加时间（该专辑内最新曲目的添加时间，新→旧）
     * - 5 按歌曲数量（多→少，同数量按标题）
     */
    fun sortAlbums(
        albums: List<Album>,
        order: Int,
        collator: Collator = defaultCollator(),
    ): List<Album> {
        fun byTitleAsc(a: Album, b: Album): Int = collator.compare(a.title, b.title)
        fun byTitleDesc(a: Album, b: Album): Int = collator.compare(b.title, a.title)

        return when (normalizeAlbumSort(order)) {
            ALBUM_SORT_TITLE_DESC -> albums.sortedWith(Comparator(::byTitleDesc))
            ALBUM_SORT_ARTIST -> albums.sortedWith(
                Comparator<Album> { a, b ->
                    val byArtist = collator.compare(a.artist, b.artist)
                    if (byArtist != 0) byArtist else byTitleAsc(a, b)
                },
            )
            ALBUM_SORT_YEAR -> albums.sortedWith(
                Comparator<Album> { a, b ->
                    val byYear = b.year.compareTo(a.year)
                    if (byYear != 0) byYear else byTitleAsc(a, b)
                },
            )
            ALBUM_SORT_RECENT -> albums.sortedWith(
                Comparator<Album> { a, b ->
                    val aAdded = a.tracks.maxOfOrNull { it.dateAdded } ?: 0L
                    val bAdded = b.tracks.maxOfOrNull { it.dateAdded } ?: 0L
                    val byAdded = bAdded.compareTo(aAdded)
                    if (byAdded != 0) byAdded else byTitleAsc(a, b)
                },
            )
            ALBUM_SORT_SONG_COUNT -> albums.sortedWith(
                Comparator<Album> { a, b ->
                    val byCount = b.tracks.size.compareTo(a.tracks.size)
                    if (byCount != 0) byCount else byTitleAsc(a, b)
                },
            )
            else -> albums.sortedWith(Comparator(::byTitleAsc))
        }
    }

    /** 艺术家排序：0 名称 A-Z，1 名称 Z-A。 */
    fun sortArtists(
        artists: List<Artist>,
        order: Int,
        collator: Collator = defaultCollator(),
    ): List<Artist> = when (normalizeArtistSort(order)) {
        ARTIST_SORT_NAME_DESC -> artists.sortedWith(
            Comparator { a, b -> collator.compare(b.name, a.name) },
        )
        else -> artists.sortedWith(
            Comparator { a, b -> collator.compare(a.name, b.name) },
        )
    }

    /** 歌单排序：0 名称 A-Z，1 名称 Z-A，2 最近创建（新→旧），3 最早创建（旧→新）。 */
    fun sortPlaylists(
        playlists: List<Playlist>,
        order: Int,
        collator: Collator = defaultCollator(),
    ): List<Playlist> = when (normalizePlaylistSort(order)) {
        PLAYLIST_SORT_NAME_DESC -> playlists.sortedWith(
            Comparator { a, b ->
                val byName = collator.compare(b.name, a.name)
                if (byName != 0) byName else b.id.compareTo(a.id)
            },
        )
        PLAYLIST_SORT_RECENT -> playlists.sortedWith(
            Comparator { a, b ->
                val byCreated = b.createdAt.compareTo(a.createdAt)
                if (byCreated != 0) byCreated else b.id.compareTo(a.id)
            },
        )
        PLAYLIST_SORT_OLDEST -> playlists.sortedWith(
            Comparator { a, b ->
                val byCreated = a.createdAt.compareTo(b.createdAt)
                if (byCreated != 0) byCreated else a.id.compareTo(b.id)
            },
        )
        else -> playlists.sortedWith(
            Comparator { a, b ->
                val byName = collator.compare(a.name, b.name)
                if (byName != 0) byName else a.id.compareTo(b.id)
            },
        )
    }

    /**
     * 按「专辑艺术家」聚合艺术家列表（艺术家页的「显示专辑艺术家」开关）。
     *
     * MediaStore 扫描没有单独保留 album artist 标签，这里用专辑的主艺术家
     * （[Album.artist]，即该专辑里出现最多的曲目艺术家）作为专辑艺术家的近似：
     * 同一张合辑的曲目会被归到同一个名字下，而不是按每首歌各自的歌手拆开。
     */
    fun artistsByAlbumArtist(
        albums: List<Album>,
        fallback: List<Artist>,
        collator: Collator = defaultCollator(),
    ): List<Artist> {
        if (albums.isEmpty()) return fallback
        return albums
            .groupBy { it.artist }
            .map { (name, albumList) ->
                val tracks = albumList.flatMap { it.tracks }
                Artist(
                    id = syntheticArtistId(name),
                    name = name,
                    tracks = tracks.sortedWith(Comparator { a, b -> collator.compare(a.title, b.title) }),
                    albumCount = albumList.size,
                )
            }
            .sortedWith(Comparator { a, b -> collator.compare(a.name, b.name) })
    }

    /** 与 [MediaLibraryRepository.syntheticId] 同一算法，保证同一专辑艺术家名字得到稳定 id。 */
    internal fun syntheticArtistId(name: String): Long {
        val text = name.ifBlank { "未知" }
        return -((text.hashCode().toLong() and 0x7FFFFFFFL) + 1L)
    }

}
