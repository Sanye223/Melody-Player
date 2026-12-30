package com.melody.player

import com.melody.player.data.HomeFeed
import com.melody.player.data.PlayEvent
import com.melody.player.data.PlayStat
import com.melody.player.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** For you 首页纯逻辑：新音乐混音池 / 每日推荐 / 最近 7 天摘要。 */
class HomeFeedTest {

    private val hour = 60L * 60L * 1000L
    private val day = 24L * hour

    /** 固定时间戳（UTC 08:00），不依赖真实时钟，也不落在日界线上。 */
    private val now = 1_800_000_000_000L
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun track(
        id: Long,
        artistId: Long = id * 10,
        albumId: Long = id * 100,
        dateAdded: Long = 0L,
        durationMs: Long = 200_000L,
    ) = Track(
        id = id,
        title = "t$id",
        artist = "ar$artistId",
        artistId = artistId,
        album = "al$albumId",
        albumId = albumId,
        durationMs = durationMs,
        trackNumber = 1,
        year = 2020,
        path = "/music/$id.mp3",
        uriString = "content://media/external/audio/media/$id",
        dateAdded = dateAdded,
    )

    // ------------------------------------------------------------------ 新音乐混音池

    @Test
    fun `新音乐混音池只挑未播过或超过 30 天没听的歌`() {
        val tracks = (1L..7L).map { track(it) }
        val stats = mapOf(
            1L to PlayStat(count = 0, lastPlayedAt = 0L),
            2L to PlayStat(count = 1, lastPlayedAt = now - 10 * day),
            3L to PlayStat(count = 2, lastPlayedAt = now - 40 * day),
            4L to PlayStat(count = 1, lastPlayedAt = now - HomeFeed.SUGGESTION_WINDOW_MS),
            5L to PlayStat(count = 9, lastPlayedAt = now - 40 * day),
            6L to PlayStat(count = 1, lastPlayedAt = now - HomeFeed.SUGGESTION_WINDOW_MS + 1L),
            // 7 没有统计记录
        )
        val pool = HomeFeed.suggestionPool(tracks, stats, now)
        assertEquals(listOf(1L, 3L, 4L, 5L, 7L), pool.map { it.id })
    }

    @Test
    fun `洗牌同种子可复现且与输入顺序无关`() {
        val pool = (1L..20L).map { track(it) }
        val first = HomeFeed.shuffledPool(pool, seed = 42L)
        val again = HomeFeed.shuffledPool(pool, seed = 42L)
        val reversed = HomeFeed.shuffledPool(pool.reversed(), seed = 42L)

        assertEquals(first.map { it.id }, again.map { it.id })
        assertEquals(first.map { it.id }, reversed.map { it.id })
        assertEquals((1L..20L).toList(), first.map { it.id }.sorted())
        assertNotEquals((1L..20L).toList(), first.map { it.id })
    }

    @Test
    fun `不同种子通常得到不同顺序`() {
        val pool = (1L..20L).map { track(it) }
        assertNotEquals(
            HomeFeed.shuffledPool(pool, seed = 1L).map { it.id },
            HomeFeed.shuffledPool(pool, seed = 2L).map { it.id },
        )
    }

    // ------------------------------------------------------------------ 每轮 8 首

    @Test
    fun `每轮循环取 8 首且相邻两轮不重叠`() {
        val pool = (1L..20L).map { track(it) }
        val round0 = HomeFeed.suggestionBatch(pool, round = 0).map { it.id }
        val round1 = HomeFeed.suggestionBatch(pool, round = 1).map { it.id }
        val round2 = HomeFeed.suggestionBatch(pool, round = 2).map { it.id }

        assertEquals((1L..8L).toList(), round0)
        assertEquals((9L..16L).toList(), round1)
        assertEquals((17L..20L).toList() + (1L..4L).toList(), round2)
        assertTrue(round0.toSet().intersect(round1.toSet()).isEmpty())
        assertNotEquals(round0, round2)
        // (5 * 8) % 20 == 0 → 第 5 轮回到起点；25 轮同理
        assertEquals(round0, HomeFeed.suggestionBatch(pool, round = 5).map { it.id })
        assertEquals(round0, HomeFeed.suggestionBatch(pool, round = 25).map { it.id })
    }

