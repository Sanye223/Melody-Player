package com.melody.player.data

import com.melody.player.data.model.Track
import java.util.Calendar
import java.util.TimeZone

enum class StatsRange(val days: Int?) {
    WEEK(7),
    MONTH(30),
    ALL(null),
}

data class TrackPlayRank(
    val track: Track,
    val plays: Int,
    val listenedDurationMs: Long,
)

data class AlbumPlayRank(
    val albumId: Long,
    val title: String,
    val artist: String,
    val plays: Int,
    val listenedDurationMs: Long,
)

data class ArtistPlayRank(
    val artistId: Long,
    val name: String,
    val plays: Int,
    val listenedDurationMs: Long,
    val artworkAlbumId: Long,
)

data class DayPlayBucket(
    val dayStartMs: Long,
    val plays: Int,
    val durationMs: Long,
)

data class RecentPlay(
    val track: Track,
    val lastPlayedAt: Long,
)

/** 「今天」的收听统计（按本地自然日，从当天 0 点起算）。 */
data class TodayStats(
    val plays: Int,
    val listenedDurationMs: Long,
    val uniqueTracks: Int,
) {
    val isEmpty: Boolean get() = plays == 0 && listenedDurationMs == 0L
}

data class StatsOverview(
    val range: StatsRange,
    val totalPlays: Int,
    val listenedDurationMs: Long,
    val uniqueTracks: Int,
    val eventCount: Int,
    val topTracks: List<TrackPlayRank>,
    val topAlbums: List<AlbumPlayRank>,
    val topArtists: List<ArtistPlayRank>,
    val hourlyPlays: List<Int>,
    /** 与 [hourlyPlays] 同下标的实际收听时长（毫秒），用于图表按住查看。 */
    val hourlyDurationMs: List<Long> = emptyList(),
    val dailyBuckets: List<DayPlayBucket>,
    val recentPlays: List<RecentPlay>,
) {
    val isEmpty: Boolean get() = totalPlays == 0 && eventCount == 0
}

/**
 * 收听统计的纯聚合逻辑：把播放统计（全时段次数 / 最近播放）与播放事件（时段 / 趋势）
 * 整理成统计页所需的数据。不依赖 Android，JVM 单测直接覆盖。
 */
object PlayStatsAnalytics {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun compute(
        tracks: List<Track>,
        stats: Map<Long, PlayStat>,
        events: List<PlayEvent>,
        range: StatsRange,
        now: Long,
        zone: TimeZone = TimeZone.getDefault(),
        topLimit: Int = 5,
        recentLimit: Int = 10,
    ): StatsOverview {
        val tracksById = tracks.associateBy { it.id }
        val rangeStart = range.days?.let { now - it * DAY_MS }
        val inRangeEvents = events.filter { event ->
            event.trackId in tracksById && (rangeStart == null || event.playedAt >= rangeStart)
        }

        val playsById = HashMap<Long, Int>()
        val durationById = HashMap<Long, Long>()
        var totalPlays = 0
        var totalDuration = 0L

        if (range == StatsRange.ALL) {
            val eventsByTrack = events
                .filter { it.trackId in tracksById }
                .groupBy { it.trackId }
            tracks.forEach { track ->
                val count = stats[track.id]?.count ?: 0
                if (count > 0) {
                    playsById[track.id] = count
                    val trackEvents = eventsByTrack[track.id].orEmpty()
                    val actualListened = trackEvents.sumOf { it.listenedMs }
                    val listenedEventCount = trackEvents.count { it.listenedMs > 0L }
                    val legacyPlays = (count - listenedEventCount).coerceAtLeast(0)
                    val duration = actualListened +
                        legacyPlays * track.durationMs.coerceAtLeast(0L)
                    durationById[track.id] = duration
                    totalPlays += count
                    totalDuration += duration
                }
            }
        } else {
            inRangeEvents.forEach { event ->
                val track = tracksById[event.trackId] ?: return@forEach
                playsById[event.trackId] = (playsById[event.trackId] ?: 0) + 1
                val duration = if (event.listenedMs > 0L) {
                    event.listenedMs
                } else {
                    event.durationMs.takeIf { it > 0L } ?: track.durationMs.coerceAtLeast(0L)
                }
                durationById[event.trackId] = (durationById[event.trackId] ?: 0L) + duration
                totalPlays++
                totalDuration += duration
            }
        }

        val playedRows = tracks.mapNotNull { track ->
            val plays = playsById[track.id] ?: 0
            if (plays <= 0) null else Triple(track, plays, durationById[track.id] ?: 0L)
        }

        val topTracks = playedRows
            .map { TrackPlayRank(it.first, it.second, it.third) }
            .sortedWith(
                compareByDescending<TrackPlayRank> { it.plays }
                    .thenBy { it.track.title.lowercase() }
                    .thenBy { it.track.id },
            )
            .take(topLimit)

        val topAlbums = playedRows
            .groupBy { it.first.albumId }
            .map { (albumId, rows) ->
                val first = rows.first().first
                AlbumPlayRank(
                    albumId = albumId,
                    title = first.album,
                    artist = first.artist,
                    plays = rows.sumOf { it.second },
                    listenedDurationMs = rows.sumOf { it.third },
                )
            }
            .sortedWith(
                compareByDescending<AlbumPlayRank> { it.plays }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.albumId },
            )
            .take(topLimit)

