package com.melody.player

import com.melody.player.ui.components.LYRIC_ALPHA_FLOOR
import com.melody.player.ui.components.LYRIC_ALPHA_NEAR
import com.melody.player.ui.components.LyricRowSpring
import com.melody.player.ui.components.isLyricFocusJump
import com.melody.player.ui.components.lyricFocusOffsetPx
import com.melody.player.ui.components.lyricBottomPaddingPx
import com.melody.player.ui.components.lyricEndLiftPx
import com.melody.player.ui.components.lyricEstimatedDeltaPx
import com.melody.player.ui.components.LYRIC_JUMP_MAX_OVERSHOOT_PX
import com.melody.player.ui.components.LYRIC_JUMP_OVERSHOOT_RATIO
import com.melody.player.ui.components.lyricJumpDampingRatio
import com.melody.player.ui.components.lyricLineAlpha
import com.melody.player.ui.components.lyricLineBlurDp
import com.melody.player.ui.components.lyricScrollDeltaPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * 歌词焦点动效的纯逻辑测试（不依赖设备）。
 *
 * 弹簧用闭式解，所以可以直接断言任意时刻的位置，不需要跑帧循环；
 * 透明度、模糊、焦点位置、尾部内边距都是纯函数，覆盖边界值即可。
 */
class LyricFocusMotionTest {

    // ---------------------------------------------------------------- 弹簧

    @Test
    fun `spring settles exactly on target`() {
        val spring = LyricRowSpring(start = 120f, initialVelocity = 0f, target = 0f)
        assertEquals(0f, spring.position(4f), 0.01f)
        assertEquals(0f, spring.velocity(4f), 0.01f)
    }

    @Test
    fun `spring keeps position and velocity when retargeted`() {
        val first = LyricRowSpring(start = 100f, initialVelocity = 0f, target = 0f)
        val position = first.position(0.2f)
        val velocity = first.velocity(0.2f)

        val second = LyricRowSpring(start = position, initialVelocity = velocity, target = -100f)
        // 中途改目标不能跳变，否则换行时会出现一帧的闪动
        assertEquals(position, second.position(0f), 0.0001f)
        assertEquals(velocity, second.velocity(0f), 0.001f)
        assertEquals(-100f, second.position(4f), 0.01f)
    }

    @Test
    fun `spring trajectory does not depend on refresh rate`() {
        fun stepAt(rate: Int): Float {
            var position = 100f
            var velocity = -20f
            repeat(rate) {
                val spring = LyricRowSpring(position, velocity, 0f)
                position = spring.position(1f / rate)
                velocity = spring.velocity(1f / rate)
            }
            return position
        }

        val direct = LyricRowSpring(100f, -20f, 0f).position(1f)
        // 60Hz 与 120Hz 屏幕上走过的轨迹必须一致，否则高刷设备的观感会不一样
        assertEquals(direct, stepAt(60), 0.002f)
        assertEquals(direct, stepAt(120), 0.002f)
    }

    @Test
    fun `spring moves toward target monotonically at start`() {
        val spring = LyricRowSpring(start = 80f, initialVelocity = 0f, target = 0f)
        val samples = listOf(0.02f, 0.05f, 0.1f, 0.2f).map { spring.position(it) }
        samples.zipWithNext().forEach { (a, b) -> assertTrue("距离应持续变小", b < a) }
    }

    // ---------------------------------------------------------------- 视觉层级

    @Test
    fun `focused line is fully opaque`() {
        assertEquals(1f, lyricLineAlpha(distance = 0, focused = true), 0f)
        assertEquals(1f, lyricLineAlpha(distance = 3, focused = true), 0f)
    }

    @Test
    fun `alpha decays with distance down to the floor`() {
        assertEquals(LYRIC_ALPHA_NEAR, lyricLineAlpha(distance = 0, focused = false), 0.0001f)
        assertEquals(0.215f, lyricLineAlpha(distance = 1, focused = false), 0.0001f)
        assertEquals(0.19f, lyricLineAlpha(distance = 2, focused = false), 0.0001f)
        assertEquals(0.14f, lyricLineAlpha(distance = 4, focused = false), 0.0001f)
        // 再远也不会淡到看不见
        assertEquals(LYRIC_ALPHA_FLOOR, lyricLineAlpha(distance = 20, focused = false), 0.0001f)
        // 负距离（焦点行上方）按绝对值算
        assertEquals(0.215f, lyricLineAlpha(distance = -1, focused = false), 0.0001f)
    }