    @Test
    fun `候选池较小时整池返回`() {
        val ten = (1L..10L).map { track(it) }
        assertEquals((1L..8L).toList(), HomeFeed.suggestionBatch(ten, round = 0).map { it.id })
        assertEquals(
            (9L..10L).toList() + (1L..6L).toList(),
            HomeFeed.suggestionBatch(ten, round = 1).map { it.id },
        )
        assertEquals(
            HomeFeed.suggestionBatch(ten, round = 0).map { it.id },
            HomeFeed.suggestionBatch(ten, round = 5).map { it.id },
        )
        val five = (1L..5L).map { track(it) }
        assertEquals((1L..5L).toList(), HomeFeed.suggestionBatch(five, round = 0).map { it.id })
        assertEquals((1L..5L).toList(), HomeFeed.suggestionBatch(five, round = 7).map { it.id })
    }

    @Test
    fun `空池、非正批大小与负轮次都安全`() {
        val pool = (1L..20L).map { track(it) }
        assertTrue(HomeFeed.suggestionBatch(emptyList(), round = 0).isEmpty())
        assertTrue(HomeFeed.suggestionBatch(pool, round = 0, size = 0).isEmpty())
        assertTrue(HomeFeed.suggestionBatch(pool, round = 0, size = -3).isEmpty())

        val negativeRound = HomeFeed.suggestionBatch(pool, round = -1).map { it.id }
        assertEquals(8, negativeRound.size)
        assertEquals(8, negativeRound.toSet().size)
        // 负轮次按池大小取模：-1 与 19 等价
        assertEquals(HomeFeed.suggestionBatch(pool, round = 19).map { it.id }, negativeRound)
        // 远小于 -pool.size 的轮次也不崩
        val farNegative = HomeFeed.suggestionBatch(pool, round = -101).map { it.id }
        assertEquals(8, farNegative.size)
        assertEquals(8, farNegative.toSet().size)
    }

    // ------------------------------------------------------------------ 每日推荐

    @Test
    fun `每日推荐同一天同一时区结果稳定且与输入顺序无关`() {
        val tracks = (1L..40L).map { track(it) }
        val favorites = setOf(3L, 7L, 11L)
        val stats = mapOf(
            1L to PlayStat(10, now - 40 * day),
            2L to PlayStat(2, now - 9 * day),
            3L to PlayStat(4, now - 60 * day),
        )
        val first = HomeFeed.dailyRecommendations(tracks, stats, favorites, now, utc).map { it.id }
        val second = HomeFeed.dailyRecommendations(tracks, stats, favorites, now, utc).map { it.id }
        val sameDayLater = HomeFeed.dailyRecommendations(tracks, stats, favorites, now + 3 * hour, utc)
            .map { it.id }
        val reversedInput = HomeFeed.dailyRecommendations(tracks.reversed(), stats, favorites, now, utc)
            .map { it.id }

        assertEquals(HomeFeed.DAILY_RECOMMENDATION_SIZE, first.size)
        assertEquals(first, second)
        assertEquals(first, sameDayLater)
        assertEquals(first, reversedInput)
        assertEquals(first.size, first.toSet().size)
        assertTrue(first.all { id -> id in 1L..40L })
    }

    @Test
    fun `每日推荐随本地日期变化`() {
        val tracks = (1L..40L).map { track(it) }
        val today = HomeFeed.dailyRecommendations(tracks, emptyMap(), emptySet(), now, utc)
            .map { it.id }
        val tomorrow = HomeFeed.dailyRecommendations(tracks, emptyMap(), emptySet(), now + day, utc)
            .map { it.id }

        assertEquals(HomeFeed.DAILY_RECOMMENDATION_SIZE, today.size)
        assertEquals(HomeFeed.DAILY_RECOMMENDATION_SIZE, tomorrow.size)
        assertNotEquals(today, tomorrow)
    }

    @Test
    fun `每日推荐排除 24 小时内听过的歌`() {
        val tracks = (1L..10L).map { track(it) }
        val stats = mapOf(
            1L to PlayStat(1, now - 1 * hour),
            2L to PlayStat(1, now - 23 * hour),
        )
        val picks = HomeFeed.dailyRecommendations(tracks, stats, emptySet(), now, utc, limit = 5)

        assertEquals(5, picks.size)
        assertEquals(5, picks.map { it.id }.toSet().size)
        assertTrue(picks.none { it.id == 1L || it.id == 2L })
        assertTrue(picks.all { it.id in 3L..10L })
    }

    @Test
    fun `刚满 24 小时的歌仍可入选而 24 小时内听过的被排除`() {
        val tracks = (1L..10L).map { track(it) }
        val stats = buildMap {
            (1L..7L).forEach { put(it, PlayStat(1, now - day)) } // 恰好 24 小时：仍可入选
            (8L..10L).forEach { put(it, PlayStat(1, now - day + 1L)) } // 24 小时内：排除
        }
        val picks = HomeFeed.dailyRecommendations(tracks, stats, emptySet(), now, utc, limit = 4)

        assertEquals(4, picks.size)
        assertEquals(4, picks.map { it.id }.toSet().size)
        assertTrue(picks.all { it.id in 1L..7L })
    }

