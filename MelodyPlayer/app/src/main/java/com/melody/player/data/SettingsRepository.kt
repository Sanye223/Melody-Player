package com.melody.player.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

data class AppSettings(
    val themeMode: Int = SettingsRepository.THEME_SYSTEM,
    val dynamicColor: Boolean = true,
    val sortOrder: Int = MediaLibraryRepository.SORT_TITLE,
    val onlineLyrics: Boolean = true,
    val onlineArtwork: Boolean = true,
    /** 是否允许按艺术家名联网获取艺术家图片（QQ 音乐 / 网易云音乐），默认开启。 */
    val onlineArtistImages: Boolean = true,
    /** 是否在播放界面显示格式 / 比特率 / 采样率。 */
    val showTrackInfo: Boolean = true,
    /** 歌词字号缩放，默认 1.2（范围 0.8~2.8），即正文 16sp → 19.2sp。 */
    val lyricFontScale: Float = SettingsRepository.DEFAULT_LYRIC_FONT_SCALE,
    /** 歌词行上下间距，单位 dp（范围 2~24）。 */
    val lyricSpacing: Int = SettingsRepository.DEFAULT_LYRIC_SPACING,
    /** 历史页排序：0 = 按最近播放，1 = 按播放次数。 */
    val historySort: Int = SettingsRepository.HISTORY_SORT_RECENT,
    /** 歌词时间偏移，单位毫秒（范围 -5000~5000，正数 = 歌词延后，负数 = 歌词提前）。 */
    val lyricOffsetMs: Int = SettingsRepository.DEFAULT_LYRIC_OFFSET_MS,
    /** 扫描媒体库时忽略短于该时长的音频，单位毫秒（0 表示不按长度过滤）。 */
    val minDurationMs: Long = SettingsRepository.DEFAULT_SCAN_DURATION_MS,
    /** 扫描媒体库时要排除的文件夹路径（含子目录）。 */
    val excludedDirs: Set<String> = emptySet(),

    // ------------------------------------------------------------ 网格样式
    /** 首页艺术家卡片样式（0 圆形 / 1 彩色卡片 / 2 卡片 / 3 小卡片 / 4 方形卡片）。 */
    val homeArtistGridStyle: Int = SettingsRepository.DEFAULT_HOME_ARTIST_GRID_STYLE,
    /** 首页专辑卡片样式（取值同 [homeArtistGridStyle]）。 */
    val homeAlbumGridStyle: Int = SettingsRepository.DEFAULT_HOME_ALBUM_GRID_STYLE,
    /** 是否在 For you 首页显示横幅（关闭后只显示头像、问候语与昵称的紧凑行）。 */
    val showHomeBanner: Boolean = true,
    /** 是否在 For you 首页显示「新音乐混音」。 */
    val showHomeSuggestions: Boolean = true,
    /** 列表页艺术家网格样式（0 网格 / 1 卡片 / 2 彩色卡片 / 3 圆形 / 4 图片 / 5 渐变图片）。 */
    val artistGridStyle: Int = SettingsRepository.DEFAULT_ARTIST_GRID_STYLE,
    /** 列表页专辑网格样式（取值同 [artistGridStyle]）。 */
    val albumGridStyle: Int = SettingsRepository.DEFAULT_ALBUM_GRID_STYLE,
    /** 歌单页样式：0 = 卡片列表（默认），1 = 双列网格。 */
    val playlistStyle: Int = SettingsRepository.DEFAULT_PLAYLIST_STYLE,
    /** 歌曲页网格列数（1 = 列表行，2~4 = 卡片网格）。 */
    val songGridSize: Int = SettingsRepository.DEFAULT_SONG_GRID_SIZE,
    /** 专辑页网格列数（1~4）。 */
    val albumGridSize: Int = SettingsRepository.DEFAULT_ALBUM_GRID_SIZE,
    /** 艺术家页网格列数（1~4）。 */
    val artistGridSize: Int = SettingsRepository.DEFAULT_ARTIST_GRID_SIZE,
    /** 歌单页网格列数（1 = 卡片列表，2~4 = 多列网格）。 */
    val playlistGridSize: Int = SettingsRepository.DEFAULT_PLAYLIST_GRID_SIZE,
    /** 歌曲页网格卡片样式（0 正常 / 1 卡片 / 2 彩色卡片 / 3 圆形 / 4 图片 / 5 渐变图片）。 */
    val songGridStyle: Int = SettingsRepository.DEFAULT_SONG_GRID_STYLE,
    /** 专辑页排序，取值见 `LibraryOrdering.ALBUM_SORT_*`。 */
    val albumSortOrder: Int = SettingsRepository.DEFAULT_ALBUM_SORT_ORDER,
    /** 艺术家页排序，取值见 `LibraryOrdering.ARTIST_SORT_*`。 */
    val artistSortOrder: Int = SettingsRepository.DEFAULT_ARTIST_SORT_ORDER,
    /** 歌单页排序，取值见 `LibraryOrdering.PLAYLIST_SORT_*`。 */
    val playlistSortOrder: Int = SettingsRepository.DEFAULT_PLAYLIST_SORT_ORDER,
    /** 艺术家页是否按专辑艺术家聚合（以专辑的主艺术家近似）。 */
    val showAlbumArtists: Boolean = false,

    // ------------------------------------------------------------ 播放页外观
    /** 播放页主题 id，取值见 `AppearanceOptions.playbackThemes`。 */
    val playbackTheme: Int = SettingsRepository.DEFAULT_PLAYBACK_THEME,
    /** 封面切换动效 id（0 Normal / 1 Cascading / 2 Depth / 3 VerticalFlip / 4 HorizontalFlip / 5 Hinge / 6 Stack / 7 Simple）。 */
    val albumCoverTransform: Int = SettingsRepository.DEFAULT_ALBUM_COVER_TRANSFORM,
    /** 封面轮播效果（两侧露出相邻专辑封面）。 */
    val carouselEffect: Boolean = false,
    /** 播放页雪花效果。 */
    val snowfall: Boolean = false,
    /** 模糊主题的模糊强度（0~25）。 */
    val blurAmount: Int = SettingsRepository.DEFAULT_BLUR_AMOUNT,
    /** 播放页操作行按钮（有序，0~5 个，不重复）；默认见 [PlayerActionButtons.DEFAULT_IDS]。 */
    val playerActionButtons: List<String> = PlayerActionButtons.DEFAULT_IDS,

    // ------------------------------------------------------------ 主题与配色
    /** 纯黑 AMOLED 主题（仅深色模式生效）。 */
    val amoledBlack: Boolean = false,
    /** 使用 Manrope 字体。 */
    val useManropeFont: Boolean = false,
    /** 自定义主色（ARGB；0 表示跟随主题/不自定义）。 */
    val accentColor: Int = 0,
    /** 从壁纸提取强调色。 */
    val wallpaperAccent: Boolean = false,
    /** 深色模式下降低颜色饱和度。 */
    val desaturatedColor: Boolean = false,
    /** 整个 App 的主色跟随当前歌曲封面。 */
    val adaptiveColorApp: Boolean = false,

    // ------------------------------------------------------------ 多语言
    /** 应用语言：auto / zh-CN / zh-TW / en / ja / ko / es / fr / de。 */
    val language: String = SettingsRepository.LANGUAGE_AUTO,

    // ------------------------------------------------------------ 检查更新
    /** 启动时是否自动检查更新（每天最多一次）；关闭后启动不联网检查，手动检查仍可用。 */
    val autoCheckUpdates: Boolean = true,
    /** 上次检查更新的时间戳（毫秒），用于 24 小时节流。 */
    val lastUpdateCheckAt: Long = 0L,
    /** 最近一次检查到的最新版本号（不含 v 前缀）；空字符串表示还没有结果。 */
    val latestKnownVersion: String = "",
    /** 最近一次检查到的最新版本 Release 页面地址。 */
    val latestReleaseUrl: String = "",

    // ------------------------------------------------------------ 播放增强
    /** 播放速度倍率（0.5~2.0，1.0 为原速）。 */
    val playbackSpeed: Float = 1.0f,
    /** 音调偏移（-6~+6 半音，0 为原调）。 */
    val playbackPitchSemitones: Int = 0,
    /** 均衡器总开关（默认关闭）。 */
    val equalizerEnabled: Boolean = false,
    /** 均衡器预设 id（flat / pop / rock / jazz / classical / vocal / custom）。 */
    val equalizerPreset: String = "flat",
    /** 均衡器 5 段增益，单位 millibel（-1500~1500）。 */
    val equalizerBandLevels: List<Int> = listOf(0, 0, 0, 0, 0),

    // ------------------------------------------------------------ 上次播放续播
    /** 启动时是否续播上次的播放队列与进度（默认开启）。 */
    val resumePlayback: Boolean = true,

    // ------------------------------------------------------------ 应用图标与界面
    /** 应用图标款式：blue（默认）/ purple / dark / mono。 */
    val appIcon: String = "blue",
)

