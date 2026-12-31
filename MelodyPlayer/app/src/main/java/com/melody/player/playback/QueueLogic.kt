package com.melody.player.playback

import kotlin.random.Random

/**
 * 播放队列里的一个条目（给队列界面展示用）。
 *
 * [index] 是它在队列里的**可见下标**，也就是实际播放顺序里的位置；
 * 随机播放开启时，队列顺序本身就是重排后的真实播放顺序（见 [PlayerManager]）。
 */
data class QueueItem(
    val index: Int,
    val trackId: Long,
    val title: String,
    val artist: String,
    val albumId: Long,
    val album: String = "",
    val durationMs: Long = 0L,
    /** 是否为当前曲（播放页/队列里高亮并标「正在播放」）。 */
    val isCurrent: Boolean = false,
)

// ------------------------------------------------------------------ 列表基础操作
// 以下纯函数供 PlayerManager 维护队列使用，也方便 JVM 单元测试（不依赖 Android）。

/**
 * 把 [from] 处的元素移动到 [to]（[to] 是移动完成后的最终下标，与 Media3 的
 * moveMediaItem 语义一致）。[to] 越界时夹到两端；[from] 非法或原地不动时原样返回。
 */
fun <T> List<T>.movedItem(from: Int, to: Int): List<T> {
    if (from !in indices) return this
    val target = to.coerceIn(0, lastIndex)
    if (target == from) return this
    return toMutableList().apply { add(target, removeAt(from)) }
}

/** 在 [index] 处插入 [item]；[index] 越界时夹到 0..size（等价于插到队首/队尾）。 */
fun <T> List<T>.insertedItem(index: Int, item: T): List<T> {
    val at = index.coerceIn(0, size)
    return toMutableList().apply { add(at, item) }
}

/** 移除 [index] 处的元素；下标非法时原样返回。 */
fun <T> List<T>.removedItemAt(index: Int): List<T> {
    if (index !in indices) return this
    return toMutableList().apply { removeAt(index) }
}

// ------------------------------------------------------------------ 随机播放顺序
// 随机播放不依赖 ExoPlayer 内部的 shuffle：客户端看不到它的顺序，队列界面也就没法
// 和实际播放对齐。这里把「一轮随机播放」直接表示成基准队列下标的一个排列。

/**
 * 生成一轮随机播放顺序：元素是 `0 until size` 的一个排列，不重复、不遗漏。
 *
 * 当前曲（基准下标 [currentBaseIndex]）固定排在最前，保证开启随机时当前曲不换、不中断；
 * 其余下标随机打乱，所以从当前曲往后播完一轮之前不会听到重复曲目。
 * [currentBaseIndex] 越界时退化为对全部下标随机排列；[size] 为 0 或负数时返回空列表。
 */
fun shuffledOrder(
    size: Int,
    currentBaseIndex: Int = 0,
    random: Random = Random.Default,
): List<Int> {
    if (size <= 0) return emptyList()
    val current = currentBaseIndex.takeIf { it in 0 until size }
    val rest = (0 until size).filter { it != current }.toMutableList()
    rest.shuffle(random)
    return if (current != null) listOf(current) + rest else rest
}

/**
 * 随机播放按钮的起始曲目下标：每次点击随机挑一首作为第一首。
 * [size] 为 0 或负数时返回 0。
 */
fun shuffleStartIndex(size: Int, random: Random = Random.Default): Int =
    if (size <= 0) 0 else random.nextInt(size)

/**
 * 随机模式下从排列里删掉基准下标 [baseIndex] 对应的曲目：
 * 把它移出排列，并把排在其后的旧下标整体前移一位（因为基准队列里它也已经被删掉了）。
 * [baseIndex] 非法时原样返回。
 */
fun removeFromShuffleOrder(order: List<Int>, baseIndex: Int): List<Int> {
    if (baseIndex < 0) return order
    return order.mapNotNull { idx ->
        when {
            idx == baseIndex -> null
            idx > baseIndex -> idx - 1
            else -> idx
        }
    }
}

/**
 * 随机模式下在基准位置 [baseIndex] 插入一首新曲：
 * 旧下标里 ≥ [baseIndex] 的项整体后移一位，新曲（基准下标 = [baseIndex]）落在可见位置
 * [visibleIndex]（越界时夹到排列两端）。
 *
 * 「下一首播放」传当前曲基准下标 + 1 / 当前可见下标 + 1；「加入播放队列」传
 * `baseIndex = 基准队列长度` / `visibleIndex = 排列长度`，即追加到队尾。
 */
fun insertIntoShuffleOrder(order: List<Int>, baseIndex: Int, visibleIndex: Int): List<Int> {
    val newBase = baseIndex.coerceAtLeast(0)
    val shifted = order.map { if (it >= newBase) it + 1 else it }
    val at = visibleIndex.coerceIn(0, shifted.size)
    return shifted.toMutableList().apply { add(at, newBase) }
}
