package com.melody.player

import com.melody.player.appwidgets.WidgetLogic
import com.melody.player.appwidgets.WidgetSnapshot
import com.melody.player.appwidgets.WidgetStateChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桌面小组件的纯逻辑测试：副标题拼接、刷新去重 key、占位状态、按钮可用条件、
 * 圆形样式的尺寸取舍。不依赖 Android / RemoteViews。
 */
class WidgetLogicTest {

    // ---------------------------------------------------------------- 文案拼接

    @Test
    fun `副标题拼接艺术家与专辑`() {
        assertEquals("周杰伦 · 范特西", WidgetLogic.subtitle("周杰伦", "范特西"))
    }

    @Test
    fun `副标题缺少任一项时不留分隔符`() {
        assertEquals("周杰伦", WidgetLogic.subtitle("周杰伦", ""))
        assertEquals("范特西", WidgetLogic.subtitle("", "范特西"))
        assertEquals("", WidgetLogic.subtitle("", ""))
        assertEquals("周杰伦", WidgetLogic.subtitle("  周杰伦  ", "   "))
    }

    @Test
    fun `标题为空时退回未知歌曲`() {
        assertEquals("未知歌曲", WidgetLogic.displayTitle("", "未知歌曲"))
        assertEquals("未知歌曲", WidgetLogic.displayTitle("   ", "未知歌曲"))
        assertEquals("晴天", WidgetLogic.displayTitle(" 晴天 ", "未知歌曲"))
    }

    @Test
    fun `副标题为空时按场景退回占位提示`() {
        assertEquals("点击打开应用", WidgetLogic.displaySubtitle("", "", "点击打开应用"))
        assertEquals("周杰伦 · 范特西", WidgetLogic.displaySubtitle("周杰伦", "范特西", "点击打开应用"))
        // 有曲目但艺术家/专辑都缺失时允许保持空（不显示副标题）
        assertEquals("", WidgetLogic.displaySubtitle("", "", ""))
    }

    // ---------------------------------------------------------------- 快照与去重 key

    private fun snapshot(
        title: String = "晴天",
        artist: String = "周杰伦",
        album: String = "叶惠美",
        albumId: Long = 42L,
        isPlaying: Boolean = true,
        hasTrack: Boolean = true,
    ) = WidgetSnapshot(title, artist, album, albumId, isPlaying, hasTrack)

    @Test
    fun `相同快照的 key 相同`() {
        assertEquals(WidgetLogic.stateKey(snapshot()), WidgetLogic.stateKey(snapshot()))
    }

    @Test
    fun `标题艺术家专辑专辑 id或播放态变化都会换 key`() {
        val base = WidgetLogic.stateKey(snapshot())
        assertNotEquals(base, WidgetLogic.stateKey(snapshot(title = "七里香")))
        assertNotEquals(base, WidgetLogic.stateKey(snapshot(artist = "其他歌手")))
        assertNotEquals(base, WidgetLogic.stateKey(snapshot(album = "其他专辑")))
        assertNotEquals(base, WidgetLogic.stateKey(snapshot(albumId = 43L)))
        assertNotEquals(base, WidgetLogic.stateKey(snapshot(isPlaying = false)))
    }

    @Test
    fun `字段拼接不会因分隔符产生 key 碰撞`() {
        // 用普通分隔符拼接时 "a|b"+"c" 与 "a"+"b|c" 可能撞车；NUL 分隔避免这种情况
        val left = snapshot(title = "a|b", artist = "c")
        val right = snapshot(title = "a", artist = "b|c")
        assertNotEquals(WidgetLogic.stateKey(left), WidgetLogic.stateKey(right))
    }

    @Test
    fun `没有快照或空快照的 key 都是占位 key`() {
        assertEquals(WidgetLogic.EMPTY_STATE_KEY, WidgetLogic.stateKey(null))
        assertEquals(WidgetLogic.EMPTY_STATE_KEY, WidgetLogic.stateKey(snapshot(hasTrack = false)))
    }

