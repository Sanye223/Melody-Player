package com.melody.player

import com.melody.player.playback.QueueItem
import com.melody.player.ui.components.nowplaying.ArtBackdropMode
import com.melody.player.ui.components.nowplaying.BLUR_ANDROID_S
import com.melody.player.ui.components.nowplaying.CarouselNeighbors
import com.melody.player.ui.components.nowplaying.CoverShape
import com.melody.player.ui.components.nowplaying.CoverStyles
import com.melody.player.ui.components.nowplaying.CoverTransitionKind
import com.melody.player.ui.components.nowplaying.CoverTransitions
import com.melody.player.ui.components.nowplaying.CoverPlacement
import com.melody.player.ui.components.nowplaying.PlaybackFamily
import com.melody.player.ui.components.nowplaying.PlaybackHeaderKind
import com.melody.player.ui.components.nowplaying.PlaybackThemes
import com.melody.player.ui.components.nowplaying.ResolvedCover
import com.melody.player.ui.components.nowplaying.SNOWFLAKE_COUNT
import com.melody.player.ui.components.nowplaying.TransportStyle
import com.melody.player.ui.components.nowplaying.blurFallbackScrimExtra
import com.melody.player.ui.components.nowplaying.carouselNeighbors
import com.melody.player.ui.components.nowplaying.clampBlurAmount
import com.melody.player.ui.components.nowplaying.effectiveBackdropBlurDp
import com.melody.player.ui.components.nowplaying.resolveCover
import com.melody.player.ui.components.nowplaying.snowflakeSeeds
import com.melody.player.ui.components.nowplaying.snowflakeX
import com.melody.player.ui.components.nowplaying.snowflakeY
import com.melody.player.ui.components.nowplaying.usesBlurredBackdrop
import com.melody.player.ui.theme.AppearanceOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 播放页外观的纯逻辑测试（JVM，不依赖 Compose / Android）：
 * 18 套主题参数表、6 种封面样式、8 种换歌动效、轮播邻居、模糊强度与雪花。
 */
class PlaybackAppearanceLogicTest {

    // ------------------------------------------------------------------ 18 套主题

    @Test
    fun `主题表覆盖设置页全部 18 个 id 且标签一致`() {
        assertEquals(18, PlaybackThemes.all.size)
        val optionIds = AppearanceOptions.playbackThemes.map { it.id }
        assertEquals(optionIds, PlaybackThemes.ids)
        assertEquals(18, PlaybackThemes.ids.toSet().size)
        // 上游空号 13 不在表里
        assertFalse(PlaybackThemes.ids.contains(13))
        AppearanceOptions.playbackThemes.forEach { option ->
            val theme = PlaybackThemes.forId(option.id)
            assertEquals(option.id, theme.id)
            assertEquals(option.label, theme.name)
        }
    }

    @Test
    fun `默认主题是自适应且保持原布局参数`() {
        assertEquals(10, PlaybackThemes.DEFAULT_ID)
        assertEquals(10, PlaybackThemes.ADAPTIVE_ID)
        val adaptive = PlaybackThemes.forId(10)
        assertEquals(PlaybackFamily.Adaptive, adaptive.family)
        assertEquals(PlaybackHeaderKind.CenteredTitle, adaptive.header)
        assertEquals(TransportStyle.Fab, adaptive.transport)
        // 封面 24dp 圆角 / 18dp 阴影 / 左右 32dp / 最大 400dp，与原 ArtworkPage 一致
        val cover = resolveCover(adaptive, 0)
        assertEquals(CoverPlacement.Centered, cover.placement)
        assertEquals(CoverShape.Rounded, cover.visual.shape)
        assertEquals(24f, cover.visual.cornerDp, 0.001f)
        assertEquals(18f, cover.visual.shadowDp, 0.001f)
        assertEquals(32f, cover.visual.horizontalPaddingDp, 0.001f)
        assertEquals(400f, cover.visual.maxWidthDp, 0.001f)
        assertFalse(cover.visual.card)
    }

    @Test
    fun `未知主题回退到默认自适应`() {
        // 13 是上游未使用的空号
        assertEquals(10, PlaybackThemes.forId(13).id)
        assertEquals(10, PlaybackThemes.forId(-5).id)
        assertEquals(10, PlaybackThemes.forId(9999).id)
        assertEquals(PlaybackFamily.Adaptive, PlaybackThemes.forId(13).family)
    }

