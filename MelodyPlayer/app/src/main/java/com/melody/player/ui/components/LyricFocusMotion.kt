package com.melody.player.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 歌词焦点行的跟随动效：每一行自己跑一条闭式弹簧去追布局位置。
 *
 * 参考实现来自 Kifranei/Halcyon（Apache License 2.0）的
 * app/src/main/java/com/ella/music/ui/player/ReferenceLyricMotion.kt，
 * 按其条款在此保留署名；本仓库整体以 GPL-3.0 分发。
 * 上游注释进一步注明：弹簧参数取自 Flamingo 的 t7.B0/A0，
 * Apple Music 的强调曲线取自 player.C / C3722i。
 *
 * 为什么要「布局瞬移 + 逐行弹簧」，而不是 animateScrollToItem：
 * LazyColumn 的滚动动画会把所有行当成一个刚性整块平移，
 * 而这里让布局直接跳到目标位置，再由每一行用自己的弹簧从旧位置追上来，
 * 按与焦点行的距离错峰启动，于是换行时出现自上而下的波浪。
 */

/** 焦点行过渡曲线：起步快、收尾极慢。Apple Music 的手感来源。 */
internal val LyricMotionEasing = CubicBezierEasing(.4f, .1f, 0f, 1f)

/**
 * 闭式弹簧：给定起点、初速度与终点，任意时刻的位置/速度都能直接算出来，
 * 不依赖逐帧积分，所以 60Hz / 120Hz 屏幕上的轨迹完全一致。
 * 重定向（target 变化）时把当前 position / velocity 传进来即可无缝接续，不会顿一下。
 */
internal class LyricRowSpring(
    private val start: Float,
    private val initialVelocity: Float,
    private val target: Float,
    mass: Float = .9f,
    damping: Float = 15f,
    stiffness: Float = 90f,
) {
    private val omega = sqrt(stiffness / mass)
    private val decay = -damping / (2f * mass)
    private val frequency = sqrt(max(0f, stiffness / mass - decay * decay))
    private val delta = target - start

    fun position(seconds: Float): Float {
        if (seconds <= 0f) return start
        if (frequency < .0001f) {
            return target - (delta + (omega * delta - initialVelocity) * seconds) * exp(-omega * seconds)
        }
        val b = (-decay * delta - initialVelocity) / frequency
        return target - (delta * cos(frequency * seconds) + b * sin(frequency * seconds)) * exp(decay * seconds)
    }

    fun velocity(seconds: Float): Float {
        val t = seconds.coerceAtLeast(0f)
        if (frequency < .0001f) {
            val b = omega * delta - initialVelocity
            return (omega * (delta + b * t) - b) * exp(-omega * t)
        }
        val b = (-decay * delta - initialVelocity) / frequency
        val c = cos(frequency * t)
        val s = sin(frequency * t)
        return (delta * frequency * s - b * frequency * c - decay * (delta * c + b * s)) * exp(decay * t)
    }
}

/**
 * 记录「最近一次自动纠位」的位移量。
 *
 * 自动纠位会把布局瞬间挪走，此刻才进入视口的行没有「上一帧位置」可用，
 * 它们会直接出现在终点位置、像凭空冒出来。把这次的位移量交给它们，
 * 让它们从「被骗出来的旧位置」开始追，就能和其余行一起弹进来。
 */
internal class LyricAutoScrollShift {
    private var deltaPx = 0f
    private var atNanos = 0L

    fun record(delta: Float) {
        deltaPx = delta
        atNanos = System.nanoTime()
    }

    /** 窗口期内返回上次的位移；手动滚动、普通布局变化都返回 0。 */
    fun recent(windowMs: Long = 250L): Float =
        if (atNanos != 0L && System.nanoTime() - atNanos <= windowMs * 1_000_000L) deltaPx else 0f
}

/**
 * 把焦点行对齐到焦点位所需的滚动增量（正数 = 内容继续向上滚）。
 *
 * `LazyListItemInfo.offset` 是相对内容区（不含 contentPadding）的偏移，
 * 而焦点位是从列表视口顶部开始算的；内容区顶部还隔着 [topContentPaddingPx]。
 * 所以焦点行的实际位置是 `topContentPaddingPx + itemOffsetPx`，增量必须按这个来算。
 * 如果直接拿 `itemOffsetPx - desiredFocusOffsetPx`，顶部内边距会被多算一次，
 * 焦点行就会停到大约两倍焦点位（视口中部偏下）的位置。
 */
internal fun lyricScrollDeltaPx(
    itemOffsetPx: Int,
    topContentPaddingPx: Float,
    desiredFocusOffsetPx: Float,
): Float = topContentPaddingPx + itemOffsetPx - desiredFocusOffsetPx

/**
 * 目标行还在视口外时，估算它距离焦点位还有多远（正数 = 还要继续向上滚）。
 *
 * 以第一个可见行的真实偏移为基准、按平均行高往后推。不能拿
 * `firstVisibleItemScrollOffset` 代替首个可见行的偏移：第一行已经部分滚出视口时
 * 那个值可能是 0，推出来的距离会多出好几百像素，整页弹簧就会把目标甩过头。
 * 估算只负责把目标带进视口，到位后还有一次短缓动按真实偏移精确收尾。
 */
