package com.melody.player.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/** 一首歌的播放统计。 */
data class PlayStat(
    /** 累计播放次数，「我的最爱」按它排序。 */
    val count: Int,
    /** 最后一次播放的时间戳，「最近播放」按它排序。 */
    val lastPlayedAt: Long,
)

/** 一次完整播放事件（用于收听统计的时间分布与趋势）。 */
data class PlayEvent(
    val trackId: Long,
    val playedAt: Long,
    val durationMs: Long = 0L,
    /** 本次实际累计收听的毫秒数（暂停 / 切歌时刷新；旧事件为 0，统计时按曲目时长兜底）。 */
    val listenedMs: Long = 0L,
)

private val Context.playStatsDataStore by preferencesDataStore(name = "play_stats")

/**
 * 播放统计（RetroMusicPlayer 的 For you 页靠它撑起「最多播放 / 最近播放」两组）。
 *
 * 上游存在 SQLite 的 `play_count` / `last_played` 两列里；我们的曲库直接从 MediaStore
 * 读，没有自己的表，所以单独存一份。
 *
 * 编码用 `id,count,last;id,count,last`：几百首歌量级，解析开销可以忽略，
 * 也省掉引入序列化库 / 建 Room 表的成本。
 *
 * 2.15.7 起额外记录完整播放事件（`trackId,playedAt,durationMs;...`），
 * 用于收听统计页的时段分布与最近趋势；旧数据没有事件，仍参与全时段榜单。
 */
object PlayStatsRepository {

    private val KEY_STATS = stringPreferencesKey("stats")
    private val KEY_EVENTS = stringPreferencesKey("events")

    /** 本地最多保留的播放事件条数。 */
    const val MAX_EVENTS = 5000

    /** 播放事件最长保留时间（365 天）。 */
    const val EVENT_RETENTION_MS = 365L * 24L * 60L * 60L * 1000L