/** 主页面列表 / 网格的滚动位置（首项下标 + 像素偏移）。 */
data class ScrollPosition(val index: Int, val offset: Int)

internal fun encodeScrollPosition(index: Int, offset: Int): String =
    "${index.coerceAtLeast(0)}:${offset.coerceAtLeast(0)}"

internal fun decodeScrollPosition(raw: String?): ScrollPosition? {
    if (raw.isNullOrBlank()) return null
    val parts = raw.split(':', limit = 2)
    if (parts.size != 2) return null
    val index = parts[0].toIntOrNull() ?: return null
    val offset = parts[1].toIntOrNull() ?: return null
    if (index < 0 || offset < 0) return null
    return ScrollPosition(index, offset)
}

private val Context.settingsDataStore by preferencesDataStore(name = "melody_settings")

/** 使用 DataStore 持久化主题、动态取色与排序偏好。 */
object SettingsRepository {

    const val MIN_LYRIC_FONT_SCALE = 0.8f
    const val MAX_LYRIC_FONT_SCALE = 2.8f
    const val MIN_LYRIC_SPACING = 2
    const val MAX_LYRIC_SPACING = 24

    /**
     * 默认歌词字号：1.2×（正文基准 16sp × 1.2 = 19.2sp）。
     * 字号滑块 0.8~2.8 按 0.05 一档（steps = 39），1.2 落在档位上。
     */
    const val DEFAULT_LYRIC_FONT_SCALE = 1.2f

    /** 默认上下间距：对齐 MeiloX 行内上下 8dp（相邻两行间距 8 + 1 + 8 = 17dp，见 LyricLayout）。 */
    const val DEFAULT_LYRIC_SPACING = 8

    /** 历史页排序：按最近播放（默认）/ 按播放次数。 */
    const val HISTORY_SORT_RECENT = 0
    const val HISTORY_SORT_COUNT = 1

    /** 歌词时间偏移，单位毫秒：范围 ±5 秒，按 0.5 秒步进；正数表示歌词延后。 */
    const val MIN_LYRIC_OFFSET_MS = -5_000
    const val MAX_LYRIC_OFFSET_MS = 5_000
    const val LYRIC_OFFSET_STEP_MS = 500
    const val DEFAULT_LYRIC_OFFSET_MS = 0

    /** 最短时长设置的范围与步长，单位毫秒。默认 15 秒与旧版写死的过滤值一致。 */
    const val MIN_SCAN_DURATION_MS = 0L
    const val MAX_SCAN_DURATION_MS = 300_000L
    const val SCAN_DURATION_STEP_MS = 5_000L
    const val DEFAULT_SCAN_DURATION_MS = MediaLibraryRepository.DEFAULT_MIN_DURATION_MS

    // ------------------------------------------------------------ 网格样式
    const val DEFAULT_HOME_ARTIST_GRID_STYLE = 0
    const val DEFAULT_HOME_ALBUM_GRID_STYLE = 4
    const val DEFAULT_ARTIST_GRID_STYLE = 3
    const val DEFAULT_ALBUM_GRID_STYLE = 0
    const val PLAYLIST_STYLE_LIST = 0
    const val PLAYLIST_STYLE_GRID = 1
    const val DEFAULT_PLAYLIST_STYLE = PLAYLIST_STYLE_LIST

    // ------------------------------------------------------------ 网格大小 / 排序
    const val MIN_GRID_SIZE = 1
    /** 网格大小只有 1~4 四档；读取/写入时统一夹取，旧版本存下的 5~8 自动回落到 4。 */
    const val MAX_GRID_SIZE = 4
    const val DEFAULT_SONG_GRID_SIZE = 1
    const val DEFAULT_ALBUM_GRID_SIZE = 2
    const val DEFAULT_ARTIST_GRID_SIZE = 2
    const val DEFAULT_PLAYLIST_GRID_SIZE = 1
    const val DEFAULT_SONG_GRID_STYLE = 0
    const val DEFAULT_ALBUM_SORT_ORDER = LibraryOrdering.ALBUM_SORT_TITLE_ASC
    const val DEFAULT_ARTIST_SORT_ORDER = LibraryOrdering.ARTIST_SORT_NAME_ASC
    const val DEFAULT_PLAYLIST_SORT_ORDER = LibraryOrdering.PLAYLIST_SORT_NAME_ASC