    @Test
    fun `blur only applies from two lines away`() {
        assertEquals(0f, lyricLineBlurDp(distance = 0, percent = 40), 0f)
        assertEquals(0f, lyricLineBlurDp(distance = 1, percent = 40), 0f)
        assertEquals(1.6f, lyricLineBlurDp(distance = 2, percent = 40), 0.0001f)
        assertEquals(2.0f, lyricLineBlurDp(distance = 3, percent = 40), 0.0001f)
        assertEquals(2.4f, lyricLineBlurDp(distance = 4, percent = 40), 0.0001f)
        // 关掉模糊时一律为 0，包括负距离
        assertEquals(0f, lyricLineBlurDp(distance = -4, percent = 0), 0f)
    }

    @Test
    fun `blur radius follows the strength setting`() {
        assertEquals(1.2f, lyricLineBlurDp(distance = 2, percent = 30), 0.0001f)
        assertEquals(3.2f, lyricLineBlurDp(distance = 2, percent = 80), 0.0001f)
        // 超过 100% 的输入被夹住，不会算出离谱的半径
        assertEquals(4.0f, lyricLineBlurDp(distance = 2, percent = 250), 0.0001f)
    }

    // ---------------------------------------------------------------- 布局

    @Test
    fun `focus offset is a quarter of the viewport`() {
        assertEquals(240f, lyricFocusOffsetPx(viewportPx = 1000f, minTopPx = 100f), 0.01f)
    }

    @Test
    fun `focus offset never collapses below the minimum padding`() {
        // 矮视口上 24% 只有 72px，仍要留出 100px，否则焦点行贴到页头
        assertEquals(100f, lyricFocusOffsetPx(viewportPx = 300f, minTopPx = 100f), 0.01f)
    }

    @Test
    fun `focus offset ratio is clamped`() {
        assertEquals(0f, lyricFocusOffsetPx(viewportPx = 800f, minTopPx = 0f, ratio = -1f), 0.01f)
        assertEquals(800f, lyricFocusOffsetPx(viewportPx = 800f, minTopPx = 0f, ratio = 3f), 0.01f)
    }

    @Test
    fun `bottom padding only keeps the minimum so the tail never leaves a blank page`() {
        // 大幅上滑到末尾时会滚进尾部内边距。如果这里算成「视口高 - 焦点位 - 行高」，
        // 末尾就会露出大半屏空白，像歌词消失；只保留最小底部留白即可避免。
        assertEquals(56f, lyricBottomPaddingPx(minBottomPx = 56f), 0.01f)
        assertEquals(0f, lyricBottomPaddingPx(minBottomPx = -10f), 0.01f)
    }

    @Test
    fun `tail end lift compensates only when the list cannot scroll further`() {
        // 已到列表底、焦点行还差 284px 没到焦点位：整页视觉上抬 284px
        assertEquals(284f, lyricEndLiftPx(canScrollForward = false, residualPx = 284f), 0.01f)
        // 还能继续往下滚：不提前抬，交给正常滚动对齐
        assertEquals(0f, lyricEndLiftPx(canScrollForward = true, residualPx = 284f), 0.01f)
        // 已经到位或已经在焦点位上方：不抬
        assertEquals(0f, lyricEndLiftPx(canScrollForward = false, residualPx = 0f), 0.01f)
        assertEquals(0f, lyricEndLiftPx(canScrollForward = false, residualPx = -40f), 0.01f)
    }