    fun stats(context: Context): Flow<Map<Long, PlayStat>> = context.playStatsDataStore.data
        .catch { throwable ->
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { prefs -> parse(prefs[KEY_STATS]) }

    fun events(context: Context): Flow<List<PlayEvent>> = context.playStatsDataStore.data
        .catch { throwable ->
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { prefs -> parseEvents(prefs[KEY_EVENTS]) }

    /** 备份用：读取当前全部播放统计。 */
    suspend fun snapshot(context: Context): Map<Long, PlayStat> = stats(context).first()

    /** 备份用：读取当前全部播放事件。 */
    suspend fun snapshotEvents(context: Context): List<PlayEvent> = events(context).first()

    /** 备份恢复用：用 [map] 整体替换播放统计（忽略非正曲目 id）。 */
    suspend fun replaceAll(context: Context, map: Map<Long, PlayStat>) {
        val sanitized = map.filter { it.key > 0L }
        context.playStatsDataStore.edit { prefs ->
            prefs[KEY_STATS] = encode(sanitized)
        }
    }

    /** 备份恢复用：用 [events] 整体替换播放事件（清洗、按时间排序并截断到上限）。 */
    suspend fun replaceAllEvents(context: Context, events: List<PlayEvent>) {
        val sanitized = sanitizeEvents(events)
        context.playStatsDataStore.edit { prefs ->
            prefs[KEY_EVENTS] = encodeEvents(sanitized)
        }
    }

    /**
     * 记一次「完整播放」：次数 +1，刷新时间戳，并追加一条播放事件。
     * 播放满 [com.melody.player.playback.PLAY_COUNT_THRESHOLD_MS] 才由播放器调用。
     */
    suspend fun recordPlay(
        context: Context,
        trackId: Long,
        durationMs: Long = 0L,
        listenedMs: Long = 0L,
    ) {
        if (trackId <= 0L) return
        val now = System.currentTimeMillis()
        context.playStatsDataStore.edit { prefs ->
            val map = parse(prefs[KEY_STATS]).toMutableMap()
            val old = map[trackId]
            map[trackId] = PlayStat(
                count = (old?.count ?: 0) + 1,
                lastPlayedAt = now,
            )
            prefs[KEY_STATS] = encode(map)
            val events = parseEvents(prefs[KEY_EVENTS]).toMutableList()
            events += PlayEvent(
                trackId = trackId,
                playedAt = now,
                durationMs = durationMs.coerceAtLeast(0L),
                listenedMs = listenedMs.coerceAtLeast(0L),
            )
            prefs[KEY_EVENTS] = encodeEvents(pruneEvents(events, now))
        }
    }

    /** 刷新当前曲目最近一条播放事件的实际收听时长（暂停 / 切歌 / 定期落盘时调用）。 */
    suspend fun updateLatestEventListened(context: Context, trackId: Long, listenedMs: Long) {
        if (trackId <= 0L || listenedMs <= 0L) return
        context.playStatsDataStore.edit { prefs ->
            val events = parseEvents(prefs[KEY_EVENTS]).toMutableList()
            val index = events.indexOfLast { it.trackId == trackId }
            if (index < 0) return@edit
            val old = events[index]
            val updated = old.copy(listenedMs = maxOf(old.listenedMs, listenedMs))
            if (updated != old) {
                events[index] = updated
                prefs[KEY_EVENTS] = encodeEvents(events)
            }
        }
    }

    /**
     * 只刷新「最后播放时间」，不动次数 —— 用户点开播放就记，历史里立即出现；
     * 次数仍要等播放满阈值。对应「历史（什么时候听的）」与「次数（听了多少）」的分工。
     */
    suspend fun touchPlay(context: Context, trackId: Long) {
        if (trackId <= 0L) return
        context.playStatsDataStore.edit { prefs ->
            val map = parse(prefs[KEY_STATS]).toMutableMap()
            val old = map[trackId]
            map[trackId] = PlayStat(
                count = old?.count ?: 0,
                lastPlayedAt = System.currentTimeMillis(),
            )
            prefs[KEY_STATS] = encode(map)
        }
    }

    internal fun encode(map: Map<Long, PlayStat>): String = map.entries.joinToString(";") {
        "${it.key},${it.value.count},${it.value.lastPlayedAt}"
    }

    /** 解析容错：坏行直接跳过，不让一条脏数据把整个统计读挂。 */
    internal fun parse(raw: String?): Map<Long, PlayStat> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = HashMap<Long, PlayStat>()
        raw.split(';').forEach { line ->
            val parts = line.split(',')
            if (parts.size != 3) return@forEach
            val id = parts[0].toLongOrNull() ?: return@forEach
            val count = parts[1].toIntOrNull() ?: return@forEach
            val last = parts[2].toLongOrNull() ?: return@forEach
            out[id] = PlayStat(count, last)
        }
        return out
    }

    internal fun encodeEvents(events: List<PlayEvent>): String = events.joinToString(";") {
        "${it.trackId},${it.playedAt},${it.durationMs},${it.listenedMs}"
    }

    internal fun parseEvents(raw: String?): List<PlayEvent> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<PlayEvent>()
        raw.split(';').forEach { line ->
            val parts = line.split(',')
            if (parts.size != 3 && parts.size != 4) return@forEach
            val trackId = parts[0].toLongOrNull() ?: return@forEach
            val playedAt = parts[1].toLongOrNull() ?: return@forEach
            val durationMs = parts[2].toLongOrNull() ?: return@forEach
            val listenedMs = if (parts.size == 4) parts[3].toLongOrNull() ?: return@forEach else 0L
            if (trackId > 0L && playedAt > 0L && durationMs >= 0L && listenedMs >= 0L) {
                out += PlayEvent(trackId, playedAt, durationMs, listenedMs)
            }
        }
        return out
    }

    /** 清洗并截断事件：只保留合法事件，按时间升序，最多保留最近 [MAX_EVENTS] 条。 */
    fun sanitizeEvents(events: List<PlayEvent>): List<PlayEvent> = events
        .filter { it.trackId > 0L && it.playedAt > 0L && it.durationMs >= 0L && it.listenedMs >= 0L }
        .sortedBy { it.playedAt }
        .takeLast(MAX_EVENTS)

    /** 按保留期与条数上限裁剪事件（用于新记录时；恢复备份不按当前时间裁剪旧事件）。 */
    fun pruneEvents(events: List<PlayEvent>, now: Long = System.currentTimeMillis()): List<PlayEvent> {
        val cutoff = now - EVENT_RETENTION_MS
        return sanitizeEvents(events.filter { it.playedAt >= cutoff })
    }
}