    // ------------------------------------------------------------ 播放页外观
    /** 与上游 NowPlayingScreen 枚举的 id 对齐；缺 13，保持原编号。 */
    const val PLAYBACK_THEME_NORMAL = 0
    const val PLAYBACK_THEME_FLAT = 1
    const val PLAYBACK_THEME_PLAIN = 3
    const val PLAYBACK_THEME_BLUR = 4
    const val PLAYBACK_THEME_COLOR = 5
    const val PLAYBACK_THEME_SIMPLE = 8
    const val PLAYBACK_THEME_ADAPTIVE = 10
    const val PLAYBACK_THEME_MATERIAL = 11
    const val PLAYBACK_THEME_FIT = 12
    const val PLAYBACK_THEME_CIRCLE = 15
    const val PLAYBACK_THEME_GRADIENT = 17
    const val PLAYBACK_THEME_MD3 = 18
    /** 默认保持 2.13.x 的自适应渐变外观。 */
    const val DEFAULT_PLAYBACK_THEME = PLAYBACK_THEME_ADAPTIVE

    const val COVER_TRANSFORM_NORMAL = 0
    const val COVER_TRANSFORM_CASCADING = 1
    const val COVER_TRANSFORM_DEPTH = 2
    const val COVER_TRANSFORM_VERTICAL_FLIP = 3
    const val COVER_TRANSFORM_HORIZONTAL_FLIP = 4
    const val COVER_TRANSFORM_HINGE = 5
    const val COVER_TRANSFORM_STACK = 6
    const val COVER_TRANSFORM_SIMPLE = 7
    const val DEFAULT_ALBUM_COVER_TRANSFORM = COVER_TRANSFORM_NORMAL

    const val MIN_BLUR_AMOUNT = 0
    const val MAX_BLUR_AMOUNT = 25
    const val DEFAULT_BLUR_AMOUNT = 12

    // ------------------------------------------------------------ 多语言
    const val LANGUAGE_AUTO = "auto"
    internal val SUPPORTED_LANGUAGES = setOf(
        LANGUAGE_AUTO, "zh-CN", "zh-TW", "en", "ja", "ko", "es", "fr", "de",
    )

    /** 2.4.4 及更早版本的默认值，仅用于一次性迁移。 */
    private const val LEGACY_LYRIC_FONT_SCALE = 1.0f
    private const val LEGACY_LYRIC_SPACING = 9

    /** 2.17.0 及之前版本的默认行间距（4dp），仅用于一次性迁移。 */
    private const val PREVIOUS_LYRIC_SPACING = 4

    /** 2.17.x 曾把默认字号对齐 MeiloX 时的默认值（1.75×），现在默认改回 1.2×，仅用于一次性迁移。 */
    private const val MEILOX_LYRIC_FONT_SCALE = 1.75f

    /** 设置项版本。改动默认值时必须 +1，老用户才会跟着升级。 */
    private const val SETTINGS_SCHEMA = 5

    const val MIN_PLAYBACK_SPEED = 0.5f
    const val MAX_PLAYBACK_SPEED = 2.0f
    const val MIN_PITCH_SEMITONES = -6
    const val MAX_PITCH_SEMITONES = 6
    const val EQUALIZER_BAND_COUNT = 5
    const val MIN_EQ_BAND_LEVEL = -1500
    const val MAX_EQ_BAND_LEVEL = 1500
    const val DEFAULT_EQUALIZER_PRESET = "flat"
    const val DEFAULT_APP_ICON = "blue"
    val SUPPORTED_APP_ICONS = setOf("blue", "purple", "dark", "mono")
    val SUPPORTED_EQUALIZER_PRESETS =
        setOf("flat", "pop", "rock", "jazz", "classical", "vocal", "custom")

    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    private object Keys {
        val THEME_MODE = intPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SORT_ORDER = intPreferencesKey("sort_order")
        val ONLINE_LYRICS = booleanPreferencesKey("online_lyrics")
        val ONLINE_ARTWORK = booleanPreferencesKey("online_artwork")
        val ONLINE_ARTIST_IMAGES = booleanPreferencesKey("online_artist_images")
        val SHOW_TRACK_INFO = booleanPreferencesKey("show_track_info")
        val LYRIC_FONT_SCALE = floatPreferencesKey("lyric_font_scale")
        val LYRIC_SPACING = intPreferencesKey("lyric_spacing")
        val HISTORY_SORT = intPreferencesKey("history_sort")
        val LYRIC_OFFSET_MS = intPreferencesKey("lyric_offset_ms")
        val MIN_DURATION_MS = longPreferencesKey("min_duration_ms")
        val EXCLUDED_DIRS = stringSetPreferencesKey("excluded_dirs")
        val HOME_ARTIST_GRID_STYLE = intPreferencesKey("home_artist_grid_style")
        val HOME_ALBUM_GRID_STYLE = intPreferencesKey("home_album_grid_style")
        val SHOW_HOME_BANNER = booleanPreferencesKey("show_home_banner")
        val SHOW_HOME_SUGGESTIONS = booleanPreferencesKey("show_home_suggestions")
        val ARTIST_GRID_STYLE = intPreferencesKey("artist_grid_style")
        val ALBUM_GRID_STYLE = intPreferencesKey("album_grid_style")
        val PLAYLIST_STYLE = intPreferencesKey("playlist_style")
        val SONG_GRID_SIZE = intPreferencesKey("song_grid_size")
        val ALBUM_GRID_SIZE = intPreferencesKey("album_grid_size")
        val ARTIST_GRID_SIZE = intPreferencesKey("artist_grid_size")
        val PLAYLIST_GRID_SIZE = intPreferencesKey("playlist_grid_size")
        val SONG_GRID_STYLE = intPreferencesKey("song_grid_style")
        val ALBUM_SORT_ORDER = intPreferencesKey("album_sort_order")
        val ARTIST_SORT_ORDER = intPreferencesKey("artist_sort_order")
        val PLAYLIST_SORT_ORDER = intPreferencesKey("playlist_sort_order")
        val SHOW_ALBUM_ARTISTS = booleanPreferencesKey("show_album_artists")
        val PLAYBACK_THEME = intPreferencesKey("playback_theme")
        val ALBUM_COVER_TRANSFORM = intPreferencesKey("album_cover_transform")
        val CAROUSEL_EFFECT = booleanPreferencesKey("carousel_effect")
        val SNOWFALL = booleanPreferencesKey("snowfall")
        val BLUR_AMOUNT = intPreferencesKey("blur_amount")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val USE_MANROPE_FONT = booleanPreferencesKey("use_manrope_font")
        val ACCENT_COLOR = intPreferencesKey("accent_color")
        val WALLPAPER_ACCENT = booleanPreferencesKey("wallpaper_accent")
        val DESATURATED_COLOR = booleanPreferencesKey("desaturated_color")
        val ADAPTIVE_COLOR_APP = booleanPreferencesKey("adaptive_color_app")
        val LANGUAGE = stringPreferencesKey("language")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val LATEST_KNOWN_VERSION = stringPreferencesKey("latest_known_version")
        val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
        val LAST_TAB_ROUTE = stringPreferencesKey("last_tab_route")

        fun scrollPosition(route: String) = stringPreferencesKey("scroll_${route}")
        val LATEST_RELEASE_URL = stringPreferencesKey("latest_release_url")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val PLAYBACK_PITCH_SEMITONES = intPreferencesKey("playback_pitch_semitones")
        val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
        val EQUALIZER_PRESET = stringPreferencesKey("equalizer_preset")
        val EQUALIZER_BAND_LEVELS = stringPreferencesKey("equalizer_band_levels")
        val PLAYER_ACTION_BUTTONS = stringPreferencesKey("player_action_buttons")
        val APP_ICON = stringPreferencesKey("app_icon")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val SCHEMA = intPreferencesKey("settings_schema")
    }