    @Test
    fun `18 套主题两两呈现不同`() {
        val fingerprints = PlaybackThemes.all.map { theme ->
            listOf(
                theme.family,
                theme.backdrop,
                theme.header,
                theme.transport,
                theme.pageInfo,
                theme.coverSlot.kind,
                theme.coverSlot.cornerDp,
                theme.coverSlot.shadowDp,
                theme.coverSlot.horizontalPaddingDp,
                theme.coverSlot.maxWidthDp,
                theme.panel,
                theme.artScrim,
                theme.seekTone,
                theme.onArtInk,
                theme.solidAccentInk,
                theme.infoBelowPager,
                theme.simpleBottom,
                theme.actionOverlay,
                theme.showAlbumInPageInfo,
            ).joinToString("|")
        }
        assertEquals(18, fingerprints.toSet().size)
    }

    @Test
    fun `仅有默认主题沿用自适应骨架其它 17 套各有专门骨架或参数`() {
        val adaptiveThemes = PlaybackThemes.all.filter { it.family == PlaybackFamily.Adaptive }
        assertEquals(listOf(10), adaptiveThemes.map { it.id })
        assertEquals(
            PlaybackFamily.values().toSet(),
            PlaybackThemes.all.map { it.family }.toSet(),
        )
        assertEquals(8, PlaybackFamily.values().size)
    }

    // ------------------------------------------------------------------ 6 种封面样式

    @Test
    fun `标准主题下 6 种封面样式均可区分`() {
        val theme = PlaybackThemes.forId(10)
        val styles = (0 until CoverStyles.COUNT).map { resolveCover(theme, it) }
        assertEquals(6, styles.size)

        val normal = styles[0]
        assertEquals(CoverShape.Rounded, normal.visual.shape)
        assertFalse(normal.visual.card)
        assertEquals(32f, normal.visual.horizontalPaddingDp, 0.001f)
        assertTrue(normal.visual.shadowDp > 0f)

        val flat = styles[1]
        assertEquals(CoverShape.Square, flat.visual.shape)
        assertEquals(0f, flat.visual.shadowDp, 0.001f)
        assertFalse(flat.visual.card)

        val circle = styles[2]
        assertEquals(CoverShape.Circle, circle.visual.shape)
        assertFalse(circle.visual.card)

        val card = styles[3]
        assertTrue(card.visual.card)
        assertTrue(card.visual.cardPaddingDp > 0f)
        assertTrue(card.visual.cardCornerDp > 0f)

        val full = styles[4]
        assertEquals(CoverShape.Square, full.visual.shape)
        assertEquals(0f, full.visual.horizontalPaddingDp, 0.001f)
        assertTrue(full.visual.maxWidthDp >= 1000f)
        assertFalse(full.visual.card)

        val fullCard = styles[5]
        assertTrue(fullCard.visual.card)
        assertTrue(fullCard.visual.maxWidthDp >= 1000f)
        assertTrue(fullCard.visual.horizontalPaddingDp <= 16f)

        val fingerprints = styles.map { cover ->
            listOf(
                cover.placement,
                cover.visual.shape,
                cover.visual.cornerDp,
                cover.visual.shadowDp,
                cover.visual.card,
                cover.visual.cardCornerDp,
                cover.visual.cardPaddingDp,
                cover.visual.horizontalPaddingDp,
                cover.visual.maxWidthDp,
            ).joinToString("|")
        }
        assertEquals(6, fingerprints.toSet().size)
    }

    @Test
    fun `封面样式越界夹取到合法范围`() {
        assertEquals(0, CoverStyles.clamp(-1))
        assertEquals(5, CoverStyles.clamp(6))
        assertEquals(3, CoverStyles.clamp(3))
        val theme = PlaybackThemes.forId(10)
        assertEquals(resolveCover(theme, 0), resolveCover(theme, -10))
        assertEquals(resolveCover(theme, 5), resolveCover(theme, 99))
    }

    @Test
    fun `所有主题与样式的组合都能解析出合法封面`() {
        PlaybackThemes.all.forEach { theme ->
            (0 until CoverStyles.COUNT).forEach { style ->
                val cover = resolveCover(theme, style)
                assertTrue("${theme.name}/$style corner", cover.visual.cornerDp >= 0f)
                assertTrue("${theme.name}/$style shadow", cover.visual.shadowDp >= 0f)
                assertTrue("${theme.name}/$style width", cover.visual.maxWidthDp > 0f)
                assertTrue("${theme.name}/$style pad", cover.visual.horizontalPaddingDp >= 0f)
                assertTrue("${theme.name}/$style icon", cover.visual.iconFraction in 0.1f..0.9f)
            }
        }
    }

