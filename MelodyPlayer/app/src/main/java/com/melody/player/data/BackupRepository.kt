package com.melody.player.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** 一次备份包含的全部数据（设置、歌单、收藏、播放历史与手动歌词）。 */
data class BackupData(
    val format: String = BackupRepository.FORMAT,
    val version: Int = BackupRepository.VERSION,
    val exportedAt: Long = 0L,
    val appVersion: String = "",
    val settings: AppSettings = AppSettings(),
    val playlists: List<Playlist> = emptyList(),
    val favorites: Set<Long> = emptySet(),
    val playStats: Map<Long, PlayStat> = emptyMap(),
    val playEvents: List<PlayEvent> = emptyList(),
    val manualLyrics: Map<Long, String> = emptyMap(),
)

sealed interface RestoreResult {
    data class Success(val data: BackupData, val merged: Boolean) : RestoreResult
    data class Failure(val message: String) : RestoreResult
}

/**
 * 备份与恢复：单个 JSON 文件包含全部设置、歌单、收藏、播放历史与手动导入歌词；
 * 不包含音乐文件与封面缓存。
 *
 * [encode] / [decode] / [mergePlaylists] / [mergeStats] 等纯逻辑可在 JVM 单元测试直接覆盖。
 */
object BackupRepository {

    const val FORMAT = "melody-backup"
    const val VERSION = 1
    private const val MAX_BACKUP_BYTES = 20 * 1024 * 1024

    // ------------------------------------------------------------------ 编码

    fun encode(data: BackupData): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", data.exportedAt)
        root.put("appVersion", data.appVersion)
        root.put("settings", encodeSettings(data.settings))

        val playlists = JSONArray()
        data.playlists.forEach { playlist ->
            val obj = JSONObject()
            obj.put("id", playlist.id)
            obj.put("name", playlist.name)
            obj.put("createdAt", playlist.createdAt)
            obj.put("trackIds", JSONArray(playlist.trackIds))
            playlists.put(obj)
        }
        root.put("playlists", playlists)

        root.put("favorites", JSONArray(data.favorites.sorted()))

        val stats = JSONArray()
        data.playStats.entries.sortedBy { it.key }.forEach { (trackId, stat) ->
            val obj = JSONObject()
            obj.put("trackId", trackId)
            obj.put("count", stat.count)
            obj.put("lastPlayedAt", stat.lastPlayedAt)
            stats.put(obj)
        }
        root.put("playStats", stats)

        val events = JSONArray()
        data.playEvents.sortedBy { it.playedAt }.forEach { event ->
            val obj = JSONObject()
            obj.put("trackId", event.trackId)
            obj.put("playedAt", event.playedAt)
            obj.put("durationMs", event.durationMs)
            obj.put("listenedMs", event.listenedMs)
            events.put(obj)
        }
        root.put("playEvents", events)