    @Test
    fun `scroll delta includes the top content padding`() {
        // item.offset 从内容区开始算、不含顶部 contentPadding，焦点位从视口顶部算。
        // 顶部内边距本身已经等于焦点位时，item.offset == 0 就代表已经对齐，不应再滚动。
        assertEquals(
            0f,
            lyricScrollDeltaPx(
                itemOffsetPx = 0,
                topContentPaddingPx = 410f,
                desiredFocusOffsetPx = 410f,
            ),
            0.01f,
        )
        // 焦点行落在下一行（offset = 106）时要继续向上滚 106px。
        // 旧算法会算成 106 - 410 = -304，把焦点行推到约两倍焦点位（视口中部）。
        assertEquals(
            106f,
            lyricScrollDeltaPx(
                itemOffsetPx = 106,
                topContentPaddingPx = 410f,
                desiredFocusOffsetPx = 410f,
            ),
            0.01f,
        )
        assertEquals(
            -24f,
            lyricScrollDeltaPx(
                itemOffsetPx = 0,
                topContentPaddingPx = 100f,
                desiredFocusOffsetPx = 124f,
            ),
            0.01f,
        )
    }

    @Test
    fun `only jumps over more than one line use page spring scrolling`() {
        // 首次定位（previous = -1）不是跳转
        assertFalse(isLyricFocusJump(previousIndex = -1, newIndex = 6))
        // 相邻行上下移动保留正常换行波浪
        assertFalse(isLyricFocusJump(previousIndex = 4, newIndex = 4))
        assertFalse(isLyricFocusJump(previousIndex = 4, newIndex = 5))
        assertFalse(isLyricFocusJump(previousIndex = 5, newIndex = 4))
        // 跨两行及以上（进度条跳到远处）走整页弹簧滚动，不再逐行各自追赶
        assertTrue(isLyricFocusJump(previousIndex = 4, newIndex = 6))
        assertTrue(isLyricFocusJump(previousIndex = 6, newIndex = 4))
    }

    @Test
    fun `offscreen target estimate starts from the first visible item's real offset`() {
        // 实测：列表已经从顶部滚走一段，第一个可见行是 index=1、offset=-424，
        // 但 LazyListState.firstVisibleItemScrollOffset 可能是 0。目标 index=58、
        // 平均行高 106 → 正确距离 5618；旧写法按 106×57=6042 估算，会多甩 424px。
        assertEquals(
            5618f,
            lyricEstimatedDeltaPx(
                firstVisibleIndex = 1,
                firstVisibleOffsetPx = -424,
                averageItemSizePx = 106f,
                targetIndex = 58,
            ),
            0.01f,
        )
        // 目标就在首个可见行时，估算值就是它当前的布局偏移
        assertEquals(
            -424f,
            lyricEstimatedDeltaPx(
                firstVisibleIndex = 1,
                firstVisibleOffsetPx = -424,
                averageItemSizePx = 106f,
                targetIndex = 1,
            ),
            0.01f,
        )
    }

    @Test
    fun `jump spring damping bounds overshoot and keeps a visible bounce`() {
        fun overshootRatio(damping: Float): Float =
            exp((-Math.PI * damping / sqrt(1f - damping * damping)).toFloat())

        // 短距离跳转：第一次过冲约 10%，回弹更明显
        val shortDamping = lyricJumpDampingRatio(distancePx = 1000f)
        assertEquals(LYRIC_JUMP_OVERSHOOT_RATIO, overshootRatio(shortDamping), 0.003f)

        // 长距离跳转：过冲按像素封顶，不会把目标行甩出屏幕
        val longDamping = lyricJumpDampingRatio(distancePx = 6000f)
        val longOvershoot = overshootRatio(longDamping) * 6000f
        assertEquals(LYRIC_JUMP_MAX_OVERSHOOT_PX, longOvershoot, 3f)
        assertTrue("距离越远阻尼应越大", longDamping > shortDamping)
        assertTrue("仍然要是欠阻尼弹簧，不能变成纯减速", longDamping in 0.55f..0.9f)

        // 方向不影响过冲；距离为 0 时不弹（过阻尼）
        assertEquals(longDamping, lyricJumpDampingRatio(-6000f), 0.0001f)
        assertEquals(1f, lyricJumpDampingRatio(0f), 0.0001f)
    }
}