    @Test
    fun `24 小时内听过的歌太多导致候选不足时回退到全部曲目`() {
        val tracks = (1L..10L).map { track(it) }
        val stats = (1L..7L).associateWith { PlayStat(1, now - 1 * hour) }
        val picks = HomeFeed.dailyRecommendations(tracks, stats, emptySet(), now, utc, limit = 8)

        // 只剩 3 首「新鲜」候选，不足 8 首 → 回退到全部 10 首，仍返回不重复的 8 首
        assertEquals(8, picks.size)
        assertEquals(8, picks.map { it.id }.toSet().size)
        assertTrue(picks.all { it.id in 1L..10L })
    }

    @Test
    fun `每日推荐的边界输入`() {
        val tracks = (1L..40L).map { track(it) }
        assertTrue(HomeFeed.dailyRecommendations(emptyList(), emptyMap(), emptySet(), now, utc).isEmpty())
        assertTrue(
            HomeFeed.dailyRecommendations(tracks, emptyMap(), emptySet(), now, utc, limit = 0).isEmpty()
        )
        assertTrue(
            HomeFeed.dailyRecommendations(tracks, emptyMap(), emptySet(), now, utc, limit = -5).isEmpty()
        )
        val fiveTracks = (1L..5L).map { track(it) }
        val all = HomeFeed.dailyRecommendations(fiveTracks, emptyMap(), emptySet(), now, utc, limit = 100)
        assertEquals(5, all.size)
        assertEquals((1L..5L).toSet(), all.map { it.id }.toSet())
    }

    @Test
    fun `收藏与常听偏好只影响权重不破坏基本性质`() {
        val tracks = (1L..40L).map { id ->
            track(id, artistId = id % 6, albumId = id % 8, dateAdded = now - 3 * day)
        }
        val favorites = (1L..40L).filter { it % 5 == 0L }.toSet()
        val stats = (1L..40L).associateWith { id ->
            PlayStat(count = (id % 9).toInt(), lastPlayedAt = now - (id + 5) * day)
        }
        val picks = HomeFeed.dailyRecommendations(tracks, stats, favorites, now, utc)

        assertEquals(HomeFeed.DAILY_RECOMMENDATION_SIZE, picks.size)
        assertEquals(picks.size, picks.map { it.id }.toSet().size)
        assertTrue(picks.all { it.id in 1L..40L })
        assertEquals(
            picks.map { it.id },
            HomeFeed.dailyRecommendations(tracks.reversed(), stats, favorites, now, utc).map { it.id },
        )
    }

    // ------------------------------------------------------------------ 最近 7 天摘要

    @Test
    fun `最近 7 天没有播放时摘要为空`() {
        val tracks = listOf(track(1), track(2))
        assertNull(HomeFeed.weeklySummary(tracks, emptyMap(), emptyList(), now, utc))
        // 只有累计次数、没有事件：WEEK 口径没有可统计的数据
        assertNull(
            HomeFeed.weeklySummary(
                tracks,
                mapOf(1L to PlayStat(5, now - day)),
                emptyList(),
                now,
                utc,
            )
        )
        // 事件全部落在 7 天之外
        assertNull(
            HomeFeed.weeklySummary(
                tracks,
                emptyMap(),
                listOf(PlayEvent(1L, now - 8 * day, 200_000L, listenedMs = 60_000L)),
                now,
                utc,
            )
        )
    }

    @Test
    fun `最近 7 天摘要汇总次数时长并给出最常听`() {
        val tracks = listOf(
            track(1, durationMs = 200_000L),
            track(2, durationMs = 100_000L),
        )
        val events = listOf(
            PlayEvent(1L, now - 1 * day, 250_000L, listenedMs = 60_000L),
            PlayEvent(1L, now - 2 * day, 250_000L, listenedMs = 120_000L),
            PlayEvent(2L, now - 3 * day, 100_000L, listenedMs = 0L),
            PlayEvent(2L, now - 8 * day, 100_000L, listenedMs = 999_999L),
        )
        val summary = HomeFeed.weeklySummary(tracks, emptyMap(), events, now, utc)

        assertNotNull(summary)
        summary!!
        assertEquals(3, summary.totalPlays)
        // 60 000 + 120 000 + 用事件 durationMs 兜底的 100 000；7 天外的事件不计入
        assertEquals(280_000L, summary.listenedDurationMs)
        assertEquals(1L, summary.topTrack?.id)
    }
}
