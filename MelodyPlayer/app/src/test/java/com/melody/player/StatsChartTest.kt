package com.melody.player

import com.melody.player.ui.screens.barIndexAt
import com.melody.player.ui.screens.barDrawWidth
import com.melody.player.ui.screens.barSlotWidth
import org.junit.Assert.assertEquals
import org.junit.Test

/** 收听统计柱状图：横坐标 → 柱子下标映射（按住查看提示用）。 */
class StatsChartTest {

    @Test
    fun `横坐标落在各柱区间映射正确`() {
        assertEquals(0, barIndexAt(0f, 300f, 3))
        assertEquals(0, barIndexAt(99f, 300f, 3))
        assertEquals(1, barIndexAt(100f, 300f, 3))
        assertEquals(1, barIndexAt(199f, 300f, 3))
        assertEquals(2, barIndexAt(200f, 300f, 3))
        assertEquals(2, barIndexAt(299f, 300f, 3))
    }

    @Test
    fun `越界坐标夹到首尾`() {
        assertEquals(0, barIndexAt(-50f, 300f, 3))
        assertEquals(2, barIndexAt(300f, 300f, 3))
        assertEquals(2, barIndexAt(999f, 300f, 3))
    }

    @Test
    fun `单个柱子与非法输入安全`() {
        assertEquals(0, barIndexAt(120f, 200f, 1))
        assertEquals(0, barIndexAt(10f, 200f, 0))
        assertEquals(0, barIndexAt(10f, 200f, -2))
        assertEquals(0, barIndexAt(10f, 0f, 5))
        assertEquals(0, barIndexAt(0f, 0f, 0))
    }

    @Test
    fun `24 小时与 30 天图表的分桶边界`() {
        assertEquals(0, barIndexAt(0f, 1080f, 24))
        assertEquals(11, barIndexAt(539f, 1080f, 24))
        assertEquals(23, barIndexAt(1079f, 1080f, 24))
        assertEquals(0, barIndexAt(0f, 1080f, 30))
        assertEquals(29, barIndexAt(1079f, 1080f, 30))
    }

    @Test
    fun `柱子按槽位居中且七天柱宽封顶`() {
        // 24dp 在 ~2.6x 屏上约 63px：7 天槽位 100px → 72px 被封顶收窄到 63px（7 天少柱不再变粗）。
        assertEquals(100f, barSlotWidth(700f, 7), 0.001f)
        assertEquals(63f, barDrawWidth(100f, 63f), 0.001f)
        // 30 天槽位 29.6px → 21.31px，未触及上限，保持原来的细柱比例。
        assertEquals(29.6f, barSlotWidth(888f, 30), 0.001f)
        assertEquals(21.312f, barDrawWidth(29.6f, 63f), 0.01f)
        // 24 小时槽位 37px → 26.64px，也不受上限影响。
        assertEquals(26.64f, barDrawWidth(37f, 63f), 0.01f)
        // 边界：空槽位 / 非法输入不产生负宽或零宽。
        assertEquals(0f, barSlotWidth(700f, 0), 0.001f)
        assertEquals(0f, barDrawWidth(0f, 63f), 0.001f)
        assertEquals(1f, barDrawWidth(0.5f, 63f), 0.001f)
    }
}
