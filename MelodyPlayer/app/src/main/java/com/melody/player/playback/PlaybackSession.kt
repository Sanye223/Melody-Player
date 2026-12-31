package com.melody.player.playback

import com.melody.player.data.model.Track
import org.json.JSONArray
import org.json.JSONObject

/** 播放会话的存储格式版本；只有格式发生不兼容变更时才 +1。 */
const val PLAYBACK_SESSION_VERSION = 1

/**
 * 「上次播放续播」的会话快照（纯 JVM 数据，不依赖 Android / Media3）。
 *
 * 字段语义与 [PlayerManager] 的队列模型一一对应：
 * - [trackIds]：基准队列（未随机时的原始顺序）的曲目 id，按顺序保存、**允许重复**
 *   （同一首歌可以在队列里出现多次）；会话里的曲目之后可能被从媒体库删除，恢复时再按曲库过滤。
 * - [shuffleOrder]：随机播放开启时「实际播放顺序」对基准队列下标的排列：元素是 [trackIds] 的
 *   下标，`0 until trackIds.size` 每项恰好出现一次；随机关闭时为空列表。
 * - [shuffleEnabled]：随机播放开关。
 * - [currentBaseIndex]：当前曲在基准队列 [trackIds] 里的下标（**不是**随机顺序里的可见下标）。
 * - [positionMs]：当前曲的播放进度（毫秒，>= 0）。
 * - [repeatMode]：Media3 的循环模式取值：0 = OFF、1 = ONE、2 = ALL（清洗时夹到 0..2）。
 */
data class PlaybackSession(
    val trackIds: List<Long>,
    val shuffleOrder: List<Int>,
    val shuffleEnabled: Boolean,
    val currentBaseIndex: Int,
    val positionMs: Long,
    val repeatMode: Int,
)

/**
 * 会话按当前曲库解析后的可恢复播放状态。
 *
 * - [baseTracks]：解析后的基准队列（保持快照里的顺序与重复；已不在曲库里的曲目被丢掉）；
 * - [shuffleOrder]：重映射到新 [baseTracks] 下标的随机排列（随机关闭或旧数据异常时为空）；
 * - [shuffleEnabled]：随机是否仍然开启（旧随机数据异常时回退为关闭、按 base 顺序播放）；
 * - [currentVisibleIndex]：当前曲在「可见播放顺序」（随机开启时是 [shuffleOrder]，否则是
 *   [baseTracks]）里的下标，可直接传给 `setMediaItems(items, currentVisibleIndex, positionMs)`；
 * - [positionMs]：已夹到当前曲时长的进度（时长 > 0 时落在 0..durationMs，否则只保证 >= 0）；
 * - [repeatMode]：夹到 0..2 的 Media3 循环模式。
 */
data class RestoredPlayback(
    val baseTracks: List<Track>,
    val shuffleOrder: List<Int>,
    val shuffleEnabled: Boolean,
    val currentVisibleIndex: Int,
    val positionMs: Long,
    val repeatMode: Int,
)

/**
 * 把会话编码成 JSON 字符串（UTF-8 文本）。
 *
 * 字段名：`version` / `trackIds` / `shuffleOrder` / `shuffleEnabled` / `currentBaseIndex` /
 * `positionMs` / `repeatMode`。编码如实写出传入的字段；清洗（越界夹取、随机数据一致性）
 * 统一在 [decodePlaybackSession] 里完成。
 */
fun encodePlaybackSession(session: PlaybackSession): String {
    val root = JSONObject()
    root.put("version", PLAYBACK_SESSION_VERSION)
    root.put("trackIds", JSONArray(session.trackIds))
    root.put("shuffleOrder", JSONArray(session.shuffleOrder))
    root.put("shuffleEnabled", session.shuffleEnabled)
    root.put("currentBaseIndex", session.currentBaseIndex)
    root.put("positionMs", session.positionMs)
    root.put("repeatMode", session.repeatMode)
    return root.toString()
}

