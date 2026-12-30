package com.melody.player

import androidx.media3.common.Player
import com.melody.player.playback.QueueItem
import com.melody.player.ui.components.MINI_SWIPE_FLING_DP_PER_SEC
import com.melody.player.ui.components.MINI_SWIPE_PENDING_TIMEOUT_MS
import com.melody.player.ui.components.MINI_SWIPE_REBOUND_MS
import com.melody.player.ui.components.MINI_SWIPE_SETTLE_MS
import com.melody.player.ui.components.MINI_SWIPE_THRESHOLD_DP
import com.melody.player.ui.components.miniSwipeAction
import com.melody.player.ui.components.miniSwipeCurrentIndex
import com.melody.player.ui.components.miniSwipeNeighbors
import com.melody.player.ui.components.miniSwipeNeighborsAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 迷你播放器左右滑动切歌的纯逻辑测试（不需要设备）：
 * 方向判定（阈值 + 甩动速度 + 边界）、三页轮播的相邻页选择与 wrap 规则、动画时长常量。
 */
class MiniPlayerSwipeTest {

    private val threshold = 100f
    private val fling = 1000f

    private fun action(
        offset: Float = 0f,
        velocity: Float = 0f,
        hasNext: Boolean = true,
        hasPrevious: Boolean = true,
    ) = miniSwipeAction(offset, velocity, threshold, fling, hasNext, hasPrevious)

    /** 造一条队列：下标 [currentIndex] 的项标 isCurrent（传 -1 表示没有任何一项被标为当前）。 */
    private fun queue(currentIndex: Int, size: Int = 3): List<QueueItem> =
        List(size) { i ->
            QueueItem(
                index = i,
                trackId = 100L + i,
                title = "曲目 $i",
                artist = "歌手",
                albumId = 10L + i,
                isCurrent = i == currentIndex,
            )
        }

    // ------------------------------------------------------------------ 方向判定

    @Test
    fun `向左拖过阈值是下一曲`() {
        assertEquals(1, action(offset = -101f))
    }

    @Test
    fun `向右拖过阈值是上一曲`() {
        assertEquals(-1, action(offset = 101f))
    }

    @Test
    fun `位移不够且速度不够时回弹`() {
        assertEquals(0, action(offset = -40f, velocity = -300f))
        assertEquals(0, action(offset = 40f, velocity = 300f))
    }

    @Test
    fun `位移不够但快速左甩也切下一曲`() {
        assertEquals(1, action(offset = -10f, velocity = -1001f))
    }

    @Test
    fun `位移不够但快速右甩也切上一曲`() {
        assertEquals(-1, action(offset = 10f, velocity = 1001f))
    }

    @Test
    fun `没有下一曲时向左滑不回切到不存在的歌`() {
        assertEquals(0, action(offset = -300f, hasNext = false))
        assertEquals(0, action(velocity = -5000f, hasNext = false))
    }

    @Test
    fun `没有下一曲时向右滑仍可上一曲`() {
        assertEquals(-1, action(offset = 300f, hasNext = false))
    }

    @Test
    fun `没有上一曲时向右滑不回切到不存在的歌`() {
        assertEquals(0, action(offset = 300f, hasPrevious = false))
        assertEquals(0, action(velocity = 5000f, hasPrevious = false))
    }

    @Test
    fun `没有上一曲时向左滑仍可下一曲`() {
        assertEquals(1, action(offset = -300f, hasPrevious = false))
        assertEquals(1, action(velocity = -5000f, hasPrevious = false))
    }

    @Test
    fun `刚过阈值和刚过甩动速度的边界`() {
        assertEquals(0, action(offset = -99f, velocity = -999f))
        assertEquals(1, action(offset = -100f, velocity = 0f))
        assertEquals(-1, action(offset = 100f, velocity = 0f))
        assertEquals(1, action(offset = 0f, velocity = -1000f))
        assertEquals(-1, action(offset = 0f, velocity = 1000f))
    }

    @Test
    fun `不传 hasPrevious 时保持旧签名兼容`() {
        // 旧调用方只有 5 个参数：默认允许上一曲
        assertEquals(-1, miniSwipeAction(300f, 0f, threshold, fling, true))
        assertEquals(0, miniSwipeAction(-300f, 0f, threshold, fling, false))
    }

    @Test
    fun `方向阈值沿用 56dp 和 800dp每秒`() {
        assertEquals(56f, MINI_SWIPE_THRESHOLD_DP, 0f)
        assertEquals(800f, MINI_SWIPE_FLING_DP_PER_SEC, 0f)
    }

    @Test
    fun `松手动画时长在验收区间内`() {
        assertTrue("吸附动画 $MINI_SWIPE_SETTLE_MS ms 应在 200–240ms", MINI_SWIPE_SETTLE_MS in 200..240)
        assertTrue("回弹动画 $MINI_SWIPE_REBOUND_MS ms 应在 180–220ms", MINI_SWIPE_REBOUND_MS in 180..220)
        assertEquals(700L, MINI_SWIPE_PENDING_TIMEOUT_MS)
    }

    // ------------------------------------------------------------------ 相邻页选择

    @Test
    fun `当前下标由 isCurrent 定位`() {
        assertEquals(0, miniSwipeCurrentIndex(queue(currentIndex = 0)))
        assertEquals(1, miniSwipeCurrentIndex(queue(currentIndex = 1)))
        assertEquals(2, miniSwipeCurrentIndex(queue(currentIndex = 2)))
    }