    @Test
    fun `全出血主题保留全屏样式 圆形卡片样式改为居中部件`() {
        listOf(2, 6, 12, 16, 17).forEach { id ->
            val theme = PlaybackThemes.forId(id)
            assertEquals(PlaybackFamily.FullBleed, theme.family)

            // 标准 / 扁平 / 全屏：继续整屏铺满
            listOf(0, 1, 4).forEach { style ->
                val cover = resolveCover(theme, style)
                assertEquals("${theme.name}/$style", CoverPlacement.FullBleed, cover.placement)
                assertEquals(ArtBackdropMode.FullBleed, cover.artworkBackdrop)
            }

            // 圆形：模糊铺底 + 居中圆形
            val circle = resolveCover(theme, 2)
            assertEquals(CoverPlacement.Centered, circle.placement)
            assertEquals(CoverShape.Circle, circle.visual.shape)
            assertEquals(ArtBackdropMode.Blurred, circle.artworkBackdrop)

            // 卡片：模糊铺底 + 居中卡片
            val card = resolveCover(theme, 3)
            assertEquals(CoverPlacement.Centered, card.placement)
            assertTrue(card.visual.card)
            assertEquals(ArtBackdropMode.Blurred, card.artworkBackdrop)

            // 全屏卡片：模糊铺底 + 全宽卡片
            val fullCard = resolveCover(theme, 5)
            assertEquals(CoverPlacement.Centered, fullCard.placement)
            assertTrue(fullCard.visual.card)
            assertTrue(fullCard.visual.maxWidthDp >= 1000f)
            assertEquals(ArtBackdropMode.Blurred, fullCard.artworkBackdrop)
        }
    }

    @Test
    fun `圆形主题默认圆形封面 卡片样式改为居中卡片`() {
        val theme = PlaybackThemes.forId(15)
        val normal = resolveCover(theme, 0)
        assertEquals(CoverPlacement.Circle, normal.placement)
        assertEquals(CoverShape.Circle, normal.visual.shape)

        val flat = resolveCover(theme, 1)
        assertEquals(CoverPlacement.Circle, flat.placement)
        assertEquals(0f, flat.visual.shadowDp, 0.001f)

        val card = resolveCover(theme, 3)
        assertEquals(CoverPlacement.Centered, card.placement)
        assertTrue(card.visual.card)
        assertNotEquals(CoverShape.Circle, card.visual.shape)

        val full = resolveCover(theme, 4)
        assertEquals(CoverPlacement.Circle, full.placement)
        assertTrue(full.visual.maxWidthDp > normal.visual.maxWidthDp)

        val fullCard = resolveCover(theme, 5)
        assertEquals(CoverPlacement.Centered, fullCard.placement)
        assertTrue(fullCard.visual.card)
    }

    @Test
    fun `迷你主题 6 种样式保持小封面并改变外形`() {
        val theme = PlaybackThemes.forId(7)
        val styles = (0 until CoverStyles.COUNT).map { resolveCover(theme, it) }
        styles.forEach { cover ->
            assertEquals(CoverPlacement.Tiny, cover.placement)
            assertTrue(cover.visual.tinySizeDp > 0f)
        }
        assertEquals(72f, styles[0].visual.tinySizeDp, 0.001f)
        assertEquals(CoverShape.Square, styles[1].visual.shape)
        assertEquals(CoverShape.Circle, styles[2].visual.shape)
        assertTrue(styles[3].visual.card)
        assertEquals(84f, styles[4].visual.tinySizeDp, 0.001f)
        assertTrue(styles[5].visual.card)
        val fingerprints = styles.map { cover ->
            listOf(
                cover.visual.shape,
                cover.visual.cornerDp,
                cover.visual.shadowDp,
                cover.visual.card,
                cover.visual.tinySizeDp,
            ).joinToString("|")
        }
        assertEquals(6, fingerprints.toSet().size)
    }

    // ------------------------------------------------------------------ 8 种换歌动效

