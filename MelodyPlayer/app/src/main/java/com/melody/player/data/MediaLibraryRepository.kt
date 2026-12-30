package com.melody.player.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.melody.player.data.model.Album
import com.melody.player.data.model.Artist
import com.melody.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

data class LibraryData(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    /**
     * 原始扫描结果里出现过的所有父目录（去重、升序）。
     *
     * 不受当前最短时长 / 排除目录过滤影响：被排除的目录也要留在这里，
     * 用户才能在设置页重新取消勾选。
     */
    val folders: List<String> = emptyList(),
)

/**
 * 通过 MediaStore 扫描设备中的本地音频（MP3 / FLAC / M4A / OGG / WAV ...），
 * 并派生出专辑、艺术家两类聚合数据。
 */
class MediaLibraryRepository(private val context: Context) {

    /**
     * 扫描媒体库并构建专辑 / 艺术家聚合。
     *
     * @param minDurationMs 忽略短于该时长的音频；旧版写死的 15 秒过滤已移到 [filterTracks]，
     *   默认值仍为 15 秒，传 0 表示不按长度过滤。
     * @param excludedDirs 要排除的文件夹路径（含子目录）。
     */
    suspend fun load(
        sortOrder: Int,
        minDurationMs: Long = DEFAULT_MIN_DURATION_MS,
        excludedDirs: Set<String> = emptySet(),
    ): LibraryData = withContext(Dispatchers.IO) {
        buildLibraryData(
            rawTracks = queryTracks(),
            sortOrder = sortOrder,
            minDurationMs = minDurationMs,
            excludedDirs = excludedDirs,
        )
    }

    private fun queryTracks(): List<Track> {
        val resolver = context.contentResolver
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ARTIST_ID,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
        )

        val result = ArrayList<Track>(256)
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

        resolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val artistIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST_ID)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val duration = cursor.getLong(durationCol)

                val rawTitle = cursor.getString(titleCol).orEmpty()
                val rawArtist = cursor.getString(artistCol)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    .orEmpty()
                val rawAlbum = cursor.getString(albumCol)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    .orEmpty()
                val path = if (cursor.isNull(dataCol)) null else cursor.getString(dataCol)
                val rawAlbumId = if (cursor.isNull(albumIdCol)) 0L else cursor.getLong(albumIdCol)
                val rawArtistId = if (cursor.isNull(artistIdCol)) 0L else cursor.getLong(artistIdCol)

                // 有的合辑碟会把 ARTIST 压成歌名（实测《倒带》的 artist 就是"倒带"），
                // 这种标签没有任何信息量：列表会显示成"倒带 · 倒带"，
                // 在线搜歌词也会拼出"倒带 倒带"。判为脏标签，一并走文件名兜底。
                val artistTagDirty = rawArtist.isNotBlank() &&
                    rawArtist.trim().equals(rawTitle.trim(), ignoreCase = true)

                // 没有 ID3 标签的文件（下载来的 MP3 很常见）标签全空，
                // 这时按文件名拆「歌名 - 艺术家」，否则列表里全是"未知曲目/未知艺术家"，
                // 在线歌词和在线封面也没法查。
                val guessed = if (rawArtist.isEmpty()) {
                    FileNameMeta.guesses(path ?: rawTitle).firstOrNull()
                } else if (artistTagDirty) {
                    // 标签是歌名：用文件名纠正。但方向要先判 —— 文件名既可能是
                    // 「歌名 - 歌手」也可能是「歌手 - 歌名」（实测《倒带》是后者：
                    // "蔡依林 - 倒带.flac"），取那一半等于原歌名的做锚点。
                    FileNameMeta.guesses(path ?: rawTitle).firstOrNull { g ->
                        g.title.trim().equals(rawTitle.trim(), ignoreCase = true) ||
                            g.artist.trim().equals(rawTitle.trim(), ignoreCase = true)
                    }
                } else {
                    null
                }
                val useGuess = guessed != null &&
                    (rawTitle.isBlank() || guessed.artist.isNotBlank())

                // 拆出来的「artist」半段正好是原歌名 → 文件名其实是「歌手 - 歌名」
                val guessReversed = guessed != null && rawTitle.isNotBlank() &&
                    guessed.artist.trim().equals(rawTitle.trim(), ignoreCase = true)

                val title = if (useGuess && !guessReversed) guessed!!.title else rawTitle
                val artist = when {
                    // 反序：前一半才是歌手
                    guessReversed -> guessed!!.title
                    useGuess && guessed!!.artist.isNotBlank() -> guessed.artist
                    // 标签是歌名、文件名也拆不出来：宁可显示"未知艺术家"，
                    // 也不要显示"倒带 · 倒带"
                    artistTagDirty -> ""
                    else -> rawArtist
                }

                result += Track(
                    id = id,
                    title = title.takeIf { it.isNotBlank() } ?: "未知曲目",
                    artist = artist.takeIf { it.isNotBlank() } ?: "未知艺术家",
                    // 没有 artistId 时按艺术家名字造一个稳定的负数 id，
                    // 否则所有"未知艺术家"会被并成一组、显示成第一个人的名字。
                    artistId = if (rawArtistId > 0L) rawArtistId else syntheticId(artist),
                    // 没有专辑标签时当成"单曲专辑"，标题用歌名
                    album = rawAlbum.takeIf { it.isNotBlank() } ?: title.ifBlank { "未知专辑" },
                    // 没有有效 albumId 时给每首歌一个稳定的负数 id（-trackId），
                    // 这样封面可以按曲目缓存，而不是所有无标签文件共用一张图
                    albumId = if (rawAlbumId > 0L) rawAlbumId else -id,
                    durationMs = duration,
                    trackNumber = cursor.getInt(trackCol) % 1000,
                    year = cursor.getInt(yearCol),
                    path = path,
                    uriString = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id,
                    ).toString(),
                    dateAdded = cursor.getLong(dateCol) * 1000L,
                )
            }
        }
        return result
    }

    companion object {
        /** 负数合成 id：名字 → 稳定的负数，永远不会和 MediaStore 的真实 id 撞上。 */
        internal fun syntheticId(key: String): Long {
            val text = key.ifBlank { "未知" }
            return -((text.hashCode().toLong() and 0x7FFFFFFFL) + 1L)
        }

        const val SORT_TITLE = 0
        const val SORT_RECENT = 1
        const val SORT_ARTIST = 2
        const val SORT_ALBUM = 3
        const val SORT_DURATION = 4
        const val SORT_YEAR = 5

        /**
         * 默认的最短时长：继续忽略铃声、提示音等短音频。
         * 设置页可调，范围 0~300 秒（[SettingsRepository.MIN_SCAN_DURATION_MS] 起）。
         */
        const val DEFAULT_MIN_DURATION_MS = 15_000L

        /**
         * 过滤 + 排序 + 目录提取 + 专辑 / 艺术家聚合的纯函数版本，不碰 Android API，
         * 方便 JVM 单测覆盖；[load] 只负责用 MediaStore 查出原始曲目再交给它。
         */
        internal fun buildLibraryData(
            rawTracks: List<Track>,
            sortOrder: Int,
            minDurationMs: Long = DEFAULT_MIN_DURATION_MS,
            excludedDirs: Set<String> = emptySet(),
        ): LibraryData {
            val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)
            // 目录必须在过滤前提取：被排除 / 过短的曲目所在文件夹也要能重新勾选
            val folders = extractFolders(rawTracks)
            val tracks = sortTracks(
                filterTracks(rawTracks, minDurationMs, excludedDirs),
                sortOrder,
                collator,
            )

            val albums = tracks
                .groupBy { it.albumId }
                .map { (albumId, list) ->
                    Album(
                        id = albumId,
                        title = list.first().album,
                        artist = list.groupingBy { it.artist }
                            .eachCount()
                            .maxByOrNull { it.value }
                            ?.key
                            ?: list.first().artist,
                        year = list.maxOfOrNull { it.year } ?: 0,
                        tracks = list.sortedWith(
                            compareBy<Track> { track -> track.trackNumber }
                                .thenBy(collator) { it.title }
                        ),
                    )
                }
                .sortedWith(compareBy(collator) { it.title })

            val artists = tracks
                .groupBy { it.artistId }
                .map { (artistId, list) ->
                    Artist(
                        id = artistId,
                        name = list.first().artist,
                        tracks = list.sortedWith(compareBy(collator) { it.title }),
                        albumCount = list.map { it.albumId }.distinct().size,
                    )
                }
                .sortedWith(compareBy(collator) { it.name })

            return LibraryData(
                tracks = tracks,
                albums = albums,
                artists = artists,
                folders = folders,
            )
        }

        /**
         * 按最短时长与排除目录过滤原始曲目。
         *
         * - 时长恰好等于阈值时保留（`duration >= minDurationMs`）；
         * - `minDurationMs <= 0` 时保留 0 时长曲目，即不按长度过滤；
         * - 没有 path 的曲目无法归属目录，排除目录对它不生效；
         * - 排除某个目录会连同其子目录一起排除。
         */
        internal fun filterTracks(
            tracks: List<Track>,
            minDurationMs: Long = DEFAULT_MIN_DURATION_MS,
            excludedDirs: Set<String> = emptySet(),
        ): List<Track> {
            val threshold = minDurationMs.coerceAtLeast(0L)
            val excluded = excludedDirs.filter { it.isNotBlank() }.toSet()
            if (threshold <= 0L && excluded.isEmpty()) return tracks
            return tracks.filter { track ->
                track.durationMs >= threshold && !isExcludedByPath(track.path, excluded)
            }
        }

        /**
         * 按排序方式排列曲目：
         * - [SORT_TITLE] 标题升序
         * - [SORT_RECENT] 添加时间新→旧
         * - [SORT_ARTIST] 艺术家升序，再按标题
         * - [SORT_ALBUM] 专辑升序，再按曲目号，最后按标题
         * - [SORT_DURATION] 时长长→短，同长度按标题
         * - [SORT_YEAR] 年份新→旧，同年份按标题（未知年份 0 排最后）
         * - 其余值回退为标题升序
         */
        internal fun sortTracks(
            tracks: List<Track>,
            sortOrder: Int,
            collator: Collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE),
        ): List<Track> = when (sortOrder) {
            SORT_RECENT -> tracks.sortedByDescending { it.dateAdded }
            SORT_ARTIST -> tracks.sortedWith(
                compareBy<Track, String>(collator) { it.artist }.thenBy(collator) { it.title }
            )
            SORT_ALBUM -> tracks.sortedWith(
                compareBy<Track, String>(collator) { it.album }
                    .thenBy { it.trackNumber }
                    .thenBy(collator) { it.title }
            )
            SORT_DURATION -> tracks.sortedWith(
                compareByDescending<Track> { it.durationMs }.thenBy(collator) { it.title }
            )
            SORT_YEAR -> tracks.sortedWith(
                compareByDescending<Track> { it.year }.thenBy(collator) { it.title }
            )
            else -> tracks.sortedWith(compareBy(collator) { it.title })
        }

        /** 从原始扫描结果提取所有曲目所在父目录，去重并按路径升序排列。 */
        internal fun extractFolders(tracks: List<Track>): List<String> =
            tracks.mapNotNull { folderOf(it.path) }.distinct().sorted()

        /** 取曲目路径的父目录；没有 path、空路径或没有目录分隔符时返回 null。 */
        internal fun folderOf(path: String?): String? {
            val normalized = path?.trim()?.replace('\\', '/') ?: return null
            if (normalized.isEmpty()) return null
            val slash = normalized.lastIndexOf('/')
            if (slash < 0) return null
            val parent = normalized.substring(0, slash).trimEnd('/')
            return parent.ifEmpty { "/" }
        }

        /**
         * [folder] 是否落在被排除的 [excludedDir] 内。
         * 比较前统一分隔符并去掉末尾 `/`，避免 `/Music/`、`/Music` 两种写法不一致；
         * 前缀匹配要求目录边界，`/Music2` 不会被 `/Music` 误伤。
         */
        internal fun isFolderExcluded(folder: String, excludedDir: String): Boolean {
            val f = normalizeDirPath(folder) ?: return false
            val e = normalizeDirPath(excludedDir) ?: return false
            if (f == e) return true
            if (e == "/") return true
            return f.startsWith("$e/")
        }

        /** 曲目路径是否落在任一排除目录内；没有 path 的曲目返回 false。 */
        internal fun isExcludedByPath(path: String?, excludedDirs: Set<String>): Boolean {
            val folder = folderOf(path) ?: return false
            return excludedDirs.any { dir -> isFolderExcluded(folder, dir) }
        }

        /** 统一目录写法：`\` → `/`、去首尾空白；空串视为无效目录。 */
        private fun normalizeDirPath(dir: String): String? {
            val normalized = dir.trim().replace('\\', '/')
            if (normalized.isEmpty()) return null
            val trimmed = normalized.trimEnd('/')
            return trimmed.ifEmpty { "/" }
        }
    }
}
