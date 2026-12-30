package com.melody.player.data

import com.melody.player.data.model.Track
import java.util.Random
import java.util.TimeZone

/**
 * For you 首页的离线确定性推荐逻辑。
 *
 * 所有计算只依赖曲库、播放统计 / 事件与传入的「当前时间」，不访问网络、不依赖 Android，
 * 可在 JVM 单测里直接覆盖：
 * - 「新音乐混音」：只从未听过或超过 30 天没听的曲目池里取，池足够大时按轮次循环出 8 首；
 * - 「每日推荐」：以本地日序号为随机种子做加权无放回抽样，同一天同一时区结果稳定，
 *   优先收藏、常听艺术家 / 专辑与最近添加的曲目，并排除 24 小时内听过的（候选不足时回退）；
 * - 「最近 7 天」摘要：复用收听统计的 WEEK 口径，给首页卡片提供次数、时长与最常听的歌。
 */
data class WeeklyListeningSummary(
    val totalPlays: Int,
    val listenedDurationMs: Long,
    val topTrack: Track?,
)

object HomeFeed {

    /** 超过 30 天没听过的曲目才进入「新音乐混音」候选池。 */
    const val SUGGESTION_WINDOW_MS: Long = 30L * 24L * 60L * 60L * 1000L

    /** 候选池少于该数量时首页不显示「新音乐混音」（对齐上游池 > 9 才展示的门槛）。 */
    const val SUGGESTION_POOL_MIN: Int = 10

    /** 每一轮「新音乐混音」展示的曲目数。 */
    const val SUGGESTION_BATCH_SIZE: Int = 8

    /** 每日推荐默认返回的曲目数。 */
    const val DAILY_RECOMMENDATION_SIZE: Int = 12

    private const val DAY_MS: Long = 24L * 60L * 60L * 1000L
    private const val RECENT_PLAY_WINDOW_MS: Long = DAY_MS
    private const val RECENT_ADDED_WINDOW_MS: Long = 30L * DAY_MS
    private const val RECENT_PLAY_PENALTY_WINDOW_MS: Long = 7L * DAY_MS
    private const val TOP_PREFERENCE_LIMIT: Int = 5

    // 每日推荐权重：基础 1.0 起，按收藏 / 常听 / 最近添加 / 是否听过逐项累加。
    private const val WEIGHT_BASE: Double = 1.0
    private const val WEIGHT_FAVORITE: Double = 3.0
    private const val WEIGHT_TOP_ARTIST: Double = 2.0
    private const val WEIGHT_TOP_ALBUM: Double = 1.5
    private const val WEIGHT_FAVORITE_ARTIST: Double = 2.0
    private const val WEIGHT_FAVORITE_ALBUM: Double = 1.0
    private const val WEIGHT_RECENTLY_ADDED: Double = 1.0
    private const val WEIGHT_NEVER_PLAYED: Double = 0.5
    private const val RECENT_PLAY_PENALTY: Double = 0.5

    /**
     * 「新音乐混音」候选池：从未播放（没有统计或最后播放时间为 0）或最后一次播放不晚于
     * `now - 30 天` 的曲目。只看最后播放时间，不看累计次数。
     */
    fun suggestionPool(tracks: List<Track>, stats: Map<Long, PlayStat>, now: Long): List<Track> {
        val cutoff = now - SUGGESTION_WINDOW_MS
        return tracks.filter { track ->
            val last = stats[track.id]?.lastPlayedAt ?: 0L
            last == 0L || last <= cutoff
        }
    }

    /**
     * 把候选池洗成固定的「混音顺序」：先按 id 升序再以 [seed] 驱动的 Fisher–Yates 洗牌，
     * 因此结果与输入顺序无关，同一个 seed 始终得到同一个顺序。
     */
    fun shuffledPool(pool: List<Track>, seed: Long): List<Track> {
        val random = Random(seed)
        val shuffled = pool.sortedBy { it.id }.toMutableList()
        for (i in shuffled.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = shuffled[i]
            shuffled[i] = shuffled[j]
            shuffled[j] = tmp
        }
        return shuffled
    }

    /**
     * 按 [round] 从已洗牌的池里循环取一批曲目：起点为 `(round * size) % pool.size`，
     * 到达池尾后绕回开头。池不大于一批时直接返回整个池；空池或 [size] <= 0 返回空列表。
     * [round] 为负也安全（按池大小取模）。
     */
    fun suggestionBatch(
        shuffledPool: List<Track>,
        round: Int,
        size: Int = SUGGESTION_BATCH_SIZE,
    ): List<Track> {
        if (shuffledPool.isEmpty() || size <= 0) return emptyList()
        val n = shuffledPool.size
        if (n <= size) return shuffledPool.take(size)
        val r = ((round % n) + n) % n
        val start = ((r.toLong() * size) % n).toInt()
        return List(size) { index -> shuffledPool[(start + index) % n] }
    }

