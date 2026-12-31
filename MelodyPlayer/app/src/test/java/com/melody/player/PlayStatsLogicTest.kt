package com.melody.player

import com.melody.player.data.PlayEvent
import com.melody.player.data.PlayStat
import com.melody.player.data.PlayStatsAnalytics
import com.melody.player.data.PlayStatsRepository
import com.melody.player.data.StatsRange
import com.melody.player.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.TimeZone

class PlayStatsLogicTest {

    private val now = Instant.parse("2026-12-30T12:00:00Z").toEpochMilli()
    private val utc = TimeZone.getTimeZone("UTC")

    private fun track(
        id: Long,
        title: String,
        artist: String = "歌手$id",
        album: String = "专辑$id",
        durationMs: Long = 200_000L,
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = id * 10,
        album = album,
        albumId = id * 100,
        durationMs = durationMs,
        trackNumber = 1,
        year = 2020,
        path = "/music/$id.mp3",
        uriString = "content://media/external/audio/media/$id",
        dateAdded = 0L,
    )

    private fun event(trackId: Long, hoursAgo: Long, durationMs: Long = 200_000L) =
        PlayEvent(trackId = trackId, playedAt = now - hoursAgo * 3_600_000L, durationMs = durationMs)

    @Test
    fun `今天统计只算当天事件并按实际时长累加`() {
        val tracks = listOf(track(1L, "A", durationMs = 200_000L), track(2L, "B", durationMs = 180_000L))
        // now 是 12:00 UTC：3 小时前属于今天，13 小时前属于昨天
        val events = listOf(
            PlayEvent(1L, now - 3 * 3_600_000L, 200_000L, 65_000L),
            PlayEvent(1L, now - 1 * 3_600_000L, 200_000L, 0L),
            PlayEvent(2L, now - 2 * 3_600_000L, 180_000L, 42_000L),
            PlayEvent(2L, now - 13 * 3_600_000L, 180_000L, 30_000L),
            PlayEvent(999L, now - 1 * 3_600_000L, 100_000L, 10_000L),
        )
        val today = PlayStatsAnalytics.today(tracks, events, now, utc)
        assertEquals(3, today.plays)
        assertEquals(65_000L + 200_000L + 42_000L, today.listenedDurationMs)
        assertEquals(2, today.uniqueTracks)
        // 今天没有播放时全部为 0
        val empty = PlayStatsAnalytics.today(tracks, emptyList(), now, utc)
        assertEquals(0, empty.plays)
        assertEquals(0L, empty.listenedDurationMs)
        assertEquals(0, empty.uniqueTracks)
        assertTrue(empty.isEmpty)
    }

    // ------------------------------------------------------------------ 事件编解码 / 清洗

    @Test
    fun `播放事件编码往返且坏行被跳过`() {
        val events = listOf(
            PlayEvent(1L, 1000L, 200_000L, 65_000L),
            PlayEvent(2L, 2000L, 0L),
        )
        val encoded = PlayStatsRepository.encodeEvents(events)
        assertEquals(events, PlayStatsRepository.parseEvents(encoded))

        // 旧版 3 字段记录仍然可读，实际收听时长默认为 0（统计时回退到曲目时长）
        val dirty = "1,1000,200;bad;0,5,5;3,-1,2;4,5000,-3;2,2000,0;5,3000,0;6,4000,100,-1;7,6000,100,250"
        assertEquals(
            listOf(
                PlayEvent(1L, 1000L, 200L),
                PlayEvent(2L, 2000L, 0L),
                PlayEvent(5L, 3000L, 0L),
                PlayEvent(7L, 6000L, 100L, 250L),
            ),
            PlayStatsRepository.parseEvents(dirty),
        )
        assertTrue(PlayStatsRepository.parseEvents(null).isEmpty())
    }

    @Test
    fun `事件清洗按时间排序去非法并截断到上限`() {
        val events = listOf(
            PlayEvent(2L, 2000L, 10L),
            PlayEvent(1L, 1000L, 10L),
            PlayEvent(0L, 1500L, 10L),
            PlayEvent(3L, -1L, 10L),
            PlayEvent(4L, 1600L, -5L),
            PlayEvent(5L, 1700L, 10L, -1L),
        )
        assertEquals(
            listOf(PlayEvent(1L, 1000L, 10L), PlayEvent(2L, 2000L, 10L)),
            PlayStatsRepository.sanitizeEvents(events),
        )

        val many = (1..PlayStatsRepository.MAX_EVENTS + 20).map { PlayEvent(1L, it.toLong(), 0L) }
        val sanitized = PlayStatsRepository.sanitizeEvents(many)
        assertEquals(PlayStatsRepository.MAX_EVENTS, sanitized.size)
        assertEquals((21).toLong(), sanitized.first().playedAt)
        assertEquals((PlayStatsRepository.MAX_EVENTS + 20).toLong(), sanitized.last().playedAt)
    }