    @Test
    fun `8 种封面切换动效与设置页一一对应`() {
        assertEquals(8, CoverTransitions.all.size)
        assertEquals(
            AppearanceOptions.coverTransforms.map { it.id },
            CoverTransitions.all.map { it.id },
        )
        assertEquals(
            AppearanceOptions.coverTransforms.map { it.label },
            CoverTransitions.all.map { it.label },
        )
        assertEquals(
            listOf(
                CoverTransitionKind.Normal,
                CoverTransitionKind.Cascading,
                CoverTransitionKind.Depth,
                CoverTransitionKind.VerticalFlip,
                CoverTransitionKind.HorizontalFlip,
                CoverTransitionKind.Hinge,
                CoverTransitionKind.Stack,
                CoverTransitionKind.Simple,
            ),
            CoverTransitions.all.map { it.kind },
        )
        CoverTransitions.all.forEach { transition ->
            assertTrue("${transition.label} 时长", transition.durationMs > 0)
        }
    }

    @Test
    fun `封面切换动效越界夹取与回退`() {
        assertEquals(0, CoverTransitions.clamp(-3))
        assertEquals(7, CoverTransitions.clamp(8))
        assertEquals(CoverTransitionKind.Normal, CoverTransitions.forId(-1).kind)
        assertEquals(CoverTransitionKind.Simple, CoverTransitions.forId(7).kind)
        assertEquals(CoverTransitionKind.Simple, CoverTransitions.forId(99).kind)
        assertEquals(0, CoverTransitions.forId(0).id)
        assertEquals(7, CoverTransitions.forId(7).id)
        // 8 种动效的种类两两不同，时长在合理的动画区间内
        assertEquals(8, CoverTransitions.all.map { it.kind }.toSet().size)
        CoverTransitions.all.forEach { transition ->
            assertTrue("${transition.label} 时长应适中", transition.durationMs in 150..600)
        }
    }

    // ------------------------------------------------------------------ 轮播邻居

    private fun item(
        index: Int,
        trackId: Long,
        albumId: Long,
        isCurrent: Boolean = false,
    ) = QueueItem(
        index = index,
        trackId = trackId,
        title = "Track $trackId",
        artist = "Artist",
        albumId = albumId,
        album = "Album",
        isCurrent = isCurrent,
    )

    @Test
    fun `轮播邻居取队列前后两首`() {
        val queue = listOf(
            item(0, 1L, 101L),
            item(1, 2L, 102L, isCurrent = true),
            item(2, 3L, 103L),
        )
        val neighbors = carouselNeighbors(queue, currentTrackId = 2L)
        assertEquals(101L, neighbors.prevAlbumId)
        assertEquals(103L, neighbors.nextAlbumId)
        assertTrue(neighbors.hasAny)
    }

    @Test
    fun `轮播邻居在队首队尾只露一侧且不循环`() {
        val queue = listOf(
            item(0, 1L, 101L, isCurrent = true),
            item(1, 2L, 102L),
            item(2, 3L, 103L),
        )
        val head = carouselNeighbors(queue, 1L)
        assertNull(head.prevAlbumId)
        assertEquals(102L, head.nextAlbumId)
        assertTrue(head.hasAny)

        val first = listOf(
            item(0, 1L, 101L),
            item(1, 2L, 102L),
            item(2, 3L, 103L, isCurrent = true),
        )
        val tail = carouselNeighbors(first, 3L)
        assertEquals(102L, tail.prevAlbumId)
        assertNull(tail.nextAlbumId)
    }

    @Test
    fun `当前曲标记缺失时按 trackId 匹配 单曲队列没有邻居`() {
        val queue = listOf(
            item(0, 11L, 201L),
            item(1, 12L, 202L),
            item(2, 13L, 203L),
        )
        val neighbors = carouselNeighbors(queue, currentTrackId = 12L)
        assertEquals(201L, neighbors.prevAlbumId)
        assertEquals(203L, neighbors.nextAlbumId)

        val single = listOf(item(0, 11L, 201L, isCurrent = true))
        val none = carouselNeighbors(single, 11L)
        assertNull(none.prevAlbumId)
        assertNull(none.nextAlbumId)
        assertFalse(none.hasAny)

        assertEquals(CarouselNeighbors(), carouselNeighbors(emptyList(), 1L))
        assertEquals(CarouselNeighbors(), carouselNeighbors(queue, currentTrackId = 999L))
    }