    /**
     * 一次性设置迁移（按 schema 分阶段，每阶段只跑一次）：
     * - 1 → 2：把仍是旧默认的歌词字号/间距（1.0× / 9dp）升级到当时的默认 1.2× / 4dp；
     * - 3 → 4：歌词间距默认对齐 MeiloX 的 8dp；仍停在旧默认（9dp / 4dp）或从未写过的键升级；
     * - 4 → 5：歌词字号默认改回 1.2×（19.2sp）；仍是旧默认（1.0× / 1.75×）或从未写过键的升级，
     *   用户自己调过的其它数值保留；
     * - 2 → 3：把首页专辑样式恢复为默认的方形卡片（旧版本里可能被设成了彩色卡片）。
     * 迁移只做这一次，之后用户仍可在设置里自由改回其它样式。
     */
    suspend fun migrateSettingsIfNeeded(context: Context) {
        val prefs = context.settingsDataStore.data
            .catch { throwable ->
                if (throwable is IOException) emit(emptyPreferences()) else throw throwable
            }
            .first()
        val previousSchema = prefs[Keys.SCHEMA] ?: 1
        if (previousSchema >= SETTINGS_SCHEMA) return

        val font = prefs[Keys.LYRIC_FONT_SCALE]
        val spacing = prefs[Keys.LYRIC_SPACING]
        val homeAlbumStyle = prefs[Keys.HOME_ALBUM_GRID_STYLE]
        context.settingsDataStore.edit { p ->
            if (previousSchema < 4) {
                if (isLegacyDefaultSpacing(spacing)) p[Keys.LYRIC_SPACING] = DEFAULT_LYRIC_SPACING
            }
            if (previousSchema < 5 && isLegacyDefaultFontScale(font)) {
                p[Keys.LYRIC_FONT_SCALE] = DEFAULT_LYRIC_FONT_SCALE
            }
            if (shouldResetHomeAlbumStyle(previousSchema, homeAlbumStyle)) {
                p[Keys.HOME_ALBUM_GRID_STYLE] = DEFAULT_HOME_ALBUM_GRID_STYLE
            }
            p[Keys.SCHEMA] = SETTINGS_SCHEMA
        }
    }

    /**
     * 2.14.6 之前的旧数据里，首页专辑格常被设为「彩色卡片」(1) 等非默认样式；
     * 升级时若仍是旧 schema 且存过非默认值，就一次性恢复默认的方形卡片。
     */
    internal fun shouldResetHomeAlbumStyle(previousSchema: Int, stored: Int?): Boolean =
        previousSchema < 3 && stored != null && stored != DEFAULT_HOME_ALBUM_GRID_STYLE

    /** 该字号是否仍是旧默认（`null` 表示用户从未写过）。 */
    internal fun isLegacyDefaultFontScale(stored: Float?): Boolean =
        stored == null ||
            stored == LEGACY_LYRIC_FONT_SCALE ||
            stored == MEILOX_LYRIC_FONT_SCALE

    /** 该间距是否仍是旧默认（`null` 表示用户从未写过）。 */
    internal fun isLegacyDefaultSpacing(stored: Int?): Boolean =
        stored == null ||
            stored == LEGACY_LYRIC_SPACING ||
            stored == PREVIOUS_LYRIC_SPACING

    /** 旧版本没有这些键时取默认值；读到越界的历史脏数据也夹回允许范围。 */
    internal fun clampLyricOffsetMs(value: Int): Int =
        value.coerceIn(MIN_LYRIC_OFFSET_MS, MAX_LYRIC_OFFSET_MS)

    internal fun clampMinDurationMs(value: Long): Long =
        value.coerceIn(MIN_SCAN_DURATION_MS, MAX_SCAN_DURATION_MS)

    internal fun clampHomeGridStyle(value: Int): Int = value.coerceIn(0, 4)

    internal fun clampListGridStyle(value: Int): Int = value.coerceIn(0, 5)

    internal fun clampPlaylistStyle(value: Int): Int = value.coerceIn(0, 1)

    internal fun clampGridSize(value: Int): Int = value.coerceIn(MIN_GRID_SIZE, MAX_GRID_SIZE)

    internal fun clampAlbumSortOrder(value: Int): Int =
        value.coerceIn(LibraryOrdering.ALBUM_SORT_TITLE_ASC, LibraryOrdering.ALBUM_SORT_SONG_COUNT)

    internal fun clampArtistSortOrder(value: Int): Int =
        value.coerceIn(LibraryOrdering.ARTIST_SORT_NAME_ASC, LibraryOrdering.ARTIST_SORT_NAME_DESC)

    internal fun clampPlaylistSortOrder(value: Int): Int =
        value.coerceIn(LibraryOrdering.PLAYLIST_SORT_NAME_ASC, LibraryOrdering.PLAYLIST_SORT_OLDEST)

    private val validPlaybackThemes = setOf(
        PLAYBACK_THEME_NORMAL, PLAYBACK_THEME_FLAT, PLAYBACK_THEME_PLAIN,
        PLAYBACK_THEME_BLUR, PLAYBACK_THEME_COLOR, PLAYBACK_THEME_SIMPLE,
        PLAYBACK_THEME_ADAPTIVE, PLAYBACK_THEME_MATERIAL, PLAYBACK_THEME_FIT,
        PLAYBACK_THEME_CIRCLE, PLAYBACK_THEME_GRADIENT,
        PLAYBACK_THEME_MD3,
    )