/**
 * 解码并清洗会话；任何非法 / 空 / null / 版本不支持的数据都返回 null，绝不抛异常。
 *
 * 清洗规则：
 * - `trackIds` 必须是非空的正整数数组（允许重复），否则视为非法数据返回 null；
 * - `positionMs` 夹到 >= 0；
 * - `repeatMode` 夹到 0..2；
 * - `currentBaseIndex` 夹到 `0 until trackIds.size`；
 * - 随机一致性：`shuffleEnabled == false` 时丢弃 `shuffleOrder`；`shuffleEnabled == true` 时
 *   `shuffleOrder` 必须是 `0 until trackIds.size` 的完整排列（不重复、不遗漏），否则关闭随机并丢弃顺序。
 */
fun decodePlaybackSession(raw: String?): PlaybackSession? {
    if (raw.isNullOrBlank()) return null
    return try {
        val root = JSONObject(raw)
        if (root.optInt("version", 0) != PLAYBACK_SESSION_VERSION) return null
        val trackIds = readTrackIds(root.optJSONArray("trackIds")) ?: return null
        val rawOrder = readShuffleOrder(root.optJSONArray("shuffleOrder"))
        val keepShuffle = root.optBoolean("shuffleEnabled", false) &&
            rawOrder != null && isShufflePermutation(rawOrder, trackIds.size)
        PlaybackSession(
            trackIds = trackIds,
            shuffleOrder = if (keepShuffle) rawOrder!! else emptyList(),
            shuffleEnabled = keepShuffle,
            currentBaseIndex = root.optInt("currentBaseIndex", 0)
                .coerceIn(0, trackIds.lastIndex),
            positionMs = root.optLong("positionMs", 0L).coerceAtLeast(0L),
            repeatMode = root.optInt("repeatMode", 0).coerceIn(0, 2),
        )
    } catch (_: Exception) {
        null
    }
}

/**
 * 把会话按当前曲库解析成可恢复的播放状态；没有任何可用曲目时返回 null。
 *
 * 解析规则：
 * - 按 `trackId` 在 [libraryTracks] 里查找曲目，保持会话里的 base 顺序与重复；已不存在的曲目丢掉；
 * - 基准队列的旧下标与新下标建立一一映射（旧顺序 = 新顺序，只是删掉了缺失项）；
 * - 随机顺序重映射：旧顺序里缺失曲目的项被删掉，剩余项映射到新 base 下标；
 *   若旧随机数据本身不是旧 base 的完整排列、或重映射后不再构成新 base 的完整排列，
 *   则关闭随机并回退到 base 顺序（`shuffleEnabled = false`、`shuffleOrder` 为空）；
 * - 当前曲仍在时保持；当前曲被删（或下标非法）时回退到 base 顺序中其后第一首可用曲，
 *   其后没有可用曲则取最后一首可用曲；
 * - [RestoredPlayback.currentVisibleIndex] 随机开启时取当前曲在重映射后的随机排列里的位置，
 *   否则取当前曲的新 base 下标，并夹到合法范围；
 * - [RestoredPlayback.positionMs] 夹到当前曲时长：时长 > 0 时 `0..durationMs`，否则只保证 >= 0；
 * - [RestoredPlayback.repeatMode] 再次夹到 0..2。
 */