    @Test
    fun `只有有效曲目才尝试加载封面`() {
        assertTrue(snapshot().hasArtwork)
        assertFalse(snapshot(albumId = 0L).hasArtwork)
        assertFalse(snapshot(hasTrack = false).hasArtwork)
        // 负数 id 是「无标签文件」的合成专辑 id，照常尝试加载封面
        assertTrue(snapshot(albumId = -7L).hasArtwork)
    }

    // ---------------------------------------------------------------- 按钮可用条件

    @Test
    fun `只有已连接且有当前曲目时播放控制才生效`() {
        assertTrue(WidgetLogic.isLivePlayback(connected = true, hasCurrentTrack = true))
        assertFalse(WidgetLogic.isLivePlayback(connected = true, hasCurrentTrack = false))
        assertFalse(WidgetLogic.isLivePlayback(connected = false, hasCurrentTrack = true))
        assertFalse(WidgetLogic.isLivePlayback(connected = false, hasCurrentTrack = false))
    }

    // ---------------------------------------------------------------- 圆形样式尺寸取舍

    @Test
    fun `圆形样式默认 2x2 不显示标题`() {
        assertFalse(WidgetLogic.shouldShowCircleTitle(110))
        assertTrue(WidgetLogic.shouldShowCircleTitle(160))
        assertTrue(WidgetLogic.shouldShowCircleTitle(250))
    }

    @Test
    fun `圆形封面直径扣除边距并在显示标题时预留文字高度`() {
        // 默认 2x2（110x110）：不显示标题，直径 = 110 - 12
        assertEquals(98, WidgetLogic.circleArtworkSizeDp(110, 110))
        // 4x2（250x110）：高度不足 160，不显示标题，取短边 - 12
        assertEquals(98, WidgetLogic.circleArtworkSizeDp(250, 110))
        // 拉高到 160 以上：显示标题，预留 46dp 文字区
        assertEquals(192, WidgetLogic.circleArtworkSizeDp(250, 250))
        assertEquals(98, WidgetLogic.circleArtworkSizeDp(110, 180))
    }

    @Test
    fun `圆形封面直径有不小于 48dp 的下限`() {
        assertEquals(WidgetLogic.CIRCLE_MIN_ART_DP, WidgetLogic.circleArtworkSizeDp(40, 40))
        assertEquals(WidgetLogic.CIRCLE_MIN_ART_DP, WidgetLogic.circleArtworkSizeDp(60, 60))
    }

    // ---------------------------------------------------------------- 刷新请求合并

    @Test
    fun `较新的状态变更覆盖旧变更`() {
        val old = WidgetStateChange(snapshot = snapshot(title = "晴天"))
        val newer = WidgetStateChange(snapshot = snapshot(title = "七里香", isPlaying = false))
        val merged = old.mergedWith(newer)
        assertEquals("七里香", merged.snapshot?.title)
        assertFalse(merged.snapshot?.isPlaying ?: true)
    }

    @Test
    fun `清空请求可以覆盖快照请求且反之亦然`() {
        val withTrack = WidgetStateChange(snapshot = snapshot())
        val clear = WidgetStateChange(clearSaved = true)
        val cleared = withTrack.mergedWith(clear)
        assertEquals(null, cleared.snapshot)
        assertTrue(cleared.clearSaved)

        val restored = clear.mergedWith(withTrack)
        assertEquals("晴天", restored.snapshot?.title)
        assertFalse(restored.clearSaved)
    }

    @Test
    fun `只要求重绘的新请求不会丢掉尚未生效的状态变更`() {
        val pending = WidgetStateChange(snapshot = snapshot())
        val forceRenderOnly = WidgetStateChange()
        val merged = pending.mergedWith(forceRenderOnly)
        assertEquals(pending, merged)

        val pendingClear = WidgetStateChange(clearSaved = true)
        assertEquals(pendingClear, pendingClear.mergedWith(forceRenderOnly))
    }

    @Test
    fun `两个空变更合并后仍为空`() {
        val empty = WidgetStateChange()
        assertFalse(empty.hasChange)
        assertFalse(empty.mergedWith(WidgetStateChange()).hasChange)
        assertTrue(WidgetStateChange(snapshot = snapshot()).hasChange)
        assertTrue(WidgetStateChange(clearSaved = true).hasChange)
    }
}