    internal fun clampPlaybackTheme(value: Int): Int =
        if (value in validPlaybackThemes) value else DEFAULT_PLAYBACK_THEME

    internal fun clampCoverTransform(value: Int): Int = value.coerceIn(0, 7)

    internal fun clampBlurAmount(value: Int): Int = value.coerceIn(MIN_BLUR_AMOUNT, MAX_BLUR_AMOUNT)

    internal fun clampLanguage(tag: String): String =
        if (tag in SUPPORTED_LANGUAGES) tag else LANGUAGE_AUTO

    internal fun clampPlaybackSpeed(value: Float): Float =
        value.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)

    internal fun clampPitchSemitones(value: Int): Int =
        value.coerceIn(MIN_PITCH_SEMITONES, MAX_PITCH_SEMITONES)

    internal fun clampEqualizerPreset(preset: String): String =
        if (preset in SUPPORTED_EQUALIZER_PRESETS) preset else DEFAULT_EQUALIZER_PRESET

    internal fun clampEqualizerBands(levels: List<Int>): List<Int> {
        val normalized = List(EQUALIZER_BAND_COUNT) { index ->
            (levels.getOrElse(index) { 0 }).coerceIn(MIN_EQ_BAND_LEVEL, MAX_EQ_BAND_LEVEL)
        }
        return normalized
    }

    internal fun encodeEqualizerBands(levels: List<Int>): String =
        clampEqualizerBands(levels).joinToString(",")

    internal fun parseEqualizerBands(raw: String): List<Int> {
        if (raw.isBlank()) return clampEqualizerBands(emptyList())
        val parsed = raw.split(',').mapNotNull { it.trim().toIntOrNull() }
        return clampEqualizerBands(parsed)
    }

    internal fun clampAppIcon(icon: String): String =
        if (icon in SUPPORTED_APP_ICONS) icon else DEFAULT_APP_ICON

    /** 按 [steps] 档（每档 500ms）调整歌词偏移，结果始终落在 ±5 秒内。 */
    internal fun stepLyricOffsetMs(current: Int, steps: Int): Int =
        clampLyricOffsetMs(clampLyricOffsetMs(current) + steps * LYRIC_OFFSET_STEP_MS)

    /** 按 [steps] 档（每档 5 秒）调整最短时长，结果始终落在 0~300 秒内。 */
    internal fun stepMinDurationMs(current: Long, steps: Int): Long =
        clampMinDurationMs(clampMinDurationMs(current) + steps * SCAN_DURATION_STEP_MS)

    /** 空字符串不是合法的文件夹路径，落盘前统一剔除。 */
    internal fun sanitizeExcludedDirs(dirs: Set<String>): Set<String> =
        dirs.filter { it.isNotBlank() }.toSet()

    fun settings(context: Context): Flow<AppSettings> = context.settingsDataStore.data
        .catch { throwable ->
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { prefs ->
            AppSettings(
                themeMode = prefs[Keys.THEME_MODE] ?: THEME_SYSTEM,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
                sortOrder = prefs[Keys.SORT_ORDER] ?: MediaLibraryRepository.SORT_TITLE,
                onlineLyrics = prefs[Keys.ONLINE_LYRICS] ?: true,
                onlineArtwork = prefs[Keys.ONLINE_ARTWORK] ?: true,
                onlineArtistImages = prefs[Keys.ONLINE_ARTIST_IMAGES] ?: true,
                showTrackInfo = prefs[Keys.SHOW_TRACK_INFO] ?: true,
                lyricFontScale = prefs[Keys.LYRIC_FONT_SCALE] ?: DEFAULT_LYRIC_FONT_SCALE,
                lyricSpacing = prefs[Keys.LYRIC_SPACING] ?: DEFAULT_LYRIC_SPACING,
                historySort = prefs[Keys.HISTORY_SORT] ?: HISTORY_SORT_RECENT,
                lyricOffsetMs = clampLyricOffsetMs(
                    prefs[Keys.LYRIC_OFFSET_MS] ?: DEFAULT_LYRIC_OFFSET_MS
                ),
                minDurationMs = clampMinDurationMs(
                    prefs[Keys.MIN_DURATION_MS] ?: DEFAULT_SCAN_DURATION_MS
                ),
                excludedDirs = sanitizeExcludedDirs(prefs[Keys.EXCLUDED_DIRS] ?: emptySet()),
                homeArtistGridStyle = clampHomeGridStyle(
                    prefs[Keys.HOME_ARTIST_GRID_STYLE] ?: DEFAULT_HOME_ARTIST_GRID_STYLE
                ),
                homeAlbumGridStyle = clampHomeGridStyle(
                    prefs[Keys.HOME_ALBUM_GRID_STYLE] ?: DEFAULT_HOME_ALBUM_GRID_STYLE
                ),
                showHomeBanner = prefs[Keys.SHOW_HOME_BANNER] ?: true,
                showHomeSuggestions = prefs[Keys.SHOW_HOME_SUGGESTIONS] ?: true,
                artistGridStyle = clampListGridStyle(
                    prefs[Keys.ARTIST_GRID_STYLE] ?: DEFAULT_ARTIST_GRID_STYLE
                ),
                albumGridStyle = clampListGridStyle(
                    prefs[Keys.ALBUM_GRID_STYLE] ?: DEFAULT_ALBUM_GRID_STYLE
                ),
                playlistStyle = clampPlaylistStyle(
                    prefs[Keys.PLAYLIST_STYLE] ?: DEFAULT_PLAYLIST_STYLE
                ),
                songGridSize = clampGridSize(
                    prefs[Keys.SONG_GRID_SIZE] ?: DEFAULT_SONG_GRID_SIZE
                ),
                albumGridSize = clampGridSize(
                    prefs[Keys.ALBUM_GRID_SIZE] ?: DEFAULT_ALBUM_GRID_SIZE
                ),
                artistGridSize = clampGridSize(
                    prefs[Keys.ARTIST_GRID_SIZE] ?: DEFAULT_ARTIST_GRID_SIZE
                ),
                playlistGridSize = clampGridSize(
                    prefs[Keys.PLAYLIST_GRID_SIZE] ?: DEFAULT_PLAYLIST_GRID_SIZE
                ),
                songGridStyle = clampListGridStyle(
                    prefs[Keys.SONG_GRID_STYLE] ?: DEFAULT_SONG_GRID_STYLE
                ),
                albumSortOrder = clampAlbumSortOrder(
                    prefs[Keys.ALBUM_SORT_ORDER] ?: DEFAULT_ALBUM_SORT_ORDER
                ),
                artistSortOrder = clampArtistSortOrder(
                    prefs[Keys.ARTIST_SORT_ORDER] ?: DEFAULT_ARTIST_SORT_ORDER
                ),
                playlistSortOrder = clampPlaylistSortOrder(
                    prefs[Keys.PLAYLIST_SORT_ORDER] ?: DEFAULT_PLAYLIST_SORT_ORDER
                ),
                showAlbumArtists = prefs[Keys.SHOW_ALBUM_ARTISTS] ?: false,
                playbackTheme = clampPlaybackTheme(
                    prefs[Keys.PLAYBACK_THEME] ?: DEFAULT_PLAYBACK_THEME
                ),
                albumCoverTransform = clampCoverTransform(
                    prefs[Keys.ALBUM_COVER_TRANSFORM] ?: DEFAULT_ALBUM_COVER_TRANSFORM
                ),
                carouselEffect = prefs[Keys.CAROUSEL_EFFECT] ?: false,
                snowfall = prefs[Keys.SNOWFALL] ?: false,
                blurAmount = clampBlurAmount(prefs[Keys.BLUR_AMOUNT] ?: DEFAULT_BLUR_AMOUNT),
                playerActionButtons = PlayerActionButtons.decode(
                    prefs[Keys.PLAYER_ACTION_BUTTONS]
                ).map { it.id },
                amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
                useManropeFont = prefs[Keys.USE_MANROPE_FONT] ?: false,
                accentColor = prefs[Keys.ACCENT_COLOR] ?: 0,
                wallpaperAccent = prefs[Keys.WALLPAPER_ACCENT] ?: false,
                desaturatedColor = prefs[Keys.DESATURATED_COLOR] ?: false,
                adaptiveColorApp = prefs[Keys.ADAPTIVE_COLOR_APP] ?: false,
                language = clampLanguage(prefs[Keys.LANGUAGE] ?: LANGUAGE_AUTO),
                autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
                lastUpdateCheckAt = (prefs[Keys.LAST_UPDATE_CHECK_AT] ?: 0L).coerceAtLeast(0L),
                latestKnownVersion = prefs[Keys.LATEST_KNOWN_VERSION] ?: "",
                latestReleaseUrl = prefs[Keys.LATEST_RELEASE_URL] ?: "",
                playbackSpeed = clampPlaybackSpeed(prefs[Keys.PLAYBACK_SPEED] ?: 1.0f),
                playbackPitchSemitones = clampPitchSemitones(
                    prefs[Keys.PLAYBACK_PITCH_SEMITONES] ?: 0
                ),
                equalizerEnabled = prefs[Keys.EQUALIZER_ENABLED] ?: false,
                equalizerPreset = clampEqualizerPreset(
                    prefs[Keys.EQUALIZER_PRESET] ?: DEFAULT_EQUALIZER_PRESET
                ),
                equalizerBandLevels = parseEqualizerBands(
                    prefs[Keys.EQUALIZER_BAND_LEVELS] ?: ""
                ),
                resumePlayback = prefs[Keys.RESUME_PLAYBACK] ?: true,
                appIcon = clampAppIcon(prefs[Keys.APP_ICON] ?: DEFAULT_APP_ICON),
            )
        }

    suspend fun setThemeMode(context: Context, mode: Int) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setDynamicColor(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setSortOrder(context: Context, order: Int) {
        context.settingsDataStore.edit { it[Keys.SORT_ORDER] = order }
    }

    suspend fun setOnlineLyrics(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ONLINE_LYRICS] = enabled }
    }

    suspend fun setOnlineArtwork(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ONLINE_ARTWORK] = enabled }
    }

    /** 是否允许按艺术家名联网获取艺术家图片（默认开启）。 */
    suspend fun setOnlineArtistImages(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ONLINE_ARTIST_IMAGES] = enabled }
    }

    suspend fun setShowTrackInfo(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_TRACK_INFO] = enabled }
    }

    suspend fun setLyricFontScale(context: Context, scale: Float) {
        context.settingsDataStore.edit {
            it[Keys.LYRIC_FONT_SCALE] = scale.coerceIn(MIN_LYRIC_FONT_SCALE, MAX_LYRIC_FONT_SCALE)
        }
    }

    suspend fun setLyricSpacing(context: Context, dp: Int) {
        context.settingsDataStore.edit {
            it[Keys.LYRIC_SPACING] = dp.coerceIn(MIN_LYRIC_SPACING, MAX_LYRIC_SPACING)
        }
    }

    suspend fun setHistorySort(context: Context, sort: Int) {
        context.settingsDataStore.edit { it[Keys.HISTORY_SORT] = sort }
    }

    suspend fun setLyricOffsetMs(context: Context, offsetMs: Int) {
        context.settingsDataStore.edit {
            it[Keys.LYRIC_OFFSET_MS] = clampLyricOffsetMs(offsetMs)
        }
    }

    suspend fun setMinDurationMs(context: Context, durationMs: Long) {
        context.settingsDataStore.edit {
            it[Keys.MIN_DURATION_MS] = clampMinDurationMs(durationMs)
        }
    }

    suspend fun setExcludedDirs(context: Context, dirs: Set<String>) {
        context.settingsDataStore.edit {
            it[Keys.EXCLUDED_DIRS] = sanitizeExcludedDirs(dirs)
        }
    }

    suspend fun setHomeArtistGridStyle(context: Context, style: Int) {
        context.settingsDataStore.edit { it[Keys.HOME_ARTIST_GRID_STYLE] = clampHomeGridStyle(style) }
    }

    suspend fun setHomeAlbumGridStyle(context: Context, style: Int) {
        context.settingsDataStore.edit { it[Keys.HOME_ALBUM_GRID_STYLE] = clampHomeGridStyle(style) }
    }

    suspend fun setShowHomeBanner(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_HOME_BANNER] = enabled }
    }

    suspend fun setShowHomeSuggestions(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_HOME_SUGGESTIONS] = enabled }
    }

    suspend fun setArtistGridStyle(context: Context, style: Int) {
        context.settingsDataStore.edit { it[Keys.ARTIST_GRID_STYLE] = clampListGridStyle(style) }
    }

    suspend fun setAlbumGridStyle(context: Context, style: Int) {
        context.settingsDataStore.edit { it[Keys.ALBUM_GRID_STYLE] = clampListGridStyle(style) }
    }

    suspend fun setPlaylistStyle(context: Context, style: Int) {
        context.settingsDataStore.edit { it[Keys.PLAYLIST_STYLE] = clampPlaylistStyle(style) }
    }

    suspend fun setSongGridSize(context: Context, size: Int) {
        context.settingsDataStore.edit { it[Keys.SONG_GRID_SIZE] = clampGridSize(size) }
    }

    suspend fun setAlbumGridSize(context: Context, size: Int) {
        context.settingsDataStore.edit { it[Keys.ALBUM_GRID_SIZE] = clampGridSize(size) }
    }

    suspend fun setArtistGridSize(context: Context, size: Int) {
        context.settingsDataStore.edit { it[Keys.ARTIST_GRID_SIZE] = clampGridSize(size) }
    }

    suspend fun setPlaylistGridSize(context: Context, size: Int) {
        context.settingsDataStore.edit { it[Keys.PLAYLIST_GRID_SIZE] = clampGridSize(size) }
    }

    suspend fun setSongGridStyle(context: Context, style: Int) {
        context.settingsDataStore.edit { it[Keys.SONG_GRID_STYLE] = clampListGridStyle(style) }
    }

    suspend fun setAlbumSortOrder(context: Context, order: Int) {
        context.settingsDataStore.edit { it[Keys.ALBUM_SORT_ORDER] = clampAlbumSortOrder(order) }
    }

    suspend fun setArtistSortOrder(context: Context, order: Int) {
        context.settingsDataStore.edit { it[Keys.ARTIST_SORT_ORDER] = clampArtistSortOrder(order) }
    }

    suspend fun setPlaylistSortOrder(context: Context, order: Int) {
        context.settingsDataStore.edit { it[Keys.PLAYLIST_SORT_ORDER] = clampPlaylistSortOrder(order) }
    }

    suspend fun setShowAlbumArtists(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_ALBUM_ARTISTS] = enabled }
    }

    suspend fun setPlaybackTheme(context: Context, theme: Int) {
        context.settingsDataStore.edit { it[Keys.PLAYBACK_THEME] = clampPlaybackTheme(theme) }
    }

    suspend fun setAlbumCoverTransform(context: Context, transform: Int) {
        context.settingsDataStore.edit { it[Keys.ALBUM_COVER_TRANSFORM] = clampCoverTransform(transform) }
    }

    suspend fun setCarouselEffect(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAROUSEL_EFFECT] = enabled }
    }

    suspend fun setSnowfall(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SNOWFALL] = enabled }
    }

    suspend fun setBlurAmount(context: Context, amount: Int) {
        context.settingsDataStore.edit { it[Keys.BLUR_AMOUNT] = clampBlurAmount(amount) }
    }

    suspend fun setAmoledBlack(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setUseManropeFont(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.USE_MANROPE_FONT] = enabled }
    }

    suspend fun setAccentColor(context: Context, argb: Int) {
        context.settingsDataStore.edit { it[Keys.ACCENT_COLOR] = argb }
    }

    suspend fun setWallpaperAccent(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WALLPAPER_ACCENT] = enabled }
    }

    suspend fun setDesaturatedColor(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DESATURATED_COLOR] = enabled }
    }

    suspend fun setAdaptiveColorApp(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ADAPTIVE_COLOR_APP] = enabled }
    }

    suspend fun setLanguage(context: Context, tag: String) {
        val normalized = clampLanguage(tag)
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = normalized }
    }

    suspend fun setAutoCheckUpdates(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    /**
     * 记录一次更新检查：始终写入检查时间用于 24 小时节流；
     * [latestVersion] / [releaseUrl] 为空时保留上一次查到的版本信息（例如本次失败）。
     */
    suspend fun recordUpdateCheck(
        context: Context,
        checkedAtMs: Long,
        latestVersion: String? = null,
        releaseUrl: String? = null,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_AT] = checkedAtMs.coerceAtLeast(0L)
            if (latestVersion != null) prefs[Keys.LATEST_KNOWN_VERSION] = latestVersion
            if (releaseUrl != null) prefs[Keys.LATEST_RELEASE_URL] = releaseUrl
        }
    }

    /** 上次已经展示过更新日志的版本号；0 表示从未记录（首次安装或首次升级到带此功能的版本）。 */
    suspend fun lastSeenVersionCode(context: Context): Int =
        context.settingsDataStore.data
            .catch { throwable ->
                if (throwable is IOException) emit(emptyPreferences()) else throw throwable
            }
            .map { prefs -> prefs[Keys.LAST_SEEN_VERSION_CODE] ?: 0 }
            .first()

    suspend fun setLastSeenVersionCode(context: Context, versionCode: Int) {
        context.settingsDataStore.edit {
            it[Keys.LAST_SEEN_VERSION_CODE] = versionCode.coerceAtLeast(0)
        }
    }

    /** 上次停留的主页面（底部标签路由）；null 表示还没有记录，默认进 For you 首页。 */
    suspend fun lastTabRoute(context: Context): String? =
        context.settingsDataStore.data
            .catch { throwable ->
                if (throwable is IOException) emit(emptyPreferences()) else throw throwable
            }
            .map { prefs -> prefs[Keys.LAST_TAB_ROUTE] }
            .first()

    suspend fun setLastTabRoute(context: Context, route: String) {
        context.settingsDataStore.edit {
            it[Keys.LAST_TAB_ROUTE] = route
        }
    }

    /** 主页面列表 / 网格上次的滚动位置；null 表示没有记录或记录损坏。 */
    suspend fun scrollPosition(context: Context, route: String): ScrollPosition? =
        context.settingsDataStore.data
            .catch { throwable ->
                if (throwable is IOException) emit(emptyPreferences()) else throw throwable
            }
            .map { prefs -> decodeScrollPosition(prefs[Keys.scrollPosition(route)]) }
            .first()

    suspend fun setScrollPosition(context: Context, route: String, index: Int, offset: Int) {
        context.settingsDataStore.edit {
            it[Keys.scrollPosition(route)] = encodeScrollPosition(index, offset)
        }
    }

    suspend fun setPlaybackSpeed(context: Context, speed: Float) {
        context.settingsDataStore.edit { it[Keys.PLAYBACK_SPEED] = clampPlaybackSpeed(speed) }
    }

    suspend fun setPlaybackPitchSemitones(context: Context, semitones: Int) {
        context.settingsDataStore.edit {
            it[Keys.PLAYBACK_PITCH_SEMITONES] = clampPitchSemitones(semitones)
        }
    }

    suspend fun setEqualizerEnabled(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.EQUALIZER_ENABLED] = enabled }
    }

    suspend fun setEqualizerPreset(context: Context, preset: String) {
        context.settingsDataStore.edit {
            it[Keys.EQUALIZER_PRESET] = clampEqualizerPreset(preset)
        }
    }

    suspend fun setEqualizerBandLevels(context: Context, levels: List<Int>) {
        context.settingsDataStore.edit {
            it[Keys.EQUALIZER_BAND_LEVELS] = encodeEqualizerBands(levels)
        }
    }

    /** 保存播放页操作行的按钮列表（有序、去重、0~5 个；未知 id 会被丢弃）。 */
    suspend fun setPlayerActionButtons(context: Context, ids: List<String>) {
        context.settingsDataStore.edit {
            it[Keys.PLAYER_ACTION_BUTTONS] = PlayerActionButtons.sanitizeIds(ids).joinToString(",")
        }
    }

    suspend fun setAppIcon(context: Context, icon: String) {
        context.settingsDataStore.edit { it[Keys.APP_ICON] = clampAppIcon(icon) }
    }

    /** 是否在启动时续播上次的播放队列与进度（默认开启）。 */
    suspend fun setResumePlayback(context: Context, enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.RESUME_PLAYBACK] = enabled }
    }

    /** 备份恢复用：把 [AppSettings] 整体写回 DataStore（每个值都先夹到合法范围）。 */
    suspend fun restoreSettings(context: Context, settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = settings.themeMode
            prefs[Keys.DYNAMIC_COLOR] = settings.dynamicColor
            prefs[Keys.SORT_ORDER] = settings.sortOrder
            prefs[Keys.ONLINE_LYRICS] = settings.onlineLyrics
            prefs[Keys.ONLINE_ARTWORK] = settings.onlineArtwork
            prefs[Keys.ONLINE_ARTIST_IMAGES] = settings.onlineArtistImages
            prefs[Keys.SHOW_TRACK_INFO] = settings.showTrackInfo
            prefs[Keys.LYRIC_FONT_SCALE] = settings.lyricFontScale.coerceIn(
                MIN_LYRIC_FONT_SCALE, MAX_LYRIC_FONT_SCALE
            )
            prefs[Keys.LYRIC_SPACING] = settings.lyricSpacing.coerceIn(
                MIN_LYRIC_SPACING, MAX_LYRIC_SPACING
            )
            prefs[Keys.HISTORY_SORT] = settings.historySort
            prefs[Keys.LYRIC_OFFSET_MS] = clampLyricOffsetMs(settings.lyricOffsetMs)
            prefs[Keys.MIN_DURATION_MS] = clampMinDurationMs(settings.minDurationMs)
            prefs[Keys.EXCLUDED_DIRS] = sanitizeExcludedDirs(settings.excludedDirs)
            prefs[Keys.HOME_ARTIST_GRID_STYLE] = clampHomeGridStyle(settings.homeArtistGridStyle)
            prefs[Keys.HOME_ALBUM_GRID_STYLE] = clampHomeGridStyle(settings.homeAlbumGridStyle)
            prefs[Keys.SHOW_HOME_BANNER] = settings.showHomeBanner
            prefs[Keys.SHOW_HOME_SUGGESTIONS] = settings.showHomeSuggestions
            prefs[Keys.ARTIST_GRID_STYLE] = clampListGridStyle(settings.artistGridStyle)
            prefs[Keys.ALBUM_GRID_STYLE] = clampListGridStyle(settings.albumGridStyle)
            prefs[Keys.PLAYLIST_STYLE] = clampPlaylistStyle(settings.playlistStyle)
            prefs[Keys.SONG_GRID_SIZE] = clampGridSize(settings.songGridSize)
            prefs[Keys.ALBUM_GRID_SIZE] = clampGridSize(settings.albumGridSize)
            prefs[Keys.ARTIST_GRID_SIZE] = clampGridSize(settings.artistGridSize)
            prefs[Keys.PLAYLIST_GRID_SIZE] = clampGridSize(settings.playlistGridSize)
            prefs[Keys.SONG_GRID_STYLE] = clampListGridStyle(settings.songGridStyle)
            prefs[Keys.ALBUM_SORT_ORDER] = clampAlbumSortOrder(settings.albumSortOrder)
            prefs[Keys.ARTIST_SORT_ORDER] = clampArtistSortOrder(settings.artistSortOrder)
            prefs[Keys.PLAYLIST_SORT_ORDER] = clampPlaylistSortOrder(settings.playlistSortOrder)
            prefs[Keys.SHOW_ALBUM_ARTISTS] = settings.showAlbumArtists
            prefs[Keys.PLAYBACK_THEME] = clampPlaybackTheme(settings.playbackTheme)
            prefs[Keys.ALBUM_COVER_TRANSFORM] = clampCoverTransform(settings.albumCoverTransform)
            prefs[Keys.CAROUSEL_EFFECT] = settings.carouselEffect
            prefs[Keys.SNOWFALL] = settings.snowfall
            prefs[Keys.BLUR_AMOUNT] = clampBlurAmount(settings.blurAmount)
            prefs[Keys.PLAYER_ACTION_BUTTONS] = PlayerActionButtons.encode(
                PlayerActionButtons.sanitize(settings.playerActionButtons)
            )
            prefs[Keys.AMOLED_BLACK] = settings.amoledBlack
            prefs[Keys.USE_MANROPE_FONT] = settings.useManropeFont
            prefs[Keys.ACCENT_COLOR] = settings.accentColor
            prefs[Keys.WALLPAPER_ACCENT] = settings.wallpaperAccent
            prefs[Keys.DESATURATED_COLOR] = settings.desaturatedColor
            prefs[Keys.ADAPTIVE_COLOR_APP] = settings.adaptiveColorApp
            prefs[Keys.LANGUAGE] = clampLanguage(settings.language)
            prefs[Keys.AUTO_CHECK_UPDATES] = settings.autoCheckUpdates
            prefs[Keys.LAST_UPDATE_CHECK_AT] = settings.lastUpdateCheckAt.coerceAtLeast(0L)
            prefs[Keys.LATEST_KNOWN_VERSION] = settings.latestKnownVersion
            prefs[Keys.LATEST_RELEASE_URL] = settings.latestReleaseUrl
            prefs[Keys.PLAYBACK_SPEED] = clampPlaybackSpeed(settings.playbackSpeed)
            prefs[Keys.PLAYBACK_PITCH_SEMITONES] =
                clampPitchSemitones(settings.playbackPitchSemitones)
            prefs[Keys.EQUALIZER_ENABLED] = settings.equalizerEnabled
            prefs[Keys.EQUALIZER_PRESET] = clampEqualizerPreset(settings.equalizerPreset)
            prefs[Keys.EQUALIZER_BAND_LEVELS] = encodeEqualizerBands(settings.equalizerBandLevels)
            prefs[Keys.RESUME_PLAYBACK] = settings.resumePlayback
            prefs[Keys.APP_ICON] = clampAppIcon(settings.appIcon)
        }
    }
}
