package com.melody.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.melody.player.ui.i18n.AppLanguage
import com.melody.player.ui.i18n.Text
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal data class ChangelogEntry(
    val version: String,
    val date: String,
    val itemsZh: List<String>,
    val itemsEn: List<String>,
)

internal val changelogEntries: List<ChangelogEntry> = listOf(
    ChangelogEntry(
        version = "2.15.4",
        date = "2026-12-30",
        itemsZh = listOf(
            "开启 R8 代码压缩与资源压缩，安装包体积从约 16MB 降到约 4.8MB，功能与界面保持不变",
        ),
        itemsEn = listOf(
            "Enabled R8 code shrinking and resource shrinking; the APK drops from about 16 MB to about 4.8 MB with no feature or UI changes",
        ),
    ),
    ChangelogEntry(
        version = "2.15.3",
        date = "2026-12-30",
        itemsZh = listOf(
            "更新日志弹窗改为参考播放队列的自定义底部弹层：默认约 60% 屏高，上滑跟手展开至状态栏下沿，不覆盖通知栏 / 状态栏",
            "全屏态下滑先收回约 60% 并停住，再下滑关闭；标题固定、内容区滚动，点遮罩 / 关闭按钮 / 返回键均可收起",
        ),
        itemsEn = listOf(
            "Reworked the changelog sheet as a custom bottom sheet following the play queue: opens at about 60% screen height, follows your finger up to the bottom edge of the status bar without covering it",
            "From full screen, swiping down collapses back to about 60% and stops; swipe down again to dismiss. Sticky title, scrollable content, and scrim / close button / back all dismiss it",
        ),
    ),
    ChangelogEntry(
        version = "2.15.2",
        date = "2026-12-30",
        itemsZh = listOf(
            "更新或首次安装后第一次打开自动弹出更新日志，记录已读版本后不再重复弹出",
            "更新日志弹窗默认约 60% 屏高，在顶部继续上滑可展开到全屏，内容在弹窗内滚动查看",
        ),
        itemsEn = listOf(
            "The changelog now pops up automatically on first launch after an update or fresh install, and won't repeat once the version is marked as read",
            "The changelog bottom sheet now opens at about 60% screen height, can expand to full screen by swiping up, and scrolls its content",
        ),
    ),
    ChangelogEntry(
        version = "2.15.1",
        date = "2026-12-30",
        itemsZh = listOf(
            "通知栏新增「随机播放」与「收藏当前歌曲」按钮，图标状态与 App 内实时同步",
            "通知栏小图标换成应用自己的音符图标",
            "关于页「更新日志」改为应用内底部弹窗，直接查看历史更新内容",
        ),
        itemsEn = listOf(
            "Added Shuffle and Favorite buttons to the media notification, with icon state synced live with the app",
            "Replaced the notification small icon with the app's own music note",
            "The About screen's Changelog now opens an in-app bottom sheet with the full history",
        ),
    ),
    ChangelogEntry(
        version = "2.15.0",
        date = "2026-12-30",
        itemsZh = listOf(
            "播放队列拖到列表边缘自动滚动，折叠态随滚动展开到全屏",
            "新增 4 款 MD3 风格应用图标（浅蓝 / 紫色 / 深色 / 单色），切换不闪退",
            "播放页睡眠按钮改为未开启空心、开启实心，颜色与相邻按钮一致",
            "新增播放速度（0.5–2.0×）与音调（-6~+6 半音）、5 段均衡器与预设",
            "新增备份与恢复（JSON 导出 / 导入，支持合并恢复与覆盖恢复）",
        ),
        itemsEn = listOf(
            "Queue items auto-scroll when dragged to the list edges, and the folded sheet expands while scrolling",
            "Added 4 MD3-style app icons (Light blue / Purple / Dark / Mono) with crash-free switching",
            "Player sleep button is now outlined when off and filled when on, matching neighbouring buttons",
            "Added playback speed (0.5–2.0×) and pitch (-6 to +6 semitones), a 5-band equalizer and presets",
            "Added backup & restore (JSON export / import with merge and overwrite restore)",
        ),
    ),
    ChangelogEntry(
        version = "2.14.7",
        date = "2026-12-30",
        itemsZh = listOf(
            "设置页改为按类型归类的二级菜单，语言入口留在首页",
            "新增独立关于页、GPL-3.0 许可证页与检查更新",
        ),
        itemsEn = listOf(
            "Settings is now a two-level menu grouped by type, with Language kept on the home screen",
            "Added a dedicated About screen, GPL-3.0 licence viewer and update checking",
        ),
    ),
    ChangelogEntry(
        version = "2.14.6",
        date = "2026-12-30",
        itemsZh = listOf(
            "网格大小精简为 1~4 列，For you 首页专辑恢复默认方形卡片",
            "全部 18 套主题的睡眠 / 收藏按钮与分页圆点跟随封面滑动",
            "播放队列手势重做：折叠态上滑展开、下滑两段式收起",
        ),
        itemsEn = listOf(
            "Grid size trimmed to 1–4 columns; For you album sections restored to default square cards",
            "Sleep/favorite buttons and page dots on all 18 themes now slide with the cover",
            "Reworked queue gestures: swipe up to expand, two-stage swipe down to collapse",
        ),
    ),
    ChangelogEntry(
        version = "2.14.5",
        date = "2026-12-29",
        itemsZh = listOf(
            "歌曲 / 专辑 / 艺术家 / 歌单右上角改为两级菜单，艺术家可显示专辑艺术家",
            "修复歌词页切换时封面下移与底栏标签折行错位",
        ),
        itemsEn = listOf(
            "Songs / Albums / Artists / Playlists now use a two-level top-right menu; Artists can show album artists",
            "Fixed cover shifting down on the lyrics page and bottom-nav labels wrapping",
        ),
    ),
    ChangelogEntry(
        version = "2.14.4",
        date = "2026-12-29",
        itemsZh = listOf(
            "重做歌词页进度条跳转弹簧动效，高亮行落点回到视口 24%",
        ),
        itemsEn = listOf(
            "Reworked lyrics progress-bar seeking spring; focus line lands at 24% of the viewport",
        ),
    ),
    ChangelogEntry(
        version = "2.14.3",
        date = "2026-12-29",
        itemsZh = listOf(
            "修复大幅滑动歌词后滚入末尾空白、2 秒后才回正的问题",
        ),
        itemsEn = listOf(
            "Fixed lyrics scrolling into a blank tail after large swipes and only recovering after 2 seconds",
        ),
    ),
    ChangelogEntry(
        version = "2.14.1 / 2.14.2",
        date = "2026-12-29",
        itemsZh = listOf(
            "歌词页隐藏睡眠 / 收藏按钮与分页圆点；网格样式与排序移到各页右上角菜单",
            "歌单页新增卡片列表 / 双列网格样式",
        ),
        itemsEn = listOf(
            "Hid sleep/favorite buttons and page dots on the lyrics page; moved grid style and sorting to each page's top-right menu",
            "Added card list / two-column grid style to the Playlists page",
        ),
    ),
    ChangelogEntry(
        version = "2.14.0",
        date = "2026-12-29",
        itemsZh = listOf(
            "新增 18 套播放页主题、6 种封面样式、8 种切换动效与 7 款桌面小组件",
            "新增 AMOLED、Manrope 字体、自定义主色与 8 种语言",
        ),
        itemsEn = listOf(
            "Added 18 player themes, 6 cover styles, 8 cover transitions and 7 home-screen widgets",
            "Added AMOLED, Manrope font, custom accent colours and 8 languages",
        ),
    ),
)