    @Test
    fun `事件按保留期裁剪`() {
        val old = PlayEvent(1L, now - PlayStatsRepository.EVENT_RETENTION_MS - 1L, 100L)
        val fresh = PlayEvent(1L, now - 1000L, 100L)
        assertEquals(
            listOf(fresh),
            PlayStatsRepository.pruneEvents(listOf(old, fresh), now),
        )
    }

    // ------------------------------------------------------------------ 统计聚合

    @Test
    fun `全时段统计沿用旧次数并估算旧记录时长`() {
        val tracks = listOf(
            track(1, "A", durationMs = 200_000L).copy(artistId = 10L, albumId = 100L),
            track(2, "B", durationMs = 100_000L).copy(artistId = 10L, albumId = 100L),
            track(3, "C", durationMs = 300_000L),
        )
        val stats = mapOf(
            1L to PlayStat(5, 1000L),
            2L to PlayStat(2, 3000L),
            3L to PlayStat(1, 2000L),
        )
        val events = listOf(
            event(1, 1),
            event(1, 48),
            event(2, 3, 100_000L),
            event(3, 240, 300_000L),
        )

        val overview = PlayStatsAnalytics.compute(tracks, stats, events, StatsRange.ALL, now, utc)

        assertFalse(overview.isEmpty)
        assertEquals(8, overview.totalPlays)
        assertEquals(3, overview.uniqueTracks)
        assertEquals(1_500_000L, overview.listenedDurationMs)
        assertEquals(listOf(1L, 2L, 3L), overview.topTracks.map { it.track.id })
        assertEquals(5, overview.topTracks.first().plays)
        assertEquals(4, overview.eventCount)
        assertEquals(30, overview.dailyBuckets.size)
        assertEquals(24, overview.hourlyPlays.size)
        assertEquals(1, overview.hourlyPlays[11])
        assertEquals(2, overview.hourlyPlays[12])
        assertEquals(1, overview.hourlyPlays[9])
        assertEquals(0, overview.hourlyPlays[2])
        // 每小时柱子对应的收听时长（毫秒）；旧事件按事件时长 / 曲目时长兜底
        assertEquals(24, overview.hourlyDurationMs.size)
        assertEquals(200_000L, overview.hourlyDurationMs[11])
        assertEquals(500_000L, overview.hourlyDurationMs[12])
        assertEquals(100_000L, overview.hourlyDurationMs[9])
        assertEquals(0L, overview.hourlyDurationMs[2])
        assertEquals(listOf(2L, 3L, 1L), overview.recentPlays.map { it.track.id })
        assertEquals(7, overview.topAlbums.first().plays)
        assertEquals(7, overview.topArtists.first().plays)
    }

    @Test
    fun `全时段优先累计实际收听时长并对旧次数兜底`() {
        val tracks = listOf(
            track(1, "A", durationMs = 200_000L),
            track(2, "B", durationMs = 180_000L),
        )
        val stats = mapOf(
            1L to PlayStat(3, 1000L),
            2L to PlayStat(1, 2000L),
        )
        val events = listOf(
            PlayEvent(1L, now - 3_600_000L, 200_000L, 60_000L),
            PlayEvent(1L, now - 48 * 3_600_000L, 200_000L, 120_000L),
            PlayEvent(2L, now - 2 * 3_600_000L, 180_000L, 45_000L),
        )

        val all = PlayStatsAnalytics.compute(tracks, stats, events, StatsRange.ALL, now, utc)
        // 曲目 1：2 条实际时长 60s + 120s，剩余 1 次旧次数按曲目时长 200s 兜底；曲目 2：45s
        assertEquals(425_000L, all.listenedDurationMs)
        assertEquals(380_000L, all.topTracks.first { it.track.id == 1L }.listenedDurationMs)
        assertEquals(60_000L, all.hourlyDurationMs[11])
        assertEquals(120_000L, all.hourlyDurationMs[12])
        assertEquals(45_000L, all.hourlyDurationMs[10])

        val week = PlayStatsAnalytics.compute(tracks, stats, events, StatsRange.WEEK, now, utc)
        assertEquals(225_000L, week.listenedDurationMs)
        assertEquals(3, week.eventCount)
        assertEquals(60_000L, week.hourlyDurationMs[11])
        assertEquals(120_000L, week.hourlyDurationMs[12])
        assertEquals(45_000L, week.hourlyDurationMs[10])
    }

