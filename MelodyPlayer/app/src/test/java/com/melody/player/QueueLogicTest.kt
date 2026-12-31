package com.melody.player

import com.melody.player.playback.insertIntoShuffleOrder
import com.melody.player.playback.insertedItem
import com.melody.player.playback.movedItem
import com.melody.player.playback.removeFromShuffleOrder
import com.melody.player.playback.removedItemAt
import com.melody.player.playback.shuffleStartIndex
import com.melody.player.playback.shuffledOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 播放队列的纯逻辑测试：随机顺序、移动、插入、移除，以及随机模式下的排列同步。
 * 覆盖 PlayerManager 维护队列时用到的下标换算，不依赖 Android / Media3。
 */
class QueueLogicTest {

    // ---------------------------------------------------------------- 随机顺序

    @Test
    fun `随机顺序是完整排列且当前曲固定在最前`() {
        val order = shuffledOrder(size = 10, currentBaseIndex = 4, random = Random(42))
        assertEquals(10, order.size)
        assertEquals(4, order.first())
        assertEquals((0 until 10).toSet(), order.toSet())
        // 一轮内每首歌恰好出现一次
        assertEquals(10, order.toSet().size)
    }

    @Test
    fun `多次抽样下随机顺序都不重复且保留当前曲`() {
        val size = 12
        val current = 7
        repeat(100) { seed ->
            val order = shuffledOrder(size, current, Random(seed))
            assertEquals(current, order.first())
            assertEquals(size, order.size)
            assertEquals(size, order.toSet().size)
            assertEquals((0 until size).toSet(), order.toSet())
        }
    }

    @Test
    fun `随机顺序不是简单原序`() {
        val orders = (0 until 20).map { shuffledOrder(10, 0, Random(it)) }
        // 不要求某一次的具体结果，只要求随机化确实发生（20 次全为原序的概率可忽略）
        assertTrue(orders.any { it != (0 until 10).toList() })
    }

    @Test
    fun `随机顺序的边界情况`() {
        assertTrue(shuffledOrder(0, 0, Random(1)).isEmpty())
        assertTrue(shuffledOrder(-3, 0, Random(1)).isEmpty())
        assertEquals(listOf(0), shuffledOrder(1, 0, Random(1)))

        // 当前下标越界：退化为对全部下标随机排列，仍然不重不漏
        val fallback = shuffledOrder(5, 99, Random(3))
        assertEquals((0 until 5).toSet(), fallback.toSet())
        assertEquals(5, fallback.size)

        val negative = shuffledOrder(5, -1, Random(3))
        assertEquals((0 until 5).toSet(), negative.toSet())
        assertEquals(5, negative.size)
    }

    @Test
    fun `随机播放起始下标每次随机挑一首`() {
        assertEquals(0, shuffleStartIndex(0, Random(1)))
        assertEquals(0, shuffleStartIndex(-2, Random(1)))
        assertEquals(0, shuffleStartIndex(1, Random(1)))
        val starts = (0 until 60).map { shuffleStartIndex(7, Random(it)) }
        assertTrue(starts.all { it in 0 until 7 })
        // 第一首不应该永远是第一首歌
        assertTrue(starts.any { it != 0 })
        assertEquals((0 until 7).toSet(), starts.toSet())
    }

    // ---------------------------------------------------------------- 移动

    @Test
    fun `移动队列项到新位置`() {
        val list = listOf("A", "B", "C", "D")
        assertEquals(listOf("B", "C", "A", "D"), list.movedItem(0, 2))
        assertEquals(listOf("D", "A", "B", "C"), list.movedItem(3, 0))
        assertEquals(listOf("A", "C", "D", "B"), list.movedItem(1, 3))
        // 原列表不被修改
        assertEquals(listOf("A", "B", "C", "D"), list)
    }

    @Test
    fun `原地移动或非法下标时列表不变`() {
        val list = listOf("A", "B", "C")
        assertEquals(list, list.movedItem(1, 1))
        assertEquals(list, list.movedItem(-1, 0))
        assertEquals(list, list.movedItem(3, 0))
        assertEquals(list, list.movedItem(0, 0))
    }

