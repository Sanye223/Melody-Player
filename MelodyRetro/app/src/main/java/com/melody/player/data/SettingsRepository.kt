package com.melody.player.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    /** 是否在播放界面显示格式 / 比特率 / 采样率。 */
    val showTrackInfo: Boolean = true,
    /** 歌词字号缩放，1.2 为默认（范围 0.8~1.5），即正文 16sp → 19.2sp。 */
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
)

private val Context.settingsDataStore by preferencesDataStore(name = "melody_settings")

/** 使用 DataStore 持久化主题、动态取色与排序偏好。 */
object SettingsRepository {

    const val MIN_LYRIC_FONT_SCALE = 0.8f
    const val MAX_LYRIC_FONT_SCALE = 1.5f
    const val MIN_LYRIC_SPACING = 2
    const val MAX_LYRIC_SPACING = 24

    /** 默认歌词字号：比正文大 20%（16sp → 19.2sp）。取值落在字号滑块的档位上。 */
    const val DEFAULT_LYRIC_FONT_SCALE = 1.2f

    /** 默认上下间距：字号变大后间距收窄，整屏能多看两行。 */
    const val DEFAULT_LYRIC_SPACING = 4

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

    /** 2.4.4 及更早版本的默认值，仅用于一次性迁移。 */
    private const val LEGACY_LYRIC_FONT_SCALE = 1.0f
    private const val LEGACY_LYRIC_SPACING = 9

    /** 设置项版本。改动默认值时必须 +1，老用户才会跟着升级。 */
    private const val SETTINGS_SCHEMA = 2

    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    private object Keys {
        val THEME_MODE = intPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SORT_ORDER = intPreferencesKey("sort_order")
        val ONLINE_LYRICS = booleanPreferencesKey("online_lyrics")
        val ONLINE_ARTWORK = booleanPreferencesKey("online_artwork")
        val SHOW_TRACK_INFO = booleanPreferencesKey("show_track_info")
        val LYRIC_FONT_SCALE = floatPreferencesKey("lyric_font_scale")
        val LYRIC_SPACING = intPreferencesKey("lyric_spacing")
        val HISTORY_SORT = intPreferencesKey("history_sort")
        val LYRIC_OFFSET_MS = intPreferencesKey("lyric_offset_ms")
        val MIN_DURATION_MS = longPreferencesKey("min_duration_ms")
        val EXCLUDED_DIRS = stringSetPreferencesKey("excluded_dirs")
        val SCHEMA = intPreferencesKey("settings_schema")
    }

    /**
     * 把仍是「旧默认值」的歌词字号/间距升级到新的默认值，只执行一次。
     *
     * 只动等于旧默认（1.0× / 9dp）或从未写过的项 —— 用户自己调过的数值一律保留，
     * 否则等于替人做决定。
     */
    suspend fun migrateLyricDefaultsIfNeeded(context: Context) {
        val prefs = context.settingsDataStore.data
            .catch { throwable ->
                if (throwable is IOException) emit(emptyPreferences()) else throw throwable
            }
            .first()
        if ((prefs[Keys.SCHEMA] ?: 1) >= SETTINGS_SCHEMA) return

        val font = prefs[Keys.LYRIC_FONT_SCALE]
        val spacing = prefs[Keys.LYRIC_SPACING]
        context.settingsDataStore.edit { p ->
            if (isLegacyDefaultFontScale(font)) p[Keys.LYRIC_FONT_SCALE] = DEFAULT_LYRIC_FONT_SCALE
            if (isLegacyDefaultSpacing(spacing)) p[Keys.LYRIC_SPACING] = DEFAULT_LYRIC_SPACING
            p[Keys.SCHEMA] = SETTINGS_SCHEMA
        }
    }

    /** 该字号是否仍是旧默认（`null` 表示用户从未写过）。 */
    internal fun isLegacyDefaultFontScale(stored: Float?): Boolean =
        stored == null || stored == LEGACY_LYRIC_FONT_SCALE

    /** 该间距是否仍是旧默认（`null` 表示用户从未写过）。 */
    internal fun isLegacyDefaultSpacing(stored: Int?): Boolean =
        stored == null || stored == LEGACY_LYRIC_SPACING

    /** 旧版本没有这些键时取默认值；读到越界的历史脏数据也夹回允许范围。 */
    internal fun clampLyricOffsetMs(value: Int): Int =
        value.coerceIn(MIN_LYRIC_OFFSET_MS, MAX_LYRIC_OFFSET_MS)

    internal fun clampMinDurationMs(value: Long): Long =
        value.coerceIn(MIN_SCAN_DURATION_MS, MAX_SCAN_DURATION_MS)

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
}
