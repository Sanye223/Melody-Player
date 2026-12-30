package com.melody.player

import com.melody.player.ui.screens.PlaylistRowSlot
import com.melody.player.ui.screens.playlistFloatingTopPx
import com.melody.player.ui.screens.playlistTrackIndexAt
import com.melody.player.ui.components.clampFloatingTopPx
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 歌单详情页拖动排序的纯逻辑测试：
 * 手柄命中曲目行 -> 曲目下标（跳过头部 / 缺失提示 / 底部提示），以及自动滚动后被拖浮层的位置推算。
 */
class PlaylistReorderTest {

    // 视口里的可见项：header(0, 0..300)、曲目 0 (item 1, 300..358)、曲目 1 (item 2, 358..416)、footer(3, 416..496)
    private val slots = listOf(
        PlaylistRowSlot(itemIndex = 0, topPx = 0, sizePx = 300),
        PlaylistRowSlot(itemIndex = 1, topPx = 300, sizePx = 58),
        PlaylistRowSlot(itemIndex = 2, topPx = 358, sizePx = 58),
        PlaylistRowSlot(itemIndex = 3, topPx = 416, sizePx = 80),
    )

    @Test
    fun `命中曲目行换算为曲目下标`() {
        assertEquals(0, playlistTrackIndexAt(300f, slots, trackStartItemIndex = 1, trackCount = 2))
        assertEquals(0, playlistTrackIndexAt(329.5f, slots, trackStartItemIndex = 1, trackCount = 2))
        assertEquals(1, playlistTrackIndexAt(358f, slots, trackStartItemIndex = 1, trackCount = 2))
        assertEquals(1, playlistTrackIndexAt(415.9f, slots, trackStartItemIndex = 1, trackCount = 2))
    }

    @Test
    fun `缺失提示占一位时曲目区起点后移`() {
        val withMissing = listOf(
            PlaylistRowSlot(itemIndex = 0, topPx = 0, sizePx = 300),
            PlaylistRowSlot(itemIndex = 1, topPx = 300, sizePx = 40),
            PlaylistRowSlot(itemIndex = 2, topPx = 340, sizePx = 58),
        )
        // 头部（item 0）与缺失提示（item 1）都不算曲目
        assertEquals(-1, playlistTrackIndexAt(100f, withMissing, trackStartItemIndex = 2, trackCount = 1))
        assertEquals(-1, playlistTrackIndexAt(310f, withMissing, trackStartItemIndex = 2, trackCount = 1))
        // 曲目 0 在 item 2
        assertEquals(0, playlistTrackIndexAt(340f, withMissing, trackStartItemIndex = 2, trackCount = 1))
    }

    @Test
    fun `头部与底部提示不命中曲目行`() {
        assertEquals(-1, playlistTrackIndexAt(10f, slots, trackStartItemIndex = 1, trackCount = 2))
        assertEquals(-1, playlistTrackIndexAt(450f, slots, trackStartItemIndex = 1, trackCount = 2))
        assertEquals(-1, playlistTrackIndexAt(-5f, slots, trackStartItemIndex = 1, trackCount = 2))
    }

    @Test
    fun `曲目数量越界时不命中`() {
        // 第二行下标为 1，但当前只有 1 首曲目
        assertEquals(-1, playlistTrackIndexAt(370f, slots, trackStartItemIndex = 1, trackCount = 1))
        // 空的可见项列表
        assertEquals(-1, playlistTrackIndexAt(100f, emptyList(), trackStartItemIndex = 1, trackCount = 3))
    }

    @Test
    fun `自动滚动后浮层跟着列表内容上移`() {
        // 起拖时行顶在 300px，列表被自动滚动 120px、手指位移 0 -> 浮层移到 180px
        assertEquals(180f, playlistFloatingTopPx(startRowTopPx = 300f, scrollConsumedPx = 120f, offsetY = 0f), 0f)
    }

    @Test
    fun `滚动量同时补进位移时浮层仍跟手`() {
        // 向下拖 120px 的同时列表向下滚了 120px：offsetY 也累加了 120，浮层回到起拖位置 300px
        assertEquals(300f, playlistFloatingTopPx(startRowTopPx = 300f, scrollConsumedPx = 120f, offsetY = 120f), 0f)
        // 只跟手、未滚动：300 + 60
        assertEquals(360f, playlistFloatingTopPx(startRowTopPx = 300f, scrollConsumedPx = 0f, offsetY = 60f), 0f)
    }

    @Test
    fun `目标槽位在视口内时浮层保持槽位坐标`() {
        assertEquals(300f, clampFloatingTopPx(300f, viewportHeightPx = 800f, rowHeightPx = 58f), 0f)
        // 贴边也算视口内：顶部 0、底部 800 - 58 = 742
        assertEquals(0f, clampFloatingTopPx(0f, viewportHeightPx = 800f, rowHeightPx = 58f), 0f)
        assertEquals(742f, clampFloatingTopPx(742f, viewportHeightPx = 800f, rowHeightPx = 58f), 0f)
    }

    @Test
    fun `目标槽位在视口上方时浮层贴住视口顶部`() {
        // 向上自动滚动回到顶部之前，首位槽位还在视口上方（负坐标）：夹到 0，不会消失
        assertEquals(0f, clampFloatingTopPx(-240f, viewportHeightPx = 800f, rowHeightPx = 58f), 0f)
        // 向上自动滚动中：起拖行顶 300，列表已向下滚了 300，offsetY 被夹在首位（越过 3 行 = 174）
        val slot = playlistFloatingTopPx(
            startRowTopPx = 300f,
            scrollConsumedPx = 300f,
            offsetY = -3 * 58f,
        )
        assertEquals(-174f, slot, 0f)
        assertEquals(0f, clampFloatingTopPx(slot, viewportHeightPx = 800f, rowHeightPx = 58f), 0f)
        // 列表滚到顶后（scrollConsumed 归零）首位槽位在 300 - 174 = 126，不再夹取，回到槽位
        val atTop = playlistFloatingTopPx(startRowTopPx = 300f, scrollConsumedPx = 0f, offsetY = -3 * 58f)
        assertEquals(126f, clampFloatingTopPx(atTop, viewportHeightPx = 800f, rowHeightPx = 58f), 0f)
    }

    @Test
    fun `目标槽位在视口下方时浮层贴住视口底部`() {
        // 从第一行一路往下拖到末位（越过 15 行 = 870），列表只滚了 300：
        // 末位槽位 300 - 300 + 870 = 870 在视口外 → 夹到 800 - 58 = 742
        val slot = playlistFloatingTopPx(
            startRowTopPx = 300f,
            scrollConsumedPx = 300f,
            offsetY = 15 * 58f,
        )
        assertEquals(870f, slot, 0f)
        assertEquals(742f, clampFloatingTopPx(slot, viewportHeightPx = 800f, rowHeightPx = 58f), 0f)
    }

    @Test
    fun `视口比行高还小时浮层停在顶部不出现负值`() {
        assertEquals(0f, clampFloatingTopPx(50f, viewportHeightPx = 20f, rowHeightPx = 58f), 0f)
    }
}