    @Test
    fun `移动目标下标越界时夹到两端`() {
        val list = listOf("A", "B", "C", "D")
        assertEquals(listOf("B", "C", "D", "A"), list.movedItem(0, 99))
        assertEquals(listOf("D", "A", "B", "C"), list.movedItem(3, -99))
    }

    @Test
    fun `移动操作基于新下标且可连续执行`() {
        // 模拟拖动跨多行：0→2 再 2→3（该项最终移动到第 3 位）
        val moved = listOf("A", "B", "C", "D").movedItem(0, 2).movedItem(2, 3)
        assertEquals(listOf("B", "C", "D", "A"), moved)
    }

    // ---------------------------------------------------------------- 插入

    @Test
    fun `在指定位置插入曲目`() {
        val list = listOf("A", "B", "C")
        assertEquals(listOf("X", "A", "B", "C"), list.insertedItem(0, "X"))
        assertEquals(listOf("A", "X", "B", "C"), list.insertedItem(1, "X"))
        assertEquals(listOf("A", "B", "X", "C"), list.insertedItem(2, "X"))
        assertEquals(listOf("A", "B", "C", "X"), list.insertedItem(3, "X"))
    }

    @Test
    fun `插入下标越界时夹到队首或队尾`() {
        val list = listOf("A", "B")
        assertEquals(listOf("X", "A", "B"), list.insertedItem(-5, "X"))
        assertEquals(listOf("A", "B", "X"), list.insertedItem(99, "X"))
        assertEquals(listOf("X"), emptyList<String>().insertedItem(10, "X"))
    }

    // ---------------------------------------------------------------- 移除

    @Test
    fun `移除指定位置的曲目`() {
        val list = listOf("A", "B", "C")
        assertEquals(listOf("B", "C"), list.removedItemAt(0))
        assertEquals(listOf("A", "C"), list.removedItemAt(1))
        assertEquals(listOf("A", "B"), list.removedItemAt(2))
    }

    @Test
    fun `移除非法下标时列表不变`() {
        val list = listOf("A", "B")
        assertEquals(list, list.removedItemAt(-1))
        assertEquals(list, list.removedItemAt(2))
        assertEquals(list, list.removedItemAt(99))
        assertEquals(emptyList<String>(), emptyList<String>().removedItemAt(0))
    }

    // ---------------------------------------------------------------- 随机排列的同步

    @Test
    fun `随机模式下移除曲目同步收缩基准队列与排列`() {
        // 基准：a b c d e；一轮随机：c a e b d；移掉可见第 1 位（a，基准下标 0）
        val base = listOf("a", "b", "c", "d", "e")
        val order = listOf(2, 0, 4, 1, 3)
        val removedVisible = 1
        val baseIndex = order[removedVisible]
        assertEquals(0, baseIndex)

        val baseAfter = base.removedItemAt(baseIndex)
        val orderAfter = removeFromShuffleOrder(order, baseIndex)

        assertEquals(listOf("b", "c", "d", "e"), baseAfter)
        assertEquals(4, orderAfter.size)
        // 排列仍然是新基准下标的完整排列
        assertEquals(baseAfter.indices.toSet(), orderAfter.toSet())
        assertEquals(baseAfter.size, orderAfter.toSet().size)
        // 可见顺序 = 排列映射回基准：c e b d
        assertEquals(listOf("c", "e", "b", "d"), orderAfter.map { baseAfter[it] })
    }

    @Test
    fun `随机模式下随机位置移除都保持排列合法`() {
        val base = (0 until 10).map { "t$it" }
        val order = shuffledOrder(base.size, currentBaseIndex = 3, random = Random(7))
        for (visible in order.indices.reversed()) {
            val baseIndex = order[visible]
            val baseAfter = base.removedItemAt(baseIndex)
            val orderAfter = removeFromShuffleOrder(order, baseIndex)
            assertEquals(baseAfter.size, orderAfter.size)
            assertEquals(baseAfter.indices.toSet(), orderAfter.toSet())
        }
    }