internal fun lyricEstimatedDeltaPx(
    firstVisibleIndex: Int,
    firstVisibleOffsetPx: Int,
    averageItemSizePx: Float,
    targetIndex: Int,
): Float = firstVisibleOffsetPx + averageItemSizePx * (targetIndex - firstVisibleIndex)

/**
 * 歌曲尾部滚动距离不够时，自动定位后整张列表还需向上抬多少像素。
 *
 * 只影响绘制位置，不改变列表的滚动边界：已经滚到列表底（canScrollForward == false）
 * 且当前行仍在焦点位下方时，用这段位移补偿；还能继续往下滚、或者已经到位时都不抬。
 * 手动翻歌词期间调用方会把目标清零，所以不会把列表重新抬出大片空白。
 */
internal fun lyricEndLiftPx(canScrollForward: Boolean, residualPx: Float): Float =
    if (canScrollForward) 0f else residualPx.coerceAtLeast(0f)

/**
 * 焦点行一次跨过不止一行时，视为「跳转」：进度条/歌词行点击、改动歌词偏移等。
 * 跳转不做逐行波浪弹簧——多行同时追向相差几百像素的新位置，会在途中挤成一团；
 * 改由整页的过冲弹簧滚动来承担动画（见 NowPlayingScreen 的跳转分支）。
 */
internal fun isLyricFocusJump(previousIndex: Int, newIndex: Int): Boolean =
    previousIndex >= 0 && abs(newIndex - previousIndex) > 1

/**
 * 整页跳转弹簧的刚度：决定整体快慢。
 *
 * 用户反馈 0.2 秒的默认滚动「太快」、1 秒的缓动「还是太快，而且没有弹簧」；
 * 真弹簧按反馈依次取过 50 → 32 → 34 → 36，最终定为 36（以 1.0× 系统动画缩放为准）：
 * 大跨度跳转大约 0.8 秒冲到最远、约 1.3 秒回到目标附近，之后只剩很小的余摆，
 * 观感是有明显回弹的弹簧，既不是一闪而过，也不会慢得拖沓。
 * 周期与 √刚度 成反比：再调快慢只动这个常数，过冲比例与像素上限不变。
 */
internal const val LYRIC_JUMP_STIFFNESS = 36f

/** 短距离跳转的第一次过冲比例（10%：回弹更明显，又不会把行甩出屏幕）。 */
internal const val LYRIC_JUMP_OVERSHOOT_RATIO = 0.10f

/** 过冲的像素上限：跳得越远阻尼越大，长距离跳转不会把目标行甩到屏幕最顶上。 */
internal const val LYRIC_JUMP_MAX_OVERSHOOT_PX = 160f

/**
 * 整页跳转弹簧的阻尼比。
 *
 * 欠阻尼弹簧的第一次过冲比例是 `exp(-πζ / sqrt(1 - ζ²))`；这里反过来按
 * 「目标过冲量 = min(距离 × 10%, 160px)」求阻尼比：
 * 短距离跳转能看到明显的回弹，长距离跳转的过冲被限制在 160px 以内。
 * 过冲完全发生在整页平移上（滚到列表末尾后由视觉上抬承担），
 * 不会像逐行弹簧那样把相邻行挤到一起。
 */
internal fun lyricJumpDampingRatio(
    distancePx: Float,
    overshootRatio: Float = LYRIC_JUMP_OVERSHOOT_RATIO,
    maxOvershootPx: Float = LYRIC_JUMP_MAX_OVERSHOOT_PX,
): Float {
    val distance = abs(distancePx)
    if (distance < 1f) return 1f
    val ratio = minOf(overshootRatio, maxOvershootPx / distance).coerceIn(0.001f, 0.5f)
    val log = ln(ratio)
    return -log / sqrt((Math.PI * Math.PI).toFloat() + log * log)
}

/**
 * 单行的跟随动效。
 *
 * 关键点：`translationY` 只在绘制层里生效，绝不参与测量 ——
 * 否则每一帧都会触发 LazyColumn 重新排版，行距抖动、滚动卡顿。
 * 相减得到「视觉位置与布局位置的差」，布局一动，这个差就变成上一帧的偏移量，
 * 弹簧把它慢慢收到 0，视觉上就是平滑滑过去。
 *
 * @param targetY 该行当前的布局位置（由 LazyColumn 的 visibleItemsInfo 提供）
 * @param enabled 手动拖动或惯性滑动时为 false，此时直接跟随布局，不插值
 * @param distance 与焦点行的行距，决定错峰启动的延迟
 * @param maxTravelPx 超过这个位移量就不做动画（换歌、跳转），避免整页乱飞
 */