        val lyrics = JSONArray()
        data.manualLyrics.entries.sortedBy { it.key }.forEach { (trackId, content) ->
            val obj = JSONObject()
            obj.put("trackId", trackId)
            obj.put("content", content)
            lyrics.put(obj)
        }
        root.put("manualLyrics", lyrics)
        return root.toString(2)
    }

    private fun encodeSettings(s: AppSettings): JSONObject = JSONObject().apply {
        put("themeMode", s.themeMode)
        put("dynamicColor", s.dynamicColor)
        put("sortOrder", s.sortOrder)
        put("onlineLyrics", s.onlineLyrics)
        put("onlineArtwork", s.onlineArtwork)
        put("onlineArtistImages", s.onlineArtistImages)
        put("showTrackInfo", s.showTrackInfo)
        put("lyricFontScale", s.lyricFontScale.toDouble())
        put("lyricSpacing", s.lyricSpacing)
        put("historySort", s.historySort)
        put("lyricOffsetMs", s.lyricOffsetMs)
        put("minDurationMs", s.minDurationMs)
        put("excludedDirs", JSONArray(s.excludedDirs.sorted()))
        put("homeArtistGridStyle", s.homeArtistGridStyle)
        put("homeAlbumGridStyle", s.homeAlbumGridStyle)
        put("showHomeBanner", s.showHomeBanner)
        put("showHomeSuggestions", s.showHomeSuggestions)
        put("artistGridStyle", s.artistGridStyle)
        put("albumGridStyle", s.albumGridStyle)
        put("playlistStyle", s.playlistStyle)
        put("songGridSize", s.songGridSize)
        put("albumGridSize", s.albumGridSize)
        put("artistGridSize", s.artistGridSize)
        put("playlistGridSize", s.playlistGridSize)
        put("songGridStyle", s.songGridStyle)
        put("albumSortOrder", s.albumSortOrder)
        put("artistSortOrder", s.artistSortOrder)
        put("playlistSortOrder", s.playlistSortOrder)
        put("showAlbumArtists", s.showAlbumArtists)
        put("playbackTheme", s.playbackTheme)
        put("albumCoverTransform", s.albumCoverTransform)
        put("carouselEffect", s.carouselEffect)
        put("snowfall", s.snowfall)
        put("blurAmount", s.blurAmount)
        put("playerActionButtons", JSONArray(s.playerActionButtons))
        put("amoledBlack", s.amoledBlack)
        put("useManropeFont", s.useManropeFont)
        put("accentColor", s.accentColor)
        put("wallpaperAccent", s.wallpaperAccent)
        put("desaturatedColor", s.desaturatedColor)
        put("adaptiveColorApp", s.adaptiveColorApp)
        put("language", s.language)
        put("autoCheckUpdates", s.autoCheckUpdates)
        put("lastUpdateCheckAt", s.lastUpdateCheckAt)
        put("latestKnownVersion", s.latestKnownVersion)
        put("latestReleaseUrl", s.latestReleaseUrl)
        put("playbackSpeed", s.playbackSpeed.toDouble())
        put("playbackPitchSemitones", s.playbackPitchSemitones)
        put("equalizerEnabled", s.equalizerEnabled)
        put("equalizerPreset", s.equalizerPreset)
        put("equalizerBandLevels", JSONArray(s.equalizerBandLevels))
        put("resumePlayback", s.resumePlayback)
        put("appIcon", s.appIcon)
    }

    // ------------------------------------------------------------------ 解码

    /** 解析备份文件；格式/版本不对或不是合法 JSON 时返回 null，绝不抛异常。 */
    fun decode(raw: String): BackupData? {
        if (raw.isBlank()) return null
        return try {
            val root = JSONObject(raw)
            if (root.optString("format") != FORMAT) return null
            val version = root.optInt("version", 0)
            if (version !in 1..VERSION) return null
            val settings = root.optJSONObject("settings")?.let { decodeSettings(it) } ?: AppSettings()
            val playlists = root.optJSONArray("playlists")?.let { PlaylistCodec.decode(it.toString()) }
                ?: emptyList()
            val favorites = LinkedHashSet<Long>()
            root.optJSONArray("favorites")?.let { array ->
                for (i in 0 until array.length()) {
                    val id = array.optLong(i, 0L)
                    if (id > 0L) favorites.add(id)
                }
            }
            val stats = LinkedHashMap<Long, PlayStat>()
            root.optJSONArray("playStats")?.let { array ->
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optLong("trackId", 0L)
                    if (id <= 0L) continue
                    val count = obj.optInt("count", 0).coerceAtLeast(0)
                    val last = obj.optLong("lastPlayedAt", 0L).coerceAtLeast(0L)
                    stats[id] = PlayStat(count, last)
                }
            }
            val playEvents = ArrayList<PlayEvent>()
            root.optJSONArray("playEvents")?.let { array ->
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optLong("trackId", 0L)
                    val playedAt = obj.optLong("playedAt", 0L)
                    val duration = obj.optLong("durationMs", 0L).coerceAtLeast(0L)
                    val listened = obj.optLong("listenedMs", 0L).coerceAtLeast(0L)
                    if (id > 0L && playedAt > 0L) {
                        playEvents += PlayEvent(id, playedAt, duration, listened)
                    }
                }
            }
            val lyrics = LinkedHashMap<Long, String>()
            root.optJSONArray("manualLyrics")?.let { array ->
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optLong("trackId", 0L)
                    val content = obj.optString("content", "")
                    if (id > 0L && content.isNotBlank()) lyrics[id] = content
                }
            }
            BackupData(
                exportedAt = root.optLong("exportedAt", 0L).coerceAtLeast(0L),
                appVersion = root.optString("appVersion", ""),
                settings = settings,
                playlists = playlists,
                favorites = favorites,
                playStats = stats,
                playEvents = PlayStatsRepository.sanitizeEvents(playEvents),
                manualLyrics = lyrics,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeSettings(obj: JSONObject): AppSettings {
        val defaults = AppSettings()
        val bands = obj.optJSONArray("equalizerBandLevels")?.let { array ->
            List(array.length()) { index -> array.optInt(index, 0) }
        } ?: defaults.equalizerBandLevels
        val excluded = obj.optJSONArray("excludedDirs")?.let { array ->
            buildSet {
                for (i in 0 until array.length()) {
                    val dir = array.optString(i, "")
                    if (dir.isNotBlank()) add(dir)
                }
            }
        } ?: emptySet()
        val actionButtonIds = obj.optJSONArray("playerActionButtons")?.let { array ->
            buildList {
                for (i in 0 until array.length()) {
                    val raw = array.optString(i, "")
                    if (raw.isNotBlank()) add(raw)
                }
            }
        }
        val playerActionButtons = when {
            actionButtonIds == null -> defaults.playerActionButtons
            actionButtonIds.isEmpty() -> emptyList()
            else -> PlayerActionButtons.sanitizeIds(actionButtonIds)
                .ifEmpty { PlayerActionButtons.DEFAULT_IDS }
        }
        return AppSettings(
            themeMode = obj.optInt("themeMode", defaults.themeMode).coerceIn(0, 2),
            dynamicColor = obj.optBoolean("dynamicColor", defaults.dynamicColor),
            sortOrder = obj.optInt("sortOrder", defaults.sortOrder),
            onlineLyrics = obj.optBoolean("onlineLyrics", defaults.onlineLyrics),
            onlineArtwork = obj.optBoolean("onlineArtwork", defaults.onlineArtwork),
            onlineArtistImages = obj.optBoolean("onlineArtistImages", defaults.onlineArtistImages),
            showTrackInfo = obj.optBoolean("showTrackInfo", defaults.showTrackInfo),
            lyricFontScale = obj.optDouble("lyricFontScale", defaults.lyricFontScale.toDouble())
                .toFloat()
                .coerceIn(SettingsRepository.MIN_LYRIC_FONT_SCALE, SettingsRepository.MAX_LYRIC_FONT_SCALE),
            lyricSpacing = obj.optInt("lyricSpacing", defaults.lyricSpacing)
                .coerceIn(SettingsRepository.MIN_LYRIC_SPACING, SettingsRepository.MAX_LYRIC_SPACING),
            historySort = obj.optInt("historySort", defaults.historySort).coerceIn(0, 1),
            lyricOffsetMs = SettingsRepository.clampLyricOffsetMs(
                obj.optInt("lyricOffsetMs", defaults.lyricOffsetMs)
            ),
            minDurationMs = SettingsRepository.clampMinDurationMs(
                obj.optLong("minDurationMs", defaults.minDurationMs)
            ),
            excludedDirs = SettingsRepository.sanitizeExcludedDirs(excluded),
            homeArtistGridStyle = SettingsRepository.clampHomeGridStyle(
                obj.optInt("homeArtistGridStyle", defaults.homeArtistGridStyle)
            ),
            homeAlbumGridStyle = SettingsRepository.clampHomeGridStyle(
                obj.optInt("homeAlbumGridStyle", defaults.homeAlbumGridStyle)
            ),
            showHomeBanner = obj.optBoolean("showHomeBanner", defaults.showHomeBanner),
            showHomeSuggestions = obj.optBoolean("showHomeSuggestions", defaults.showHomeSuggestions),
            artistGridStyle = SettingsRepository.clampListGridStyle(
                obj.optInt("artistGridStyle", defaults.artistGridStyle)
            ),
            albumGridStyle = SettingsRepository.clampListGridStyle(
                obj.optInt("albumGridStyle", defaults.albumGridStyle)
            ),
            playlistStyle = SettingsRepository.clampPlaylistStyle(
                obj.optInt("playlistStyle", defaults.playlistStyle)
            ),
            songGridSize = SettingsRepository.clampGridSize(
                obj.optInt("songGridSize", defaults.songGridSize)
            ),
            albumGridSize = SettingsRepository.clampGridSize(
                obj.optInt("albumGridSize", defaults.albumGridSize)
            ),
            artistGridSize = SettingsRepository.clampGridSize(
                obj.optInt("artistGridSize", defaults.artistGridSize)
            ),
            playlistGridSize = SettingsRepository.clampGridSize(
                obj.optInt("playlistGridSize", defaults.playlistGridSize)
            ),
            songGridStyle = SettingsRepository.clampListGridStyle(
                obj.optInt("songGridStyle", defaults.songGridStyle)
            ),
            albumSortOrder = SettingsRepository.clampAlbumSortOrder(
                obj.optInt("albumSortOrder", defaults.albumSortOrder)
            ),
            artistSortOrder = SettingsRepository.clampArtistSortOrder(
                obj.optInt("artistSortOrder", defaults.artistSortOrder)
            ),
            playlistSortOrder = SettingsRepository.clampPlaylistSortOrder(
                obj.optInt("playlistSortOrder", defaults.playlistSortOrder)
            ),
            showAlbumArtists = obj.optBoolean("showAlbumArtists", defaults.showAlbumArtists),
            playbackTheme = SettingsRepository.clampPlaybackTheme(
                obj.optInt("playbackTheme", defaults.playbackTheme)
            ),
            albumCoverTransform = SettingsRepository.clampCoverTransform(
                obj.optInt("albumCoverTransform", defaults.albumCoverTransform)
            ),
            carouselEffect = obj.optBoolean("carouselEffect", defaults.carouselEffect),
            snowfall = obj.optBoolean("snowfall", defaults.snowfall),
            blurAmount = SettingsRepository.clampBlurAmount(
                obj.optInt("blurAmount", defaults.blurAmount)
            ),
            playerActionButtons = playerActionButtons,
            amoledBlack = obj.optBoolean("amoledBlack", defaults.amoledBlack),
            useManropeFont = obj.optBoolean("useManropeFont", defaults.useManropeFont),
            accentColor = obj.optInt("accentColor", defaults.accentColor),
            wallpaperAccent = obj.optBoolean("wallpaperAccent", defaults.wallpaperAccent),
            desaturatedColor = obj.optBoolean("desaturatedColor", defaults.desaturatedColor),
            adaptiveColorApp = obj.optBoolean("adaptiveColorApp", defaults.adaptiveColorApp),
            language = SettingsRepository.clampLanguage(
                obj.optString("language", defaults.language)
            ),
            autoCheckUpdates = obj.optBoolean("autoCheckUpdates", defaults.autoCheckUpdates),
            lastUpdateCheckAt = obj.optLong("lastUpdateCheckAt", defaults.lastUpdateCheckAt)
                .coerceAtLeast(0L),
            latestKnownVersion = obj.optString("latestKnownVersion", defaults.latestKnownVersion),
            latestReleaseUrl = obj.optString("latestReleaseUrl", defaults.latestReleaseUrl),
            playbackSpeed = SettingsRepository.clampPlaybackSpeed(
                obj.optDouble("playbackSpeed", defaults.playbackSpeed.toDouble()).toFloat()
            ),
            playbackPitchSemitones = SettingsRepository.clampPitchSemitones(
                obj.optInt("playbackPitchSemitones", defaults.playbackPitchSemitones)
            ),
            equalizerEnabled = obj.optBoolean("equalizerEnabled", defaults.equalizerEnabled),
            equalizerPreset = SettingsRepository.clampEqualizerPreset(
                obj.optString("equalizerPreset", defaults.equalizerPreset)
            ),
            equalizerBandLevels = SettingsRepository.clampEqualizerBands(bands),
            resumePlayback = obj.optBoolean("resumePlayback", defaults.resumePlayback),
            appIcon = SettingsRepository.clampAppIcon(obj.optString("appIcon", defaults.appIcon)),
        )
    }

    // ------------------------------------------------------------------ 合并纯逻辑

    /** 合并歌单：同名歌单合并曲目（去重），不同名歌单保留并避开 ID 冲突。 */
    fun mergePlaylists(existing: List<Playlist>, incoming: List<Playlist>): List<Playlist> {
        val result = existing.toMutableList()
        var nextId = maxOf(
            existing.maxOfOrNull { it.id } ?: 0L,
            incoming.maxOfOrNull { it.id } ?: 0L,
        ) + 1L
        incoming.forEach { candidate ->
            val name = candidate.name.trim()
            if (name.isEmpty()) return@forEach
            val sameNameIndex = result.indexOfFirst { it.name.trim() == name }
            if (sameNameIndex >= 0) {
                val current = result[sameNameIndex]
                val mergedTracks = (current.trackIds + candidate.trackIds).distinct()
                result[sameNameIndex] = current.copy(trackIds = mergedTracks)
            } else {
                val id = if (result.none { it.id == candidate.id } && candidate.id > 0L) {
                    candidate.id
                } else {
                    nextId++
                }
                result.add(candidate.copy(id = id, name = name))
            }
        }
        return result
    }

    /** 合并播放历史：次数取较大值、最后播放时间取较晚值（幂等，不重复累加）。 */
    fun mergeStats(
        existing: Map<Long, PlayStat>,
        incoming: Map<Long, PlayStat>,
    ): Map<Long, PlayStat> {
        val result = existing.toMutableMap()
        incoming.forEach { (id, stat) ->
            if (id <= 0L) return@forEach
            val old = result[id]
            result[id] = if (old == null) {
                PlayStat(stat.count.coerceAtLeast(0), stat.lastPlayedAt.coerceAtLeast(0L))
            } else {
                PlayStat(
                    count = maxOf(old.count, stat.count),
                    lastPlayedAt = maxOf(old.lastPlayedAt, stat.lastPlayedAt),
                )
            }
        }
        return result
    }

    /** 合并播放事件：按 (曲目, 时间, 时长) 去重（同一事件取较大的实际收听时长），排序并截断。 */
    fun mergeEvents(existing: List<PlayEvent>, incoming: List<PlayEvent>): List<PlayEvent> {
        val merged = LinkedHashMap<Triple<Long, Long, Long>, PlayEvent>()
        (existing + incoming).forEach { event ->
            val key = Triple(event.trackId, event.playedAt, event.durationMs)
            val old = merged[key]
            merged[key] = if (old == null) event else old.copy(
                listenedMs = maxOf(old.listenedMs, event.listenedMs),
            )
        }
        return PlayStatsRepository.sanitizeEvents(merged.values.toList())
    }

    /** 合并收藏：并集去重。 */
    fun mergeFavorites(existing: Set<Long>, incoming: Set<Long>): Set<Long> =
        (existing + incoming).filter { it > 0L }.toSet()

    /** 合并手动歌词：备份中的内容优先覆盖同曲目的旧歌词。 */
    fun mergeLyrics(existing: Map<Long, String>, incoming: Map<Long, String>): Map<Long, String> {
        val result = existing.toMutableMap()
        incoming.forEach { (id, content) ->
            if (id > 0L && content.isNotBlank()) result[id] = content
        }
        return result
    }

    // ------------------------------------------------------------------ 读写

    suspend fun snapshot(context: Context, appVersion: String): BackupData =
        withContext(Dispatchers.IO) {
            BackupData(
                exportedAt = System.currentTimeMillis(),
                appVersion = appVersion,
                settings = SettingsRepository.settings(context).first(),
                playlists = PlaylistRepository.snapshot(context),
                favorites = FavoriteRepository.snapshot(context),
                playStats = PlayStatsRepository.snapshot(context),
                playEvents = PlayStatsRepository.snapshotEvents(context),
                manualLyrics = ManualLyricsRepository.exportAll(context),
            )
        }

    suspend fun export(context: Context, appVersion: String): String =
        encode(snapshot(context, appVersion))

    suspend fun restore(context: Context, raw: String, merge: Boolean): RestoreResult =
        withContext(Dispatchers.IO) {
            val incoming = decode(raw)
                ?: return@withContext RestoreResult.Failure("备份文件格式不正确或版本不受支持")
            try {
                if (merge) {
                    val current = snapshot(context, "")
                    PlaylistRepository.replaceAll(
                        context,
                        mergePlaylists(current.playlists, incoming.playlists),
                    )
                    FavoriteRepository.replaceAll(
                        context,
                        mergeFavorites(current.favorites, incoming.favorites),
                    )
                    PlayStatsRepository.replaceAll(
                        context,
                        mergeStats(current.playStats, incoming.playStats),
                    )
                    PlayStatsRepository.replaceAllEvents(
                        context,
                        mergeEvents(current.playEvents, incoming.playEvents),
                    )
                    ManualLyricsRepository.restoreAll(
                        context,
                        mergeLyrics(current.manualLyrics, incoming.manualLyrics),
                    )
                } else {
                    PlaylistRepository.replaceAll(context, incoming.playlists)
                    FavoriteRepository.replaceAll(context, incoming.favorites)
                    PlayStatsRepository.replaceAll(context, incoming.playStats)
                    PlayStatsRepository.replaceAllEvents(context, incoming.playEvents)
                    ManualLyricsRepository.restoreAll(context, incoming.manualLyrics)
                }
                // 两种恢复方式都由备份里的设置覆盖当前设置
                SettingsRepository.restoreSettings(context, incoming.settings)
                RestoreResult.Success(incoming, merge)
            } catch (e: Exception) {
                RestoreResult.Failure("恢复失败：${e.message ?: e.javaClass.simpleName}")
            }
        }

    suspend fun readFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BACKUP_BYTES) return@use null
                    out.write(buffer, 0, read)
                }
                out.toByteArray().toString(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun writeToUri(context: Context, uri: Uri, text: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(text.toByteArray(Charsets.UTF_8))
                    output.flush()
                    true
                } ?: false
            } catch (_: Exception) {
                false
            }
        }
}