    @Test
    fun `随机模式下在当前曲之后插入下一首`() {
        // 基准：a b c d e；一轮随机：c a e b d；当前曲 a 在可见下标 1（基准下标 0）
        val base = listOf("a", "b", "c", "d", "e")
        val order = listOf(2, 0, 4, 1, 3)
        val currentVisible = 1
        val currentBase = order[currentVisible]
        assertEquals(0, currentBase)

        val basePos = currentBase + 1
        val insertAt = currentVisible + 1
        val baseAfter = base.insertedItem(basePos, "X")
        val orderAfter = insertIntoShuffleOrder(order, basePos, insertAt)

        assertEquals(listOf("a", "X", "b", "c", "d", "e"), baseAfter)
        assertEquals(baseAfter.indices.toSet(), orderAfter.toSet())
        assertEquals(baseAfter.size, orderAfter.size)
        // X 紧跟在当前曲 a 之后，其余曲目原有先后关系不变
        assertEquals(listOf("c", "a", "X", "e", "b", "d"), orderAfter.map { baseAfter[it] })
    }

    @Test
    fun `随机模式下把新曲追加到队尾`() {
        val base = listOf("a", "b", "c")
        val order = listOf(2, 0, 1)
        val baseAfter = base.insertedItem(base.size, "X")
        val orderAfter = insertIntoShuffleOrder(order, base.size, order.size)

        assertEquals(listOf("a", "b", "c", "X"), baseAfter)
        assertEquals(listOf(2, 0, 1, 3), orderAfter)
        assertEquals(listOf("c", "a", "b", "X"), orderAfter.map { baseAfter[it] })
    }

    @Test
    fun `随机模式下插入后再连续插入仍保持合法排列`() {
        var base = (0 until 6).map { "t$it" }
        var order = shuffledOrder(base.size, currentBaseIndex = 2, random = Random(11))
        // 在队首当前曲之后连续插入两首
        repeat(2) { round ->
            val currentBase = order[0]
            val basePos = currentBase + 1
            val insertAt = 1
            base = base.insertedItem(basePos, "new$round")
            order = insertIntoShuffleOrder(order, basePos, insertAt)
            assertEquals(base.indices.toSet(), order.toSet())
            assertEquals(base.size, order.size)
        }
        // 后插入的离当前曲更近
        assertEquals("new1", base[order[1]])
        assertEquals("new0", base[order[2]])
    }

    @Test
    fun `随机模式下移动只重排可见顺序而基准不变`() {
        val base = listOf("a", "b", "c", "d", "e")
        val originalOrder = listOf(2, 0, 4, 1, 3)
        val moved = originalOrder.movedItem(0, 3)

        // 基准顺序没有变化（关闭随机时仍能恢复原顺序）
        assertEquals(listOf("a", "b", "c", "d", "e"), base)
        assertEquals(listOf(0, 4, 1, 2, 3), moved)
        assertEquals(base.indices.toSet(), moved.toSet())
        // 原可见顺序 c a e b d → c 移到第 3 位后：a e b c d
        assertEquals(listOf("a", "e", "b", "c", "d"), moved.map { base[it] })
    }

    @Test
    fun `随机模式下移除曲目后基准下标的边界修正`() {
        // 删除基准下标 4（基准最后一项）：排列中仅移除 4
        assertEquals(listOf(2, 0, 1, 3), removeFromShuffleOrder(listOf(2, 0, 4, 1, 3), 4))
        // 删除基准下标 0：更大的下标整体前移一位
        assertEquals(listOf(1, 3, 0, 2), removeFromShuffleOrder(listOf(2, 0, 4, 1, 3), 0))
        // 空排列 / 非法基准下标：原样返回
        assertEquals(emptyList<Int>(), removeFromShuffleOrder(emptyList(), 0))
        assertEquals(listOf(1, 0), removeFromShuffleOrder(listOf(1, 0), -1))
    }
}