fun restorePlaybackSession(
    session: PlaybackSession,
    libraryTracks: List<Track>,
): RestoredPlayback? {
    if (session.trackIds.isEmpty()) return null

    // 曲库按 id 建索引；曲库若意外出现重复 id，取第一次出现的那首。
    val libraryById = HashMap<Long, Track>(libraryTracks.size)
    for (track in libraryTracks) {
        if (track.id > 0L) libraryById.putIfAbsent(track.id, track)
    }

    // 旧 base 下标 -> 新 base 下标；base 顺序与重复保持不变，只删掉解析不到曲库的项。
    val oldToNew = HashMap<Int, Int>(session.trackIds.size)
    val baseTracks = ArrayList<Track>(session.trackIds.size)
    session.trackIds.forEachIndexed { oldIndex, trackId ->
        val track = libraryById[trackId] ?: return@forEachIndexed
        oldToNew[oldIndex] = baseTracks.size
        baseTracks.add(track)
    }
    if (baseTracks.isEmpty()) return null

    // 当前曲：仍在则保持；被删（或下标非法）则回退到 base 顺序里其后第一首可用曲，否则最后一首。
    val oldCurrent = session.currentBaseIndex
    val newCurrentBase = if (oldToNew.containsKey(oldCurrent)) {
        oldToNew.getValue(oldCurrent)
    } else {
        val nextOld = oldToNew.keys.filter { it > oldCurrent }.minOrNull()
        if (nextOld != null) oldToNew.getValue(nextOld) else baseTracks.lastIndex
    }

    // 随机顺序：只有旧顺序是旧 base 的完整排列、且重映射后仍是新 base 的完整排列时才保留。
    val remappedOrder = if (session.shuffleEnabled) {
        session.shuffleOrder
            .takeIf { isShufflePermutation(it, session.trackIds.size) }
            ?.mapNotNull { oldToNew[it] }
            ?.takeIf { isShufflePermutation(it, baseTracks.size) }
    } else {
        null
    }
    val shuffleEnabled = remappedOrder != null
    val shuffleOrder = remappedOrder ?: emptyList()

    val currentVisibleIndex = if (shuffleEnabled) {
        shuffleOrder.indexOf(newCurrentBase).coerceIn(0, shuffleOrder.lastIndex)
    } else {
        newCurrentBase.coerceIn(0, baseTracks.lastIndex)
    }

    var positionMs = session.positionMs.coerceAtLeast(0L)
    val durationMs = baseTracks[newCurrentBase].durationMs
    if (durationMs > 0L) {
        positionMs = positionMs.coerceIn(0L, durationMs)
    }

    return RestoredPlayback(
        baseTracks = baseTracks,
        shuffleOrder = shuffleOrder,
        shuffleEnabled = shuffleEnabled,
        currentVisibleIndex = currentVisibleIndex,
        positionMs = positionMs,
        repeatMode = session.repeatMode.coerceIn(0, 2),
    )
}

/** 解析 `trackIds`：必须是非空数组，每个元素都是正整数（Long），允许重复；否则返回 null。 */
private fun readTrackIds(array: JSONArray?): List<Long>? {
    if (array == null || array.length() == 0) return null
    val ids = ArrayList<Long>(array.length())
    for (index in 0 until array.length()) {
        val value = array.opt(index) as? Number ?: return null
        val id = value.toLong()
        if (id <= 0L || value.toDouble() != id.toDouble()) return null
        ids.add(id)
    }
    return ids
}

/** 解析 `shuffleOrder`：缺失/null 视为空；元素必须都是整数，否则视为随机数据异常（返回 null）。 */
private fun readShuffleOrder(array: JSONArray?): List<Int>? {
    if (array == null) return emptyList()
    val order = ArrayList<Int>(array.length())
    for (index in 0 until array.length()) {
        val value = array.opt(index) as? Number ?: return null
        val asLong = value.toLong()
        if (asLong < Int.MIN_VALUE || asLong > Int.MAX_VALUE) return null
        if (value.toDouble() != asLong.toDouble()) return null
        order.add(asLong.toInt())
    }
    return order
}

/** [order] 是否是 `0 until baseSize` 的完整排列（长度相等、每项合法且不重复）。 */
private fun isShufflePermutation(order: List<Int>, baseSize: Int): Boolean {
    if (baseSize <= 0 || order.size != baseSize) return false
    val seen = BooleanArray(baseSize)
    for (index in order) {
        if (index !in 0 until baseSize || seen[index]) return false
        seen[index] = true
    }
    return true
}