internal fun Modifier.lyricRowMotion(
    targetY: () -> Float?,
    enabled: Boolean,
    distance: Int,
    maxTravelPx: Float,
    enterShift: LyricAutoScrollShift? = null,
): Modifier = composed {
    var position by remember { mutableFloatStateOf(Float.NaN) }
    var velocity by remember { mutableFloatStateOf(0f) }
    val latestTarget by rememberUpdatedState(targetY)
    val latestDistance by rememberUpdatedState(distance)
    val latestMaxTravel by rememberUpdatedState(maxTravelPx)

    LaunchedEffect(enabled) {
        snapshotFlow { latestTarget() }.collectLatest { target ->
            if (target == null) return@collectLatest
            if (enabled && !position.isFinite()) {
                val shift = enterShift?.recent() ?: 0f
                if (shift != 0f && abs(shift) <= latestMaxTravel) {
                    position = target + shift
                    velocity = 0f
                }
            }
            if (!enabled || !position.isFinite() || abs(target - position) > latestMaxTravel) {
                position = target
                velocity = 0f
                return@collectLatest
            }
            if (abs(target - position) < .1f && abs(velocity) < .1f) return@collectLatest
            // 离焦点行越远，起步越晚：一次换行就是一道自上而下的波浪。
            delay(latestDistance.coerceIn(0, 6) * LYRIC_STAGGER_MS)
            val motion = LyricRowSpring(position, velocity, target)
            val start = withFrameNanos { it }
            do {
                val elapsed = withFrameNanos { (it - start) / 1_000_000_000f }
                position = motion.position(elapsed)
                velocity = motion.velocity(elapsed)
            } while (abs(position - target) > .1f || abs(velocity) > .1f)
            position = target
            velocity = 0f
        }
    }

    graphicsLayer {
        val target = latestTarget()
        // 不要把 target == null 当成“隐藏”：快速拖动时，新进入视口的行会短暂
        // 来不及出现在 layoutInfo.visibleItemsInfo 里（手指还在拖）。以前这里写
        // alpha = 0，导致下半屏歌词整片消失、松手后才重新出现。行若不在视口里
        // 本来就不会被绘制；在视口里时最多只是暂时没有参与弹簧插值，按布局位置
        // 正常显示即可。
        alpha = 1f
        translationY = if (enabled && target != null && position.isFinite() && abs(position - target) <= maxTravelPx) {
            position - target
        } else {
            0f
        }
    }
}

// ---------------------------------------------------------------- 视觉层级

/** 焦点行在视口中的纵向位置：视口高度的 24%，不用正中。 */
internal const val LYRIC_FOCUS_OFFSET_RATIO = 0.24f

/** 每远一行延后多少毫秒启动弹簧。 */
internal const val LYRIC_STAGGER_MS = 30L

/** 焦点行缩放（与上游一致：焦点行不放大，只把其它行缩小）。 */
internal const val LYRIC_FOCUS_SCALE = 1f
internal const val LYRIC_IDLE_SCALE = 0.98f
internal const val LYRIC_MOTION_MS = 450

/** 非焦点行透明度：从 0.24 起，每远一行减 0.025，最低 0.13。 */
internal const val LYRIC_ALPHA_NEAR = 0.24f
internal const val LYRIC_ALPHA_STEP = 0.025f
internal const val LYRIC_ALPHA_FLOOR = 0.13f

/** 距焦点行 2 行以内不模糊，再远按 (2 + 距离) × 百分比 递增。 */
internal const val LYRIC_BLUR_MIN_DISTANCE = 2

/** 非焦点行的透明度。 */
internal fun lyricLineAlpha(distance: Int, focused: Boolean): Float =
    if (focused) 1f
    else (LYRIC_ALPHA_NEAR - abs(distance) * LYRIC_ALPHA_STEP).coerceAtLeast(LYRIC_ALPHA_FLOOR)

/** 非焦点行的模糊半径（dp）；0 表示不模糊。 */
internal fun lyricLineBlurDp(distance: Int, percent: Int): Float {
    val d = abs(distance)
    if (d < LYRIC_BLUR_MIN_DISTANCE || percent <= 0) return 0f
    return (2 + d) * (percent.coerceIn(0, 100) / 100f)
}

/** 顶部内边距 = 焦点位置，让第一行也能停在与其余行相同的高度。 */
internal fun lyricFocusOffsetPx(
    viewportPx: Float,
    minTopPx: Float,
    ratio: Float = LYRIC_FOCUS_OFFSET_RATIO,
): Float = maxOf(minTopPx, viewportPx * ratio.coerceIn(0f, 1f))

/**
 * 歌词列表底部内边距。
 *
 * 以前这里会预留 `viewportPx - focusOffsetPx - trailingLinePx`（约四分之三屏），
 * 好让最后一行也能顶到 24% 的焦点位。但这同时让列表末尾存在一大片纯空白：
 * 大幅上滑/甩动时列表会冲进空白区，屏幕上只剩一两行歌词（甚至全空），
 * 松手两秒后自动回正才重新出现。现在只保留最小底部留白，末尾几行停在底部附近；
 * 上方正常行仍照旧定位到焦点位，换行的错峰弹簧也不受影响。
 */
internal fun lyricBottomPaddingPx(minBottomPx: Float): Float = maxOf(0f, minBottomPx)