    /**
     * 每日推荐：按本地日序号做种子，对候选曲目做加权无放回抽样（Efraimidis–Spirakis），
     * 同一天同一时区、同一份曲库 / 统计 / 收藏下结果完全一致。
     *
     * 候选先排除 24 小时内听过的曲目；若排除后不足 [limit] 首，则回退到全部曲目。
     * 权重：基础 1.0；收藏 +3；常听艺术家（播放次数前 5，按次数降序、id 升序）+2；
     * 常听专辑（同口径）+1.5；收藏所在艺术家 +2；收藏所在专辑 +1；30 天内添加 +1；
     * 从未听过 +0.5；7 天内听过（且未落在 24 小时排除窗口内）再乘 0.5。
     *
     * @param zone 用于计算「本地日」的时区，默认系统时区。
     * @param limit 最多返回的曲目数，<= 0 或曲库为空时返回空列表。
     */
    fun dailyRecommendations(
        tracks: List<Track>,
        stats: Map<Long, PlayStat>,
        favorites: Set<Long>,
        now: Long,
        zone: TimeZone = TimeZone.getDefault(),
        limit: Int = DAILY_RECOMMENDATION_SIZE,
    ): List<Track> {
        if (limit <= 0 || tracks.isEmpty()) return emptyList()
        // 先按 id 升序，后续聚合、候选与随机数消费顺序都与输入顺序无关。
        val sorted = tracks.sortedBy { it.id }

        // 仅用于权重：每个艺术家 / 专辑在这批曲目上的累计播放次数。
        val playsByArtist = sorted.groupBy { it.artistId }
            .mapValues { entry -> entry.value.sumOf { t -> stats[t.id]?.count ?: 0 } }
        val playsByAlbum = sorted.groupBy { it.albumId }
            .mapValues { entry -> entry.value.sumOf { t -> stats[t.id]?.count ?: 0 } }
        val topArtistIds = playsByArtist.entries
            .filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
            .take(TOP_PREFERENCE_LIMIT)
            .map { it.key }
            .toSet()
        val topAlbumIds = playsByAlbum.entries
            .filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
            .take(TOP_PREFERENCE_LIMIT)
            .map { it.key }
            .toSet()

        val favoriteArtistIds = sorted.filter { it.id in favorites }.map { it.artistId }.toSet()
        val favoriteAlbumIds = sorted.filter { it.id in favorites }.map { it.albumId }.toSet()

        // 24 小时内听过的不参与今日抽样；候选不足 limit 时回退到全部曲目。
        val recentCutoff = now - RECENT_PLAY_WINDOW_MS
        val fresh = sorted.filter { (stats[it.id]?.lastPlayedAt ?: 0L) <= recentCutoff }
        val candidates = if (fresh.size >= limit) fresh else sorted

        // 本地日序号（向下取整，避免负时间戳时截断方向不一致）；不使用 java.time（minSdk 24）。
        val dayIndex = Math.floorDiv(now + zone.getOffset(now), DAY_MS)
        val rng = Random(dayIndex * 31L + 0x5EED5EEDL)

        val keyed = candidates.map { track ->
            val stat = stats[track.id]
            val last = stat?.lastPlayedAt ?: 0L
            var weight = WEIGHT_BASE
            if (track.id in favorites) weight += WEIGHT_FAVORITE
            if (track.artistId in topArtistIds) weight += WEIGHT_TOP_ARTIST
            if (track.albumId in topAlbumIds) weight += WEIGHT_TOP_ALBUM
            if (track.artistId in favoriteArtistIds) weight += WEIGHT_FAVORITE_ARTIST
            if (track.albumId in favoriteAlbumIds) weight += WEIGHT_FAVORITE_ALBUM
            if (track.dateAdded > 0L && now - track.dateAdded <= RECENT_ADDED_WINDOW_MS) {
                weight += WEIGHT_RECENTLY_ADDED
            }
            if ((stat?.count ?: 0) == 0) weight += WEIGHT_NEVER_PLAYED
            if (last > 0L && now - last < RECENT_PLAY_PENALTY_WINDOW_MS) {
                weight *= RECENT_PLAY_PENALTY
            }
            // Efraimidis–Spirakis 加权无放回抽样：u^(1/w) 取最大等价于 -ln(u)/w 取最小。
            val u = rng.nextDouble().coerceAtLeast(1e-12)
            track to (-Math.log(u) / weight)
        }
        return keyed
            .sortedBy { it.second }
            .take(limit)
            .map { it.first }
    }

    /**
     * 「最近 7 天」收听摘要：复用 [PlayStatsAnalytics.compute] 的 WEEK 口径
     * （topLimit = 1、recentLimit = 0）。7 天内既没有播放事件也没有累计播放时返回 null。
     */
    fun weeklySummary(
        tracks: List<Track>,
        stats: Map<Long, PlayStat>,
        events: List<PlayEvent>,
        now: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): WeeklyListeningSummary? {
        val overview = PlayStatsAnalytics.compute(
            tracks = tracks,
            stats = stats,
            events = events,
            range = StatsRange.WEEK,
            now = now,
            zone = zone,
            topLimit = 1,
            recentLimit = 0,
        )
        if (overview.totalPlays == 0 && overview.eventCount == 0) return null
        return WeeklyListeningSummary(
            totalPlays = overview.totalPlays,
            listenedDurationMs = overview.listenedDurationMs,
            topTrack = overview.topTracks.firstOrNull()?.track,
        )
    }
}
