package com.melody.player

import com.melody.player.data.AppSettings
import com.melody.player.data.BackupData
import com.melody.player.data.BackupRepository
import com.melody.player.data.PlayEvent
import com.melody.player.data.PlayStat
import com.melody.player.data.Playlist
import com.melody.player.data.PlayerActionButtons
import com.melody.player.data.SettingsRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupLogicTest {

    private fun sampleData() = BackupData(
        exportedAt = 1_700_000_000_000L,
        appVersion = "2.15.0",
        settings = AppSettings(
            themeMode = 2,
            dynamicColor = false,
            sortOrder = 3,
            lyricFontScale = 1.4f,
            lyricSpacing = 10,
            excludedDirs = setOf("/storage/emulated/0/Recordings"),
            playbackTheme = 4,
            language = "en",
            playbackSpeed = 1.25f,
            playbackPitchSemitones = -2,
            equalizerEnabled = true,
            equalizerPreset = "rock",
            equalizerBandLevels = listOf(400, 200, -100, 200, 400),
            appIcon = "dark",
            playerActionButtons = listOf("favorite", "equalizer", "sleep_timer"),
        ),
        playlists = listOf(
            Playlist(id = 1, name = "深夜循环", trackIds = listOf(11, 22, 33), createdAt = 100L),
            Playlist(id = 2, name = "通勤", trackIds = listOf(44), createdAt = 200L),
        ),
        favorites = setOf(11L, 44L),
        playStats = mapOf(
            11L to PlayStat(count = 5, lastPlayedAt = 1000L),
            22L to PlayStat(count = 1, lastPlayedAt = 2000L),
        ),
        playEvents = listOf(
            PlayEvent(trackId = 11L, playedAt = 1000L, durationMs = 200_000L, listenedMs = 123_000L),
            PlayEvent(trackId = 22L, playedAt = 2000L, durationMs = 180_000L),
        ),
        manualLyrics = mapOf(
            11L to "[00:01.00]第一句\n[00:05.00]第二句",
        ),
    )

    @Test
    fun `备份编码后再解码内容保持一致`() {
        val encoded = BackupRepository.encode(sampleData())
        val decoded = BackupRepository.decode(encoded)
        assertNotNull(decoded)
        decoded!!
        assertEquals(BackupRepository.FORMAT, decoded.format)
        assertEquals(BackupRepository.VERSION, decoded.version)
        assertEquals("2.15.0", decoded.appVersion)
        assertEquals(sampleData().settings, decoded.settings)
        assertEquals(
            listOf("favorite", "equalizer", "sleep_timer"),
            decoded.settings.playerActionButtons,
        )
        assertEquals(sampleData().playlists, decoded.playlists)
        assertEquals(setOf(11L, 44L), decoded.favorites)
        assertEquals(5, decoded.playStats[11L]?.count)
        assertEquals(1000L, decoded.playStats[11L]?.lastPlayedAt)
        assertEquals(sampleData().playEvents, decoded.playEvents)
        assertEquals(sampleData().manualLyrics, decoded.manualLyrics)
    }

    @Test
    fun `非法或版本不支持的备份返回 null`() {
        assertNull(BackupRepository.decode(""))
        assertNull(BackupRepository.decode("not json"))
        assertNull(BackupRepository.decode("""{"format":"other","version":1}"""))
        assertNull(BackupRepository.decode("""{"format":"melody-backup","version":99}"""))
        // 缺字段的合法备份按空数据处理
        val minimal = BackupRepository.decode("""{"format":"melody-backup","version":1}""")
        assertNotNull(minimal)
        assertTrue(minimal!!.playlists.isEmpty())
        assertTrue(minimal.favorites.isEmpty())
        assertEquals(AppSettings(), minimal.settings)
    }

    @Test
    fun `解码时越界设置被夹回合法范围`() {
        val raw = """
            {
              "format": "melody-backup",
              "version": 1,
              "settings": {
                "themeMode": 9,
                "playbackSpeed": 5.0,
                "playbackPitchSemitones": 20,
                "equalizerBandLevels": [9999, -9999],
                "equalizerPreset": "nope",
                "appIcon": "nope",
                "language": "xx",
                "lyricFontScale": 9.0
              }
            }
        """.trimIndent()
        val decoded = BackupRepository.decode(raw)!!
        assertEquals(2, decoded.settings.themeMode)
        assertEquals(2.0f, decoded.settings.playbackSpeed, 0.0001f)
        assertEquals(6, decoded.settings.playbackPitchSemitones)
        assertEquals(listOf(1500, -1500, 0, 0, 0), decoded.settings.equalizerBandLevels)
        assertEquals("flat", decoded.settings.equalizerPreset)
        assertEquals("blue", decoded.settings.appIcon)
        assertEquals("auto", decoded.settings.language)
        assertEquals(SettingsRepository.MAX_LYRIC_FONT_SCALE, decoded.settings.lyricFontScale, 0.0001f)
    }

    @Test
    fun `首页横幅与混音开关随备份往返且旧备份缺省开启`() {
        val data = sampleData().copy(
            settings = AppSettings(showHomeBanner = false, showHomeSuggestions = false),
        )
        val decoded = BackupRepository.decode(BackupRepository.encode(data))
        assertNotNull(decoded)
        assertFalse(decoded!!.settings.showHomeBanner)
        assertFalse(decoded.settings.showHomeSuggestions)

        // 旧版本备份没有这两个字段时按默认（开启）处理
        val legacy = BackupRepository.decode(
            """{"format":"melody-backup","version":1,"settings":{"themeMode":2}}"""
        )
        assertNotNull(legacy)
        assertTrue(legacy!!.settings.showHomeBanner)
        assertTrue(legacy.settings.showHomeSuggestions)
    }

    @Test
    fun `续播开关随备份往返且旧备份缺省开启`() {
        // 导出：resumePlayback=false 写入备份，备份格式版本仍为 1
        val data = sampleData().copy(settings = AppSettings(resumePlayback = false))
        val encoded = BackupRepository.encode(data)
        val root = JSONObject(encoded)
        assertEquals(BackupRepository.FORMAT, root.getString("format"))
        assertEquals(1, root.getInt("version"))
        val exportedSettings = root.getJSONObject("settings")
        assertTrue(exportedSettings.has("resumePlayback"))
        assertFalse(exportedSettings.getBoolean("resumePlayback"))

        val decoded = BackupRepository.decode(encoded)
        assertNotNull(decoded)
        assertFalse(decoded!!.settings.resumePlayback)
        assertEquals(1, decoded.version)

        // 显式 true 同样能正确读回
        val enabled = BackupRepository.decode(
            BackupRepository.encode(
                sampleData().copy(settings = AppSettings(resumePlayback = true))
            )
        )
        assertNotNull(enabled)
        assertTrue(enabled!!.settings.resumePlayback)

        // 旧版本备份没有 resume_playback 字段时按默认（开启）处理
        val legacy = BackupRepository.decode(
            """{"format":"melody-backup","version":1,"settings":{"themeMode":2}}"""
        )
        assertNotNull(legacy)
        assertTrue(legacy!!.settings.resumePlayback)
    }

    @Test
    fun `在线艺术家图片开关随备份往返且旧备份缺省开启`() {
        val data = sampleData().copy(settings = AppSettings(onlineArtistImages = false))
        val encoded = BackupRepository.encode(data)
        val root = JSONObject(encoded)
        assertEquals(BackupRepository.FORMAT, root.getString("format"))
        assertEquals(1, root.getInt("version"))
        val exportedSettings = root.getJSONObject("settings")
        assertTrue(exportedSettings.has("onlineArtistImages"))
        assertFalse(exportedSettings.getBoolean("onlineArtistImages"))

        val decoded = BackupRepository.decode(encoded)
        assertNotNull(decoded)
        assertFalse(decoded!!.settings.onlineArtistImages)
        assertTrue(sampleData().settings.onlineArtistImages)

        val enabled = BackupRepository.decode(
            BackupRepository.encode(
                sampleData().copy(settings = AppSettings(onlineArtistImages = true))
            )
        )
        assertNotNull(enabled)
        assertTrue(enabled!!.settings.onlineArtistImages)

        // 旧版本备份没有这个字段时按默认（开启）处理
        val legacy = BackupRepository.decode(
            """{"format":"melody-backup","version":1,"settings":{"themeMode":2}}"""
        )
        assertNotNull(legacy)
        assertTrue(legacy!!.settings.onlineArtistImages)
    }

    @Test
    fun `合并歌单同名合并曲目去重，不同名避开 ID 冲突`() {
        val existing = listOf(
            Playlist(id = 1, name = "深夜循环", trackIds = listOf(11, 22), createdAt = 100L),
        )
        val incoming = listOf(
            Playlist(id = 1, name = "深夜循环", trackIds = listOf(22, 33), createdAt = 300L),
            Playlist(id = 2, name = "通勤", trackIds = listOf(44), createdAt = 200L),
        )
        val merged = BackupRepository.mergePlaylists(existing, incoming)
        assertEquals(2, merged.size)
        assertEquals(listOf(11L, 22L, 33L), merged[0].trackIds)
        assertEquals(100L, merged[0].createdAt)
        assertEquals("通勤", merged[1].name)
        assertEquals(2L, merged[1].id)
        assertEquals(listOf(44L), merged[1].trackIds)
    }

    @Test
    fun `合并歌单时 incoming 的 ID 与现有冲突会分配新 ID`() {
        val existing = listOf(Playlist(id = 1, name = "A", trackIds = listOf(1), createdAt = 1L))
        val incoming = listOf(Playlist(id = 1, name = "B", trackIds = listOf(2), createdAt = 2L))
        val merged = BackupRepository.mergePlaylists(existing, incoming)
        assertEquals(2, merged.size)
        assertEquals("B", merged[1].name)
        assertTrue(merged[1].id != 1L)
        assertEquals(2, merged[1].trackIds.single())
    }

    @Test
    fun `合并播放历史次数取大值、时间取较晚值`() {
        val existing = mapOf(
            1L to PlayStat(count = 3, lastPlayedAt = 100L),
            2L to PlayStat(count = 1, lastPlayedAt = 500L),
        )
        val incoming = mapOf(
            1L to PlayStat(count = 2, lastPlayedAt = 900L),
            2L to PlayStat(count = 5, lastPlayedAt = 200L),
            3L to PlayStat(count = 1, lastPlayedAt = 50L),
        )
        val merged = BackupRepository.mergeStats(existing, incoming)
        assertEquals(3, merged.size)
        assertEquals(PlayStat(3, 900L), merged[1L])
        assertEquals(PlayStat(5, 500L), merged[2L])
        assertEquals(PlayStat(1, 50L), merged[3L])
    }

    @Test
    fun `合并播放事件按曲目时间时长去重并排序`() {
        val existing = listOf(
            PlayEvent(1L, 2000L, 100L),
            PlayEvent(2L, 1000L, 200L),
        )
        val incoming = listOf(
            PlayEvent(1L, 2000L, 100L),
            PlayEvent(1L, 3000L, 100L),
            PlayEvent(2L, 1000L, 200L),
        )
        val merged = BackupRepository.mergeEvents(existing, incoming)
        assertEquals(
            listOf(
                PlayEvent(2L, 1000L, 200L),
                PlayEvent(1L, 2000L, 100L),
                PlayEvent(1L, 3000L, 100L),
            ),
            merged,
        )
    }

    @Test
    fun `合并播放事件同一记录取较大的实际收听时长`() {
        val existing = listOf(PlayEvent(1L, 2000L, 100L, listenedMs = 30_000L))
        val incoming = listOf(PlayEvent(1L, 2000L, 100L, listenedMs = 50_000L))
        assertEquals(
            listOf(PlayEvent(1L, 2000L, 100L, listenedMs = 50_000L)),
            BackupRepository.mergeEvents(existing, incoming),
        )
        assertEquals(
            listOf(PlayEvent(1L, 2000L, 100L, listenedMs = 50_000L)),
            BackupRepository.mergeEvents(incoming, existing),
        )
    }

    @Test
    fun `合并收藏与手动歌词`() {
        assertEquals(
            setOf(1L, 2L, 3L),
            BackupRepository.mergeFavorites(setOf(1L, 2L), setOf(2L, 3L)),
        )
        val merged = BackupRepository.mergeLyrics(
            mapOf(1L to "旧", 2L to "保留"),
            mapOf(1L to "新", 3L to "新增", 4L to "  "),
        )
        assertEquals(mapOf(1L to "新", 2L to "保留", 3L to "新增"), merged)
    }

    // ------------------------------------------------------------------ 播放页操作按钮

    /** 用指定的 playerActionButtons JSON 数组构造 version 1 备份，只返回解码后的设置。 */
    private fun decodeActionButtons(arrayJson: String): AppSettings {
        val raw = """{"format":"melody-backup","version":1,"settings":{"playerActionButtons":$arrayJson}}"""
        val decoded = BackupRepository.decode(raw)
        assertNotNull(decoded)
        return decoded!!.settings
    }

    @Test
    fun `旧备份缺少操作按钮字段时使用默认 5 个`() {
        // 旧版本备份的 settings 里没有 playerActionButtons 字段
        val legacy = BackupRepository.decode(
            """{"format":"melody-backup","version":1,"settings":{"themeMode":2}}""",
        )
        assertNotNull(legacy)
        assertEquals(PlayerActionButtons.DEFAULT_IDS, legacy!!.settings.playerActionButtons)
        assertEquals(
            listOf("sleep_timer", "speed_pitch", "equalizer", "favorite", "playlist_add"),
            legacy.settings.playerActionButtons,
        )

        // 连 settings 对象都没有的更旧备份同样按默认处理
        val noSettings = BackupRepository.decode("""{"format":"melody-backup","version":1}""")
        assertNotNull(noSettings)
        assertEquals(PlayerActionButtons.DEFAULT_IDS, noSettings!!.settings.playerActionButtons)

        // 字段显式为 null 也按缺省处理
        val nullField = BackupRepository.decode(
            """{"format":"melody-backup","version":1,"settings":{"playerActionButtons":null}}""",
        )
        assertNotNull(nullField)
        assertEquals(PlayerActionButtons.DEFAULT_IDS, nullField!!.settings.playerActionButtons)
    }

    @Test
    fun `操作按钮显式空数组解码为空列表`() {
        val settings = decodeActionButtons("[]")
        assertTrue(settings.playerActionButtons.isEmpty())
    }

    @Test
    fun `操作按钮数组跳过未知去重并最多保留 5 个`() {
        val settings = decodeActionButtons(
            """
            [
              "favorite", "unknown_action", "favorite", "equalizer", "track_details",
              "share_audio_file", "play_next", "add_to_queue", "share_song_info"
            ]
            """.trimIndent(),
        )
        assertEquals(
            listOf("favorite", "equalizer", "track_details", "share_audio_file", "play_next"),
            settings.playerActionButtons,
        )
        assertEquals(5, settings.playerActionButtons.size)

        // 数组非空但没有任何合法 id 时回退默认 5 个，避免脏数据让操作行凭空消失
        val allUnknown = decodeActionButtons("""["nope","also_nope"]""")
        assertEquals(PlayerActionButtons.DEFAULT_IDS, allUnknown.playerActionButtons)
    }

    @Test
    fun `操作按钮自定义顺序随备份往返保持`() {
        val order = listOf("play_next", "favorite", "equalizer", "sleep_timer", "add_to_queue")
        val encoded = BackupRepository.encode(
            sampleData().copy(
                settings = sampleData().settings.copy(playerActionButtons = order),
            ),
        )
        val root = JSONObject(encoded)
        val exported = root.getJSONObject("settings")
        assertTrue(exported.has("playerActionButtons"))
        val array = exported.getJSONArray("playerActionButtons")
        assertEquals(order.size, array.length())
        order.forEachIndexed { index, id -> assertEquals(id, array.getString(index)) }

        val decoded = BackupRepository.decode(encoded)
        assertNotNull(decoded)
        assertEquals(order, decoded!!.settings.playerActionButtons)
    }
}