    @Test
    fun `没有 isCurrent 时回退到 trackId 匹配`() {
        assertEquals(1, miniSwipeCurrentIndex(queue(currentIndex = -1), currentTrackId = 101L))
        // trackId 也对不上，或队列为空：安全返回 -1
        assertEquals(-1, miniSwipeCurrentIndex(queue(currentIndex = -1), currentTrackId = 999L))
        assertEquals(-1, miniSwipeCurrentIndex(emptyList(), currentTrackId = 101L))
        assertEquals(-1, miniSwipeCurrentIndex(emptyList()))
    }

    @Test
    fun `中间的当前曲上一首和下一首是相邻项`() {
        val n = miniSwipeNeighborsAt(1, 3, hasNext = true, repeatMode = Player.REPEAT_MODE_OFF)
        assertEquals(1, n.currentIndex)
        assertEquals(0, n.previousIndex)
        assertEquals(2, n.nextIndex)
    }

    @Test
    fun `不在队尾时即使 hasNext 为 false 也仍可滑到下一项`() {
        // hasNext 只决定「队尾能不能绕回队首」，不改变中间项后面还有下一首这一事实
        val n = miniSwipeNeighborsAt(1, 3, hasNext = false, repeatMode = Player.REPEAT_MODE_OFF)
        assertEquals(2, n.nextIndex)
        assertEquals(0, n.previousIndex)
    }

    @Test
    fun `队尾只有 hasNext 为 true 时才绕回队首`() {
        val wrap = miniSwipeNeighborsAt(2, 3, hasNext = true, repeatMode = Player.REPEAT_MODE_OFF)
        assertEquals(0, wrap.nextIndex)
        assertEquals(1, wrap.previousIndex)

        val noWrap = miniSwipeNeighborsAt(2, 3, hasNext = false, repeatMode = Player.REPEAT_MODE_OFF)
        assertNull(noWrap.nextIndex)
        assertEquals(1, noWrap.previousIndex)

        // 队尾绕回只看 hasNext，不因为 repeatMode 是 ALL 就强行绕回
        val noWrapRepeatAll = miniSwipeNeighborsAt(2, 3, hasNext = false, repeatMode = Player.REPEAT_MODE_ALL)
        assertNull(noWrapRepeatAll.nextIndex)
    }

    @Test
    fun `队首只有重复全部时才绕回队尾`() {
        val off = miniSwipeNeighborsAt(0, 3, hasNext = true, repeatMode = Player.REPEAT_MODE_OFF)
        assertNull(off.previousIndex)
        assertEquals(1, off.nextIndex)

        val one = miniSwipeNeighborsAt(0, 3, hasNext = true, repeatMode = Player.REPEAT_MODE_ONE)
        assertNull(one.previousIndex)

        val all = miniSwipeNeighborsAt(0, 3, hasNext = true, repeatMode = Player.REPEAT_MODE_ALL)
        assertEquals(2, all.previousIndex)
        assertEquals(1, all.nextIndex)
    }

    @Test
    fun `只有一首歌时不会绕回自己`() {
        val single = miniSwipeNeighborsAt(0, 1, hasNext = true, repeatMode = Player.REPEAT_MODE_ALL)
        assertEquals(0, single.currentIndex)
        assertNull(single.previousIndex)
        assertNull(single.nextIndex)
    }

    @Test
    fun `当前下标非法或队列为空时安全回退为没有相邻页`() {
        for (invalid in listOf(-1, 3, 99)) {
            val n = miniSwipeNeighborsAt(invalid, 3, hasNext = true, repeatMode = Player.REPEAT_MODE_ALL)
            assertEquals(-1, n.currentIndex)
            assertNull(n.previousIndex)
            assertNull(n.nextIndex)
        }
        // 空队列（queueSize = 0）时 index 0 也非法
        val empty = miniSwipeNeighborsAt(0, 0, hasNext = true, repeatMode = Player.REPEAT_MODE_ALL)
        assertEquals(-1, empty.currentIndex)
        assertNull(empty.previousIndex)
        assertNull(empty.nextIndex)
    }

    @Test
    fun `从播放队列直接算相邻项`() {
        val middle = miniSwipeNeighbors(
            queue = queue(currentIndex = 1),
            hasNext = true,
            repeatMode = Player.REPEAT_MODE_OFF,
        )
        assertEquals(1, middle.currentIndex)
        assertEquals(0, middle.previousIndex)
        assertEquals(2, middle.nextIndex)

        // 队列里没有 isCurrent 时用当前曲 trackId 定位
        val fallback = miniSwipeNeighbors(
            queue = queue(currentIndex = -1),
            hasNext = false,
            repeatMode = Player.REPEAT_MODE_OFF,
            currentTrackId = 102L,
        )
        assertEquals(2, fallback.currentIndex)
        assertEquals(1, fallback.previousIndex)
        assertNull(fallback.nextIndex)

        // 找不到当前曲：没有相邻页，但也不能崩
        val missing = miniSwipeNeighbors(
            queue = queue(currentIndex = -1),
            hasNext = true,
            repeatMode = Player.REPEAT_MODE_ALL,
            currentTrackId = 999L,
        )
        assertEquals(-1, missing.currentIndex)
        assertNull(missing.previousIndex)
        assertNull(missing.nextIndex)
    }

    @Test
    fun `空队列和单曲队列从播放队列计算也安全`() {
        val empty = miniSwipeNeighbors(
            queue = emptyList(),
            hasNext = true,
            repeatMode = Player.REPEAT_MODE_ALL,
        )
        assertEquals(-1, empty.currentIndex)
        assertNull(empty.previousIndex)
        assertNull(empty.nextIndex)

        val single = miniSwipeNeighbors(
            queue = queue(currentIndex = 0, size = 1),
            hasNext = true,
            repeatMode = Player.REPEAT_MODE_ALL,
        )
        assertEquals(0, single.currentIndex)
        assertNull(single.previousIndex)
        assertNull(single.nextIndex)
    }
}