    @Test
    fun `未知专辑的邻居不露出占位封面`() {
        val queue = listOf(
            item(0, 1L, 0L),
            item(1, 2L, 0L, isCurrent = true),
            item(2, 3L, 0L),
        )
        val neighbors = carouselNeighbors(queue, 2L)
        assertNull(neighbors.prevAlbumId)
        assertNull(neighbors.nextAlbumId)
        assertFalse(neighbors.hasAny)

        // 一侧专辑未知、另一侧正常时只露出正常的一侧
        val mixed = listOf(
            item(0, 1L, 0L),
            item(1, 2L, 301L, isCurrent = true),
            item(2, 3L, 302L),
        )
        val onlyNext = carouselNeighbors(mixed, 2L)
        assertNull(onlyNext.prevAlbumId)
        assertEquals(302L, onlyNext.nextAlbumId)
    }

    // ------------------------------------------------------------------ 模糊强度

    @Test
    fun `模糊主题按设置值生效 非模糊主题不受影响`() {
        val blur = PlaybackThemes.forId(4)
        val blurCard = PlaybackThemes.forId(9)
        val adaptive = PlaybackThemes.forId(10)
        val fullBleed = PlaybackThemes.forId(2)

        val blurCover = resolveCover(blur, 0)
        val blurCardCover = resolveCover(blurCard, 0)
        val adaptiveCover = resolveCover(adaptive, 0)

        assertTrue(usesBlurredBackdrop(blur, blurCover))
        assertTrue(usesBlurredBackdrop(blurCard, blurCardCover))
        assertFalse(usesBlurredBackdrop(adaptive, adaptiveCover))

        // 全出血主题只有圆形 / 卡片样式才走模糊铺底
        assertFalse(usesBlurredBackdrop(fullBleed, resolveCover(fullBleed, 0)))
        assertTrue(usesBlurredBackdrop(fullBleed, resolveCover(fullBleed, 2)))

        // Android 12+ 按 blurAmount 生效
        assertEquals(12f, effectiveBackdropBlurDp(blur, blurCover, 12, BLUR_ANDROID_S), 0.001f)
        assertEquals(0f, effectiveBackdropBlurDp(blur, blurCover, 0, BLUR_ANDROID_S), 0.001f)
        assertEquals(25f, effectiveBackdropBlurDp(blur, blurCover, 99, BLUR_ANDROID_S), 0.001f)
        assertEquals(0f, effectiveBackdropBlurDp(blur, blurCover, -5, BLUR_ANDROID_S), 0.001f)
        // 非模糊主题恒为 0
        assertEquals(0f, effectiveBackdropBlurDp(adaptive, adaptiveCover, 20, BLUR_ANDROID_S), 0.001f)
        assertEquals(0f, effectiveBackdropBlurDp(fullBleed, resolveCover(fullBleed, 0), 20, BLUR_ANDROID_S), 0.001f)
    }

    @Test
    fun `Android 12 以下不调用硬件模糊并加重遮罩降级`() {
        val blur = PlaybackThemes.forId(4)
        val cover = resolveCover(blur, 0)
        val oldSdk = BLUR_ANDROID_S - 1
        assertEquals(0f, effectiveBackdropBlurDp(blur, cover, 24, oldSdk), 0.001f)
        assertEquals(0.18f, blurFallbackScrimExtra(blur, cover, oldSdk), 0.001f)
        // Android 12+ 不需要额外遮罩
        assertEquals(0f, blurFallbackScrimExtra(blur, cover, BLUR_ANDROID_S), 0.001f)
        // 非模糊主题 / 非模糊样式不加遮罩
        val adaptive = PlaybackThemes.forId(10)
        assertEquals(0f, blurFallbackScrimExtra(adaptive, resolveCover(adaptive, 0), oldSdk), 0.001f)
        val fullBleed = PlaybackThemes.forId(2)
        assertEquals(0f, blurFallbackScrimExtra(fullBleed, resolveCover(fullBleed, 0), oldSdk), 0.001f)
    }

    @Test
    fun `模糊强度夹取在 0 到 25`() {
        assertEquals(0, clampBlurAmount(-100))
        assertEquals(0, clampBlurAmount(0))
        assertEquals(12, clampBlurAmount(12))
        assertEquals(25, clampBlurAmount(25))
        assertEquals(25, clampBlurAmount(1000))
    }

    // ------------------------------------------------------------------ 雪花

    @Test
    fun `雪花数量固定且种子确定`() {
        assertEquals(44, SNOWFLAKE_COUNT)
        val first = snowflakeSeeds()
        val second = snowflakeSeeds()
        assertEquals(44, first.size)
        assertEquals(first, second)
        assertEquals(44, snowflakeSeeds(SNOWFLAKE_COUNT).size)
        assertTrue(snowflakeSeeds(0).isEmpty())
        assertTrue(snowflakeSeeds(-3).isEmpty())
    }