    @Test
    fun `最近 7 天只统计范围内事件并按事件聚合专辑艺术家`() {
        val tracks = listOf(
            track(1, "A", artist = "同一人", album = "同一专辑", durationMs = 200_000L)
                .copy(artistId = 10L, albumId = 100L),
            track(2, "B", artist = "同一人", album = "同一专辑", durationMs = 100_000L)
                .copy(artistId = 10L, albumId = 100L),
            track(3, "C", artist = "另一人", album = "另一专辑", durationMs = 300_000L),
        )
        val stats = mapOf(
            1L to PlayStat(5, 1000L),
            2L to PlayStat(2, 3000L),
            3L to PlayStat(1, 2000L),
        )
        val events = listOf(
            event(1, 1),
            event(1, 48),
            event(2, 3, 100_000L),
            event(3, 240, 300_000L),
        )

        val overview = PlayStatsAnalytics.compute(tracks, stats, events, StatsRange.WEEK, now, utc)

        assertEquals(3, overview.totalPlays)
        assertEquals(2, overview.uniqueTracks)
        assertEquals(500_000L, overview.listenedDurationMs)
        assertEquals(listOf(1L, 2L), overview.topTracks.map { it.track.id })
        assertEquals(2, overview.topTracks.first().plays)
        assertEquals(3, overview.topAlbums.first().plays)
        assertEquals(3, overview.topArtists.first().plays)
        assertEquals(3, overview.eventCount)
        assertEquals(200_000L, overview.hourlyDurationMs[11])
        assertEquals(200_000L, overview.hourlyDurationMs[12])
        assertEquals(100_000L, overview.hourlyDurationMs[9])
        assertEquals(0L, overview.hourlyDurationMs[2])
        assertEquals(7, overview.dailyBuckets.size)
        assertEquals(2, overview.dailyBuckets.last().plays)
        assertEquals(1, overview.dailyBuckets[4].plays)
        assertEquals(listOf(1L, 2L), overview.recentPlays.map { it.track.id })
    }

    @Test
    fun `最近 30 天包含 10 天前的事件`() {
        val tracks = listOf(track(1, "A"), track(2, "B"), track(3, "C"))
        val events = listOf(
            event(1, 1),
            event(1, 48),
            event(2, 3, 100_000L),
            event(3, 240, 300_000L),
        )
        val overview = PlayStatsAnalytics.compute(tracks, emptyMap(), events, StatsRange.MONTH, now, utc)
        assertEquals(4, overview.totalPlays)
        assertEquals(3, overview.uniqueTracks)
        assertEquals(800_000L, overview.listenedDurationMs)
        assertEquals(30, overview.dailyBuckets.size)
    }

    @Test
    fun `旧数据没有播放事件时仍显示榜单但不显示趋势`() {
        val tracks = listOf(track(1, "A"), track(2, "B"))
        val stats = mapOf(1L to PlayStat(3, 1000L), 2L to PlayStat(1, 2000L))

        val overview = PlayStatsAnalytics.compute(tracks, stats, emptyList(), StatsRange.ALL, now, utc)

        assertFalse(overview.isEmpty)
        assertEquals(4, overview.totalPlays)
        assertEquals(0, overview.eventCount)
        assertTrue(overview.hourlyPlays.all { it == 0 })
        assertTrue(overview.hourlyDurationMs.all { it == 0L })
        assertTrue(overview.dailyBuckets.all { it.plays == 0 })
        assertEquals(2, overview.recentPlays.size)

        val week = PlayStatsAnalytics.compute(tracks, stats, emptyList(), StatsRange.WEEK, now, utc)
        assertTrue(week.isEmpty)
    }

    @Test
    fun `完全没有数据时为空`() {
        val overview = PlayStatsAnalytics.compute(
            tracks = emptyList(),
            stats = emptyMap(),
            events = emptyList(),
            range = StatsRange.ALL,
            now = now,
            zone = utc,
        )
        assertTrue(overview.isEmpty)
        assertTrue(overview.topTracks.isEmpty())
        assertTrue(overview.recentPlays.isEmpty())
    }
}