        val topArtists = playedRows
            .groupBy { it.first.artistId }
            .map { (artistId, rows) ->
                val first = rows.first().first
                ArtistPlayRank(
                    artistId = artistId,
                    name = first.artist,
                    plays = rows.sumOf { it.second },
                    listenedDurationMs = rows.sumOf { it.third },
                    artworkAlbumId = first.albumId,
                )
            }
            .sortedWith(
                compareByDescending<ArtistPlayRank> { it.plays }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.artistId },
            )
            .take(topLimit)

        val chartEvents = if (range == StatsRange.ALL) {
            events.filter { it.trackId in tracksById }
        } else {
            inRangeEvents
        }
        val calendar = Calendar.getInstance(zone)
        val hourly = IntArray(24)
        val hourlyDuration = LongArray(24)
        chartEvents.forEach { event ->
            calendar.timeInMillis = event.playedAt
            val hour = calendar.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            hourly[hour]++
            val trackDuration = tracksById[event.trackId]?.durationMs ?: 0L
            hourlyDuration[hour] += eventListenedDuration(event, trackDuration)
        }

        val bucketDays = when (range) {
            StatsRange.WEEK -> 7
            StatsRange.MONTH, StatsRange.ALL -> 30
        }
        val dayStarts = buildDayStarts(now, bucketDays, zone)
        val dayIndex = dayStarts.withIndex().associate { it.value to it.index }
        val bucketPlays = IntArray(bucketDays)
        val bucketDurations = LongArray(bucketDays)
        chartEvents.forEach { event ->
            val index = dayIndex[startOfDay(event.playedAt, zone)] ?: return@forEach
            val trackDuration = tracksById[event.trackId]?.durationMs ?: 0L
            bucketPlays[index]++
            bucketDurations[index] += eventListenedDuration(event, trackDuration)
        }
        val dailyBuckets = dayStarts.mapIndexed { index, dayStart ->
            DayPlayBucket(
                dayStartMs = dayStart,
                plays = bucketPlays[index],
                durationMs = bucketDurations[index],
            )
        }

        val recentPlays = if (range == StatsRange.ALL) {
            tracks.mapNotNull { track ->
                val last = stats[track.id]?.lastPlayedAt ?: 0L
                if (last > 0L) RecentPlay(track, last) else null
            }.sortedByDescending { it.lastPlayedAt }.take(recentLimit)
        } else {
            val lastById = HashMap<Long, Long>()
            inRangeEvents.forEach { event ->
                lastById[event.trackId] = maxOf(lastById[event.trackId] ?: 0L, event.playedAt)
            }
            tracks.mapNotNull { track ->
                lastById[track.id]?.let { RecentPlay(track, it) }
            }.sortedByDescending { it.lastPlayedAt }.take(recentLimit)
        }

        return StatsOverview(
            range = range,
            totalPlays = totalPlays,
            listenedDurationMs = totalDuration,
            uniqueTracks = playedRows.size,
            eventCount = chartEvents.size,
            topTracks = topTracks,
            topAlbums = topAlbums,
            topArtists = topArtists,
            hourlyPlays = hourly.toList(),
            hourlyDurationMs = hourlyDuration.toList(),
            dailyBuckets = dailyBuckets,
            recentPlays = recentPlays,
        )
    }

    /** 今天的收听统计：当天 0 点（本地时区）之后的播放事件。 */
    fun today(
        tracks: List<Track>,
        events: List<PlayEvent>,
        now: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): TodayStats {
        val tracksById = tracks.associateBy { it.id }
        val dayStart = startOfDay(now, zone)
        val todays = events.filter { event ->
            event.trackId in tracksById && event.playedAt >= dayStart && event.playedAt <= now
        }
        val ids = HashSet<Long>()
        var duration = 0L
        todays.forEach { event ->
            ids += event.trackId
            duration += eventListenedDuration(event, tracksById[event.trackId]?.durationMs ?: 0L)
        }
        return TodayStats(
            plays = todays.size,
            listenedDurationMs = duration,
            uniqueTracks = ids.size,
        )
    }

    /** 单条事件的收听时长：优先实际累计时长，旧事件按事件时长 / 曲目时长兜底。 */
    private fun eventListenedDuration(event: PlayEvent, trackDurationMs: Long): Long =
        if (event.listenedMs > 0L) {
            event.listenedMs
        } else {
            event.durationMs.takeIf { it > 0L } ?: trackDurationMs
        }

    private fun startOfDay(timestamp: Long, zone: TimeZone): Long {
        val calendar = Calendar.getInstance(zone)
        calendar.timeInMillis = timestamp
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun buildDayStarts(now: Long, days: Int, zone: TimeZone): List<Long> {
        val calendar = Calendar.getInstance(zone)
        calendar.timeInMillis = startOfDay(now, zone)
        val starts = ArrayList<Long>(days)
        repeat(days) {
            starts += calendar.timeInMillis
            calendar.add(Calendar.DAY_OF_YEAR, -1)
        }
        starts.reverse()
        return starts
    }
}