/** 当前版本号大于上次已读版本号时，首次打开需要弹出更新日志（首次安装或更新后都触发）。 */
fun shouldShowChangelogOnLaunch(currentVersionCode: Int, lastSeenVersionCode: Int): Boolean =
    currentVersionCode > lastSeenVersionCode

/** 默认弹出时露出的屏高比例（约 60%），与播放队列弹层同一套折叠 / 展开手势。 */
private const val CHANGELOG_COLLAPSED_HEIGHT_FRACTION = 0.60f

/** 越过折叠高度后继续向下拖超过这段距离（或松手速度够快）就关闭弹层。 */
private val ChangelogDismissDrag = 64.dp

/** 视为「已完全展开」的进度阈值，与播放队列一致。 */
private const val CHANGELOG_EXPANDED_THRESHOLD = 0.995f

/**
 * 关于页的更新日志底部弹窗：手势与布局完全参考播放队列 [PlayQueueSheet]。
 *
 * - 不用 M3 ModalBottomSheet（它会铺满并顶到状态栏），而是自定义覆盖层：
 *   弹层本体从状态栏下沿铺到屏幕底部，通过向下位移露出不同高度，任何上拉都不会越过状态栏；
 * - 打开时停在约 60% 屏高，在弹层上向上滑实时跟手拉高到状态栏下沿（全屏但不盖通知栏）；
 * - 松手按拖动距离与速度决定展开 / 收回到 60%；展开态往下拖只收回到 60% 并停住，
 *   松手后再滑一次才滑出关闭（折叠时直接下拉则立即进入退出）；
 * - 展开后内容区才接管上下滚动（折叠时上滑优先把弹层拉起）；点遮罩、右上角关闭按钮或返回键都会收起。
 */