    @Test
    fun `雪花参数处于轻量范围`() {
        snowflakeSeeds().forEach { seed ->
            assertTrue("x=${seed.x}", seed.x in 0.05f..0.95f)
            assertTrue("y=${seed.y}", seed.y in 0f..1f)
            assertTrue("radius=${seed.radiusDp}", seed.radiusDp in 1.2f..3.6f)
            assertTrue("speed=${seed.speed}", seed.speed == 1f || seed.speed == 2f)
            assertTrue("swayCycles=${seed.swayCycles}", seed.swayCycles == 1f || seed.swayCycles == 2f)
            assertTrue("swayDp=${seed.swayDp}", seed.swayDp in 6f..22.5f)
            assertTrue("alpha=${seed.alpha}", seed.alpha in 0.35f..0.86f)
        }
        // 44 片雪花不是同一个图案
        assertTrue(snowflakeSeeds().map { it.x }.toSet().size > 30)
    }

    @Test
    fun `雪花垂直循环与水平摆动首尾衔接`() {
        val width = 1080f
        val height = 2280f
        val swayPx = 18f
        snowflakeSeeds().forEach { seed ->
            // t=1 与 t=0 的 y 相同（速度取整数，无缝循环）
            val y0 = snowflakeY(seed, 0f, height)
            val y1 = snowflakeY(seed, 1f, height)
            assertTrue("y 循环跳变 seed=${seed.y} y0=$y0 y1=$y1", abs(y0 - y1) < 0.05f)
            // y 始终落在屏幕内
            listOf(0f, 0.17f, 0.5f, 0.83f, 1f).forEach { t ->
                val y = snowflakeY(seed, t, height)
                assertTrue("y=$y at t=$t", y >= -0.05f && y <= height + 0.05f)
            }
            // x 只在基准位置 ± 摆动幅度内
            val x0 = snowflakeX(seed, 0f, width, swayPx)
            val x1 = snowflakeX(seed, 1f, width, swayPx)
            assertTrue("x 循环跳变", abs(x0 - x1) < 0.05f)
            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { t ->
                val x = snowflakeX(seed, t, width, swayPx)
                assertTrue("x=$x at t=$t", x >= seed.x * width - swayPx - 0.05f && x <= seed.x * width + swayPx + 0.05f)
            }
        }
    }

    // ------------------------------------------------------------------ 主题参数细节

    @Test
    fun `每种底部承载的面板与封面槽位参数自洽`() {
        // 顶部只有返回箭头的主题同样有返回入口（由骨架统一提供）；这里校验主题不会缺少返回行为
        PlaybackThemes.all.forEach { theme ->
            assertNotNull("${theme.name} 顶栏", theme.header)
            assertNotNull("${theme.name} 控制区", theme.transport)
            assertTrue("${theme.name} 间距", theme.coverSpacingDp >= 0f)
        }
        // 0 标准：歌曲信息在封面页内，歌名/歌手在顶栏
        val normal = PlaybackThemes.forId(0)
        assertEquals(PlaybackHeaderKind.LeadingTitle, normal.header)
        assertTrue(normal.pageInfo == com.melody.player.ui.components.nowplaying.PageInfoStyle.TrackInfoOnly)
        // 4 模糊：标题/歌手/「歌手 · 专辑」都在封面页内
        assertTrue(PlaybackThemes.forId(4).showAlbumInPageInfo)
        // 6 卡片 / 12 贴合：信息与控制放在下方卡片 / 面板
        assertTrue(PlaybackThemes.forId(6).infoBelowPager)
        assertTrue(PlaybackThemes.forId(12).infoBelowPager)
        // 8 极简：时间摘要 + 进度条收底
        assertTrue(PlaybackThemes.forId(8).simpleBottom)
        // 14 半露：图标式播放键
        assertEquals(TransportStyle.IconOnly, PlaybackThemes.forId(14).transport)
        // 18 MD3：圆角底板
        assertEquals(
            com.melody.player.ui.components.nowplaying.BottomPanelKind.TonalSheet,
            PlaybackThemes.forId(18).panel,
        )
        // 9 模糊卡片：磨砂卡片
        assertEquals(
            com.melody.player.ui.components.nowplaying.BottomPanelKind.FrostedCard,
            PlaybackThemes.forId(9).panel,
        )
    }
}