@Composable
fun ChangelogBottomSheet(onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val languageTag = AppLanguage.currentTag.value
    val useChinese = languageTag.startsWith("zh")
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat().coerceAtLeast(0f)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat().coerceAtLeast(0f)
    val dismissDragPx = with(density) { ChangelogDismissDrag.toPx() }
    var collapsedTopInsetPx by remember { mutableFloatStateOf(1f) }
    // 0 = 初始折叠高度（约 60% 屏高），1 = 全屏（顶部停在状态栏下沿）
    var progress by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var dragStartProgress by remember { mutableFloatStateOf(0f) }
    val velocityTracker = remember { VelocityTracker() }
    var exitDragPx by remember { mutableFloatStateOf(0f) }
    var pullingDown by remember { mutableStateOf(false) }
    var pullCanExit by remember { mutableStateOf(false) }
    var pullFromFling by remember { mutableStateOf(false) }
    var dragCanExit by remember { mutableStateOf(false) }
    var exitTargetPx by remember { mutableFloatStateOf(1f) }
    var enterFraction by remember { mutableFloatStateOf(0f) }
    var introJob by remember { mutableStateOf<Job?>(null) }
    var dismissRequested by remember { mutableStateOf(false) }
    var foldedBouncePx by remember { mutableFloatStateOf(0f) }
    var foldedBounceJob by remember { mutableStateOf<Job?>(null) }
    var scrollFlingJob by remember { mutableStateOf<Job?>(null) }

    fun settleTo(target: Float) {
        settleJob?.cancel()
        val safeTarget = target.coerceIn(0f, 1f)
        settleJob = scope.launch {
            if (exitDragPx > 0f) {
                animate(
                    initialValue = exitDragPx,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = 420f,
                        visibilityThreshold = 0.5f,
                    ),
                ) { value, _ ->
                    exitDragPx = value
                }
                progress = 0f
            } else {
                animate(
                    initialValue = progress,
                    targetValue = safeTarget,
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = 420f,
                        visibilityThreshold = 0.002f,
                    ),
                ) { value, _ ->
                    progress = value
                }
                progress = safeTarget
            }
        }
    }

    fun bounceFoldedSheet(downwardVelocityPxPerSec: Float) {
        if (downwardVelocityPxPerSec < 250f) return
        foldedBounceJob?.cancel()
        val settling = settleJob?.takeIf { it.isActive }
        val initialVelocity = downwardVelocityPxPerSec.coerceIn(0f, 1800f)
        foldedBounceJob = scope.launch {
            if (settling != null) {
                settling.join()
                if (settling.isCancelled) return@launch
            }
            animate(
                initialValue = 0f,
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = 0.42f,
                    stiffness = 260f,
                    visibilityThreshold = 0.5f,
                ),
            ) { value, _ ->
                foldedBouncePx = value
            }
            foldedBouncePx = 0f
        }
    }

    fun settleExpandedAndFlingScroll(upwardVelocityPxPerSec: Float) {
        settleTo(1f)
        val settling = settleJob?.takeIf { it.isActive }
        scrollFlingJob?.cancel()
        scrollFlingJob = scope.launch {
            if (settling != null) {
                settling.join()
                if (settling.isCancelled) return@launch
            }
            val decay = splineBasedDecay<Float>(density)
            var last = 0f
            AnimationState(
                initialValue = 0f,
                initialVelocity = upwardVelocityPxPerSec,
            ).animateDecay(decay) {
                val delta = value - last
                last = value
                val scrollDelta = -delta
                if (scrollState.dispatchRawDelta(scrollDelta) == 0f) cancelAnimation()
            }
        }
    }

    fun closeWithAnimation() {
        if (dismissRequested) return
        dismissRequested = true
        introJob?.cancel()
        enterFraction = 1f
        settleJob?.cancel()
        foldedBounceJob?.cancel()
        foldedBouncePx = 0f
        scrollFlingJob?.cancel()
        if (exitDragPx >= exitTargetPx) {
            onDismiss()
            return
        }
        scope.launch {
            animate(
                initialValue = exitDragPx,
                targetValue = exitTargetPx,
                animationSpec = tween(
                    durationMillis = 230,
                    easing = FastOutLinearInEasing,
                ),
            ) { value, _ ->
                exitDragPx = value
            }
            onDismiss()
        }
    }

    fun consumePullDown(availableY: Float, source: NestedScrollSource): Boolean {
        if (dismissRequested) return false
        if (availableY <= 0f) return false
        val fromUser = source == NestedScrollSource.UserInput
        if (fromUser && pullFromFling) {
            pullFromFling = false
            pullingDown = false
        }
        if (!fromUser) {
            if (progress < CHANGELOG_EXPANDED_THRESHOLD && !pullingDown) return false
            pullFromFling = true
        }
        val atTop = scrollState.value == 0
        if (!atTop) return false
        if (fromUser && !pullingDown) pullCanExit = progress <= 0.001f
        pullingDown = true
        val beforeProgress = progress
        val next = pullQueueDown(
            progress = progress,
            exitDragPx = exitDragPx,
            dragPx = availableY,
            collapsedTopInsetPx = collapsedTopInsetPx,
            exitTargetPx = exitTargetPx,
            allowExit = fromUser && pullCanExit,
        )
        if (next.progress != progress || next.exitDragPx != exitDragPx) settleJob?.cancel()
        progress = next.progress
        exitDragPx = next.exitDragPx
        if (!fromUser && beforeProgress > 0.001f && next.progress <= 0.001f) {
            bounceFoldedSheet(1100f)
        }
        return true
    }

    val pullDownToDismiss = remember(dismissDragPx, scrollState) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (dismissRequested) return Offset.Zero
                if (available.y > 0f) {
                    if (!consumePullDown(available.y, source)) return Offset.Zero
                    return Offset(0f, available.y)
                } else if (available.y < 0f && source == NestedScrollSource.UserInput) {
                    if (pullingDown && (exitDragPx > 0f || progress < CHANGELOG_EXPANDED_THRESHOLD)) {
                        var remaining = -available.y
                        val exitUse = minOf(remaining, exitDragPx)
                        exitDragPx -= exitUse
                        remaining -= exitUse
                        if (remaining > 0f) {
                            val need = (1f - progress) * collapsedTopInsetPx
                            val use = minOf(remaining, need)
                            progress = (progress + use / collapsedTopInsetPx)
                                .coerceIn(0f, 1f)
                            remaining -= use
                        }
                        val consumed = available.y + remaining
                        return Offset(0f, consumed)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dismissRequested) return Velocity.Zero
                val wasPulling = pullingDown
                val exitNow = exitDragPx
                val couldExit = pullCanExit
                pullingDown = false
                pullCanExit = false
                pullFromFling = false
                if (wasPulling && shouldDismissQueueOnRelease(exitNow, dismissDragPx, available.y)) {
                    closeWithAnimation()
                    return available
                }
                if (wasPulling && (exitNow > 0f || progress < CHANGELOG_EXPANDED_THRESHOLD)) {
                    settleTo(0f)
                    if (!couldExit && exitNow <= 0f && progress < CHANGELOG_EXPANDED_THRESHOLD) {
                        bounceFoldedSheet(available.y)
                    }
                    if (available.y > 0f) return available
                }
                return Velocity.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y <= 0f) return Offset.Zero
                return if (consumePullDown(available.y, source)) Offset(0f, available.y)
                else Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val wasPulling = pullingDown
                pullingDown = false
                pullCanExit = false
                pullFromFling = false
                if (wasPulling && exitDragPx <= 0f) {
                    val needsSettle = progress > 0.001f
                    settleTo(0f)
                    if (needsSettle) bounceFoldedSheet(700f)
                }
                return Velocity.Zero
            }
        }
    }

    BackHandler { closeWithAnimation() }

    LaunchedEffect(Unit) {
        introJob = scope.launch {
            animate(
                initialValue = enterFraction,
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = 380f,
                    visibilityThreshold = 0.002f,
                ),
            ) { value, _ ->
                enterFraction = value
            }
            enterFraction = 1f
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(21f)
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    scrollFlingJob?.cancel()
                    foldedBounceJob?.cancel()
                    foldedBouncePx = 0f
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        introJob?.cancel()
                        enterFraction = 1f
                        settleJob?.cancel()
                        scrollFlingJob?.cancel()
                        foldedBounceJob?.cancel()
                        foldedBouncePx = 0f
                        dragStartProgress = progress
                        dragCanExit = progress <= 0.001f
                        velocityTracker.resetTracking()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val now = change.uptimeMillis
                        velocityTracker.addPosition(now, change.position)
                        if (dragAmount < 0f) {
                            var remaining = -dragAmount
                            val exitUse = minOf(remaining, exitDragPx)
                            exitDragPx -= exitUse
                            remaining -= exitUse
                            if (remaining > 0f) {
                                val need = (1f - progress) * collapsedTopInsetPx
                                val use = minOf(remaining, need)
                                progress = (progress + use / collapsedTopInsetPx)
                                    .coerceIn(0f, 1f)
                                remaining -= use
                            }
                            if (remaining > 0f && progress >= CHANGELOG_EXPANDED_THRESHOLD) {
                                scrollState.dispatchRawDelta(remaining)
                            }
                        } else {
                            val next = pullQueueDown(
                                progress = progress,
                                exitDragPx = exitDragPx,
                                dragPx = dragAmount,
                                collapsedTopInsetPx = collapsedTopInsetPx,
                                exitTargetPx = exitTargetPx,
                                allowExit = dragCanExit,
                            )
                            if (next.progress != progress || next.exitDragPx != exitDragPx) {
                                settleJob?.cancel()
                            }
                            progress = next.progress
                            exitDragPx = next.exitDragPx
                        }
                    },
                    onDragEnd = {
                        val velocityY = velocityTracker.calculateVelocity().y
                        if (shouldDismissQueueOnRelease(exitDragPx, dismissDragPx, velocityY)) {
                            closeWithAnimation()
                        } else {
                            val target = when {
                                velocityY < -QUEUE_DISMISS_FLING_VELOCITY -> 1f
                                progress - dragStartProgress > 0.2f -> 1f
                                progress >= 0.5f -> 1f
                                else -> 0f
                            }
                            if (target == 1f && velocityY < -QUEUE_DISMISS_FLING_VELOCITY) {
                                settleExpandedAndFlingScroll(velocityY)
                            } else {
                                settleTo(target)
                                if (target == 0f && dragStartProgress > 0.001f && velocityY > 0f) {
                                    bounceFoldedSheet(velocityY)
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        settleTo(if (progress >= 0.5f) 1f else 0f)
                    },
                )
            },
    ) {
        val fullHeightPx = constraints.maxHeight.toFloat()
        val sheetHeightPx = (fullHeightPx - statusBarTopPx).coerceAtLeast(1f)
        val maxExitPx = (fullHeightPx - statusBarTopPx).coerceAtLeast(1f)
        SideEffect {
            exitTargetPx = maxExitPx
            collapsedTopInsetPx = (fullHeightPx * (1f - CHANGELOG_COLLAPSED_HEIGHT_FRACTION) -
                statusBarTopPx).coerceAtLeast(0f)
        }
        val baseTopPx = statusBarTopPx + (1f - progress) * collapsedTopInsetPx +
            exitDragPx + foldedBouncePx
        val introOffsetPx = (1f - enterFraction.coerceIn(0f, 1f)) *
            (fullHeightPx - baseTopPx).coerceAtLeast(0f)
        val sheetTopPx = baseTopPx + introOffsetPx
        val appearAlpha = ((1f - exitDragPx / maxExitPx).coerceIn(0f, 1f) *
            enterFraction.coerceIn(0f, 1f))

        val introReady = enterFraction >= 0.999f
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = (0.32f + 0.28f * progress) * appearAlpha))
                .pointerInput(introReady) {
                    if (introReady) {
                        detectTapGestures { closeWithAnimation() }
                    }
                },
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { sheetHeightPx.toDp() })
                .align(Alignment.TopStart)
                .offset { IntOffset(0, sheetTopPx.roundToInt()) }
                .nestedScroll(pullDownToDismiss),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 3.dp,
            shadowElevation = 14.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                ChangelogDragHandle()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "更新日志",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = ::closeWithAnimation) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(
                            state = scrollState,
                            enabled = progress >= CHANGELOG_EXPANDED_THRESHOLD || pullingDown,
                        )
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 6.dp,
                            bottom = 24.dp + with(density) { navBarBottomPx.toDp() },
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    changelogEntries.forEach { entry ->
                        ChangelogCard(entry, useChinese)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangelogDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
        )
    }
}

@Composable
private fun ChangelogCard(entry: ChangelogEntry, useChinese: Boolean) {
    val items = if (useChinese) entry.itemsZh else entry.itemsEn
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "v${entry.version}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = entry.date,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
