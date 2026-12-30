package com.melody.player.ui.theme

import android.Manifest
import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.melody.player.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * 品牌基线配色（Material 3 默认紫色系），
 * 在 Android 12+ 且开启「动态取色」时会被壁纸取色结果替换。
 * 作为 internal 暴露给纯函数与单元测试，也是所有配色来源的最后一级回退。
 */
internal val LightScheme = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF625B71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1D192B),
    tertiary = Color(0xFF7D5260),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E4),
    onTertiaryContainer = Color(0xFF31111D),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    background = Color(0xFFFFFBFE),
    onBackground = Color(0xFF1C1B1F),
    surface = Color(0xFFFFFBFE),
    onSurface = Color(0xFF1C1B1F),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFF49454F),
    outline = Color(0xFF79747E),
    outlineVariant = Color(0xFFCAC4D0),
)

internal val DarkScheme = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCCC2DC),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFEFB8C8),
    onTertiary = Color(0xFF492532),
    tertiaryContainer = Color(0xFF633B48),
    onTertiaryContainer = Color(0xFFFFD8E4),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E0E9),
    surfaceVariant = Color(0xFF49454F),
    onSurfaceVariant = Color(0xFFCAC4D0),
    outline = Color(0xFF938F99),
    outlineVariant = Color(0xFF49454F),
)

/**
 * Melody 主题入口。
 *
 * 配色来源优先级（从高到低；上一级不可用/尚未就绪时自动回退下一级）：
 * 1. [adaptiveColorApp]：整个 App 的主色跟随当前播放歌曲的封面主色（异步提取、缓存、防抖）；
 *    没有正在播放的歌曲、封面不存在或提取失败时回退下一级。NowPlaying 自身的封面色
 *    仍由 `rememberRetroColors` 独立计算，不受本开关影响。
 * 2. [accentColor] != 0：用户显式选择的自定义主色；显式选择优先于壁纸取色与 Material You。
 * 3. [wallpaperAccent]：从系统壁纸提取的强调色（异步、缓存；取不到时回退下一级）。
 * 4. [dynamicColor] 且 Android 12+：Material You 动态取色。
 * 5. 内置基线 [LightScheme] / [DarkScheme]。
 *
 * 其余开关：
 * - [amoledBlack]：仅深色模式生效，背景/表面纯黑（#000000）、surfaceContainer 系列近黑；
 *   浅色模式与关闭时完全无影响。
 * - [desaturatedColor]：仅深色模式生效，降低 primary/secondary/tertiary 及其容器的饱和度；
 *   浅色模式与关闭时完全无影响。
 * - [useManropeFont]：开启时把 Material3 全部文字样式换成 Manrope 字体，关闭时用系统默认。
 *
 * 默认参数（全部关闭、[accentColor] = 0、[dynamicColor] = true）下配色仍走原来的
 * 动态取色/基线分支，字体为系统默认，外观与改造前一致。
 * 封面/壁纸取色全部在 IO 线程异步进行，首帧先用缓存或回退配色，不阻塞组合、不会闪白。
 */
@Composable
fun MelodyTheme(
    themeMode: Int = SettingsRepository.THEME_SYSTEM,
    dynamicColor: Boolean = true,
    amoledBlack: Boolean = false,
    useManropeFont: Boolean = false,
    accentColor: Int = 0,
    wallpaperAccent: Boolean = false,
    desaturatedColor: Boolean = false,
    adaptiveColorApp: Boolean = false,
    coverAlbumId: Long = 0L,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        SettingsRepository.THEME_LIGHT -> false
        SettingsRepository.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val appContext = context.applicationContext

    // ---- 全应用封面取色：首帧用缓存/上一张的颜色，后台提取，失败为 null 自动回退 ----
    val coverAccent by produceState<Color?>(
        initialValue = if (adaptiveColorApp) CoverAccentCache.peek(coverAlbumId) else null,
        adaptiveColorApp,
        coverAlbumId,
    ) {
        if (!adaptiveColorApp || coverAlbumId == 0L) {
            value = null
            return@produceState
        }
        val cached = CoverAccentCache.peek(coverAlbumId)
        if (cached != null) {
            value = cached
            return@produceState
        }
        // 防抖：快速连续切歌时只提取停留超过阈值的封面。
        // 提取期间保留上一张封面的颜色（produceState 的 value 不会因 key 变化重置），避免先闪回基线色。
        delay(COVER_ACCENT_DEBOUNCE_MS)
        val extracted = withContext(Dispatchers.IO) {
            runCatching { extractArtworkAccent(appContext, coverAlbumId) }.getOrNull()
        }
        if (extracted != null) CoverAccentCache.put(coverAlbumId, extracted)
        value = extracted
    }

    // ---- 壁纸取色：与封面取色一样异步读取，取不到为 null 自动回退 ----
    val wallpaperAccentColor by produceState<Color?>(
        initialValue = if (wallpaperAccent) WallpaperAccentCache.peek() else null,
        wallpaperAccent,
    ) {
        if (!wallpaperAccent) {
            value = null
            return@produceState
        }
        val cached = WallpaperAccentCache.peek()
        if (cached != null) {
            value = cached
            return@produceState
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching { extractWallpaperAccent(appContext) }.getOrNull()
        }
        if (extracted != null) WallpaperAccentCache.put(extracted)
        value = extracted
    }

    val cover = coverAccent
    val wallpaper = wallpaperAccentColor
    // 配色来源优先级解析（见 KDoc）。整段计算放在 remember 里，键都是按值比较的稳定类型：
    // ColorScheme 没有重写 equals（按实例比较），如果每次重组都新建实例，会让 LocalColorScheme
    // 被判定为变化、整棵树跟着无谓重组；remember 后同一组输入始终复用同一个实例。
    val colorScheme = remember(
        context,
        darkTheme,
        dynamicColor,
        amoledBlack,
        desaturatedColor,
        accentColor,
        wallpaperAccent,
        wallpaper,
        adaptiveColorApp,
        cover,
    ) {
        val baseScheme = when {
            // 1) 整个 App 跟随当前封面主色（未就绪/失败时继续往下回退）
            adaptiveColorApp && cover != null -> colorSchemeFromAccent(cover, darkTheme)
            // 2) 自定义主色：显式选择优先于壁纸与 Material You
            accentColor != 0 -> colorSchemeFromAccent(Color(accentColor), darkTheme)
            // 3) 壁纸取色
            wallpaperAccent && wallpaper != null -> colorSchemeFromAccent(wallpaper, darkTheme)
            // 4) Material You 动态取色（Android 12+）
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            // 5) 基线配色
            darkTheme -> DarkScheme
            else -> LightScheme
        }
        finalizeColorScheme(
            scheme = baseScheme,
            darkTheme = darkTheme,
            amoledBlack = amoledBlack,
            desaturatedColor = desaturatedColor,
        )
    }

    val typography = remember(useManropeFont) { buildAppTypography(useManropeFont) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity() ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// ============================================================================
// 取色缓存与系统壁纸读取（仅副作用；纯逻辑见文件末尾，可做 JVM 单元测试）
// ============================================================================

/** 切歌防抖窗口：连续跳过歌曲时只对停留超过该时长的封面取色。 */
private const val COVER_ACCENT_DEBOUNCE_MS = 250L

/** 壁纸位图上限，超过则放弃 Palette 提取（交给系统壁纸主色或回退）。 */
private const val MAX_WALLPAPER_BYTES = 32 * 1024 * 1024

/** 壁纸采样解码时的最小宽度阈值。 */
private const val WALLPAPER_MIN_WIDTH = 128

/**
 * 全应用封面主色的进程内 LRU 缓存。
 * 只缓存成功结果；取不到封面时不缓存，等在线封面补全落盘后还能重新提取。
 */
private object CoverAccentCache {
    private const val MAX_ENTRIES = 32

    private val entries = object : LinkedHashMap<Long, Color>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Color>?): Boolean =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun peek(albumId: Long): Color? = entries[albumId]

    @Synchronized
    fun put(albumId: Long, color: Color) {
        entries[albumId] = color
    }
}

/** 壁纸强调色的进程内缓存（只缓存成功结果，进程重启或重新开启开关时重新读取）。 */
private object WallpaperAccentCache {
    @Volatile
    private var cached: Color? = null

    fun peek(): Color? = cached

    fun put(color: Color) {
        cached = color
    }
}

/**
 * 从系统壁纸提取强调色，失败返回 null（由主题回退到下一级配色来源）。
 *
 * 读取顺序：
 * 1. Android 12 及以下且已授予读取外部存储权限时，用 [WallpaperManager] 读取壁纸位图，
 *    复用 RetroColors 的 Palette 取色规则（与封面取色同一套 swatch 优先级）；
 * 2. 回退到 API 27+ 系统预提取的壁纸主色 [WallpaperManager.getWallpaperColors]
 *    （无需权限，与 RetroMusicPlayer 上游的壁纸取色实现一致）；
 * 3. 都不可用则返回 null。
 */
private fun extractWallpaperAccent(context: Context): Color? {
    val canReadBitmap = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED
    if (canReadBitmap) {
        val bytes = readWallpaperBytes(context)
        if (bytes != null) {
            val paletteAccent = extractPaletteAccent(bytes, minWidth = WALLPAPER_MIN_WIDTH)
            if (paletteAccent != null) return paletteAccent
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        val systemColor = runCatching {
            WallpaperManager.getInstance(context)
                .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?.primaryColor
                ?.toArgb()
        }.getOrNull()
        if (systemColor != null && systemColor != 0) return Color(systemColor)
    }
    return null
}

/** 通过 WallpaperManager 读取系统壁纸文件字节；无权限/无壁纸/IO 异常都返回 null。 */
private fun readWallpaperBytes(context: Context): ByteArray? {
    val manager = WallpaperManager.getInstance(context)
    val descriptor = runCatching {
        manager.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)
    }.getOrNull() ?: return null
    return runCatching {
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
            input.readBytes().takeIf { bytes ->
                bytes.isNotEmpty() && bytes.size <= MAX_WALLPAPER_BYTES
            }
        }
    }.getOrNull()
}

// ============================================================================
// 纯颜色派生逻辑（无 Android 依赖，ThemeColorLogicTest 直接覆盖）
// ============================================================================

/** 深色模式降饱和强度：保留约 62% 的饱和度（Material 深色配色建议适度降饱和）。 */
internal const val DESATURATION_AMOUNT = 0.38f

/**
 * 亮度目标的安全余量：Color 最终会量化到 8 位 sRGB 通道，亮度最多会产生约 0.0045 的
 * 舍入误差；把目标往区间内侧收 0.006，保证量化后的颜色仍落在目标区间内。
 */
private const val LUMINANCE_SAFETY_MARGIN = 0.006f

// 各角色目标相对亮度区间（WCAG 相对亮度，0..1）。
// 浅色主题主色必须足够深（白字对比度 >= 4.5），深色主题主色必须足够亮（深字与深底都可读）。
private const val LIGHT_ACCENT_MIN = 0.06f
private const val LIGHT_ACCENT_MAX = 0.12f
private const val DARK_ACCENT_MIN = 0.45f
private const val DARK_ACCENT_MAX = 0.68f
private const val LIGHT_CONTAINER_MIN = 0.58f
private const val LIGHT_CONTAINER_MAX = 0.78f
private const val DARK_CONTAINER_MIN = 0.055f
private const val DARK_CONTAINER_MAX = 0.10f
private const val LIGHT_ON_CONTAINER_MIN = 0.01f
private const val LIGHT_ON_CONTAINER_MAX = 0.04f
private const val DARK_ON_CONTAINER_MIN = 0.68f
private const val DARK_ON_CONTAINER_MAX = 0.82f

// 由种子色派生各角色的饱和度系数（贴近 Material 的 primary / secondary / tertiary 关系）。
private const val SECONDARY_SATURATION = 0.31f
private const val TERTIARY_HUE_SHIFT = 60f
private const val TERTIARY_SATURATION = 0.60f

// 容器与容器内前景的饱和度系数：浅色主题的容器是高明度粉彩（HSL 饱和度较高），
// 深色主题的容器更收敛；数值参考 Material3 基线配色里各角色的相对关系。
private const val LIGHT_PRIMARY_CONTAINER_SATURATION = 2.5f
private const val LIGHT_SECONDARY_CONTAINER_SATURATION = 1.9f
private const val LIGHT_TERTIARY_CONTAINER_SATURATION = 2.5f
private const val DARK_PRIMARY_CONTAINER_SATURATION = 1.25f
private const val DARK_SECONDARY_CONTAINER_SATURATION = 0.45f
private const val DARK_TERTIARY_CONTAINER_SATURATION = 0.75f
private const val LIGHT_PRIMARY_ON_CONTAINER_SATURATION = 1.7f
private const val LIGHT_SECONDARY_ON_CONTAINER_SATURATION = 0.35f
private const val LIGHT_TERTIARY_ON_CONTAINER_SATURATION = 0.5f
private const val DARK_PRIMARY_ON_CONTAINER_SATURATION = 2.0f
private const val DARK_SECONDARY_ON_CONTAINER_SATURATION = 1.9f
private const val DARK_TERTIARY_ON_CONTAINER_SATURATION = 2.0f

/** HSL 颜色（hue 0..360，saturation/lightness/alpha 0..1）。 */
internal data class HslColor(
    val hue: Float,
    val saturation: Float,
    val lightness: Float,
    val alpha: Float = 1f,
)

/** RGB → HSL。 */
internal fun Color.toHsl(): HslColor {
    val r = red
    val g = green
    val b = blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val lightness = (max + min) / 2f
    val delta = max - min
    if (delta == 0f) return HslColor(0f, 0f, lightness.coerceIn(0f, 1f), alpha)
    val saturation = (delta / (1f - abs(2f * lightness - 1f))).coerceIn(0f, 1f)
    val rawHue = when (max) {
        r -> 60f * (((g - b) / delta) % 6f)
        g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    return HslColor((rawHue + 360f) % 360f, saturation, lightness.coerceIn(0f, 1f), alpha)
}

/** HSL → RGB（sRGB 色域）。 */
internal fun hslColor(
    hue: Float,
    saturation: Float,
    lightness: Float,
    alpha: Float = 1f,
): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r1 + m, g1 + m, b1 + m, alpha.coerceIn(0f, 1f))
}

/**
 * 降低饱和度：保持色相不变，把 HSL 饱和度乘以 `1 - amount`，再微调 HSL 明度让
 * 相对亮度（感知亮度）回到原值。
 *
 * 之所以不直接保留 HSL 明度：HSL 明度不等于感知亮度，降低饱和度会让深紫等颜色变亮、
 * 让黄绿等颜色变暗，从而改变文字与背景的对比度；锁住相对亮度后，降饱和只改变鲜艳程度，
 * 不影响可读性。amount <= 0 原样返回，amount >= 1 得到同亮度的灰色，灰色本身不变。
 */
internal fun desaturate(color: Color, amount: Float): Color {
    if (amount <= 0f) return color
    val hsl = color.toHsl()
    val factor = 1f - amount.coerceIn(0f, 1f)
    val newSaturation = hsl.saturation * factor
    if (newSaturation == hsl.saturation) return color
    // 相对亮度随 HSL 明度单调递增，用二分法找回原始相对亮度。
    val targetLuminance = color.luminance()
    var low = 0f
    var high = 1f
    repeat(24) {
        val mid = (low + high) / 2f
        if (hslColor(hsl.hue, newSaturation, mid).luminance() < targetLuminance) low = mid else high = mid
    }
    return hslColor(hsl.hue, newSaturation, (low + high) / 2f, hsl.alpha)
}

/**
 * 保持色相/饱和度/透明度不变，调整 HSL 明度使相对亮度落入 [minLuminance, maxLuminance]；
 * 已在区间内则原样返回。固定色相与饱和度时相对亮度随 HSL 明度单调递增，用二分法求解。
 */
internal fun withTargetLuminance(color: Color, minLuminance: Float, maxLuminance: Float): Color {
    val current = color.luminance()
    if (current in minLuminance..maxLuminance) return color
    // 往区间内侧收一点，抵消 8 位量化误差，确保结果真正落在 [minLuminance, maxLuminance] 内。
    val margin = minOf(LUMINANCE_SAFETY_MARGIN, (maxLuminance - minLuminance) / 2f)
    val target = if (current < minLuminance) minLuminance + margin else maxLuminance - margin
    val hsl = color.toHsl()
    var low = 0f
    var high = 1f
    repeat(24) {
        val mid = (low + high) / 2f
        if (hslColor(hsl.hue, hsl.saturation, mid).luminance() < target) low = mid else high = mid
    }
    return hslColor(hsl.hue, hsl.saturation, (low + high) / 2f, hsl.alpha)
}

/**
 * 由 ARGB 自定义主色生成协调的完整配色；`argb == 0` 表示不覆盖，返回 null。
 * alpha 通道会被忽略（按不透明色处理）。
 */
internal fun colorSchemeFromAccent(argb: Int, darkTheme: Boolean): ColorScheme? {
    if (argb == 0) return null
    return colorSchemeFromAccent(Color(argb), darkTheme)
}

/**
 * 由种子色生成浅色/深色配色：只重写 primary/secondary/tertiary 及其容器、
 * inversePrimary 与 surfaceTint，背景/表面/错误色沿用 Material3 基线，保持整体协调。
 *
 * 各角色先按种子色的色相与饱和度生成，再通过 [withTargetLuminance] 收敛到目标亮度区间，
 * 从而保证主色上的 on* 文字、主色作为文字落在表面上的对比度均不低于约 4.5:1。
 */
internal fun colorSchemeFromAccent(accent: Color, darkTheme: Boolean): ColorScheme {
    val base = if (darkTheme) DarkScheme else LightScheme
    // 忽略 alpha；HSL 的色相/饱和度取自种子色本身，明度只作为调节起点。
    val seed = accent.copy(alpha = 1f).toHsl()
    val hue = seed.hue
    val saturation = seed.saturation

    val primary = accentTone(hue, saturation, seed.lightness, darkTheme)
    val onPrimary = onAccentTone(primary, hue, saturation * 0.8f)

    val secondarySaturation = saturation * SECONDARY_SATURATION
    val secondary = accentTone(hue, secondarySaturation, seed.lightness, darkTheme)
    val onSecondary = onAccentTone(secondary, hue, secondarySaturation * 0.8f)

    val tertiaryHue = hue + TERTIARY_HUE_SHIFT
    val tertiarySaturation = saturation * TERTIARY_SATURATION
    val tertiary = accentTone(tertiaryHue, tertiarySaturation, seed.lightness, darkTheme)
    val onTertiary = onAccentTone(tertiary, tertiaryHue, tertiarySaturation * 0.8f)

    val primaryContainer = containerTone(
        hue,
        saturation * if (darkTheme) DARK_PRIMARY_CONTAINER_SATURATION else LIGHT_PRIMARY_CONTAINER_SATURATION,
        darkTheme,
    )
    val onPrimaryContainer = onContainerTone(
        hue,
        saturation * if (darkTheme) DARK_PRIMARY_ON_CONTAINER_SATURATION else LIGHT_PRIMARY_ON_CONTAINER_SATURATION,
        darkTheme,
    )
    val secondaryContainer = containerTone(
        hue,
        saturation * if (darkTheme) DARK_SECONDARY_CONTAINER_SATURATION else LIGHT_SECONDARY_CONTAINER_SATURATION,
        darkTheme,
    )
    val onSecondaryContainer = onContainerTone(
        hue,
        saturation * if (darkTheme) DARK_SECONDARY_ON_CONTAINER_SATURATION else LIGHT_SECONDARY_ON_CONTAINER_SATURATION,
        darkTheme,
    )
    val tertiaryContainer = containerTone(
        tertiaryHue,
        saturation * if (darkTheme) DARK_TERTIARY_CONTAINER_SATURATION else LIGHT_TERTIARY_CONTAINER_SATURATION,
        darkTheme,
    )
    val onTertiaryContainer = onContainerTone(
        tertiaryHue,
        saturation * if (darkTheme) DARK_TERTIARY_ON_CONTAINER_SATURATION else LIGHT_TERTIARY_ON_CONTAINER_SATURATION,
        darkTheme,
    )

    // inversePrimary：浅色主题里配深色 inverseSurface 的亮色；深色主题里配浅色 inverseSurface 的深色。
    val inversePrimary = if (darkTheme) {
        accentTone(hue, saturation * 0.9f, seed.lightness, darkTheme = false)
    } else {
        withTargetLuminance(hslColor(hue, saturation * 0.9f, seed.lightness), 0.42f, 0.62f)
    }

    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        inversePrimary = inversePrimary,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        surfaceTint = primary,
    )
}

/** 主色/次色/第三色的色调：浅色主题压深、深色主题提亮，保证与前景/表面都有足够对比。 */
private fun accentTone(hue: Float, saturation: Float, lightness: Float, darkTheme: Boolean): Color =
    if (darkTheme) {
        withTargetLuminance(hslColor(hue, saturation, lightness), DARK_ACCENT_MIN, DARK_ACCENT_MAX)
    } else {
        withTargetLuminance(hslColor(hue, saturation, lightness), LIGHT_ACCENT_MIN, LIGHT_ACCENT_MAX)
    }

/**
 * 主色/次色/第三色上的前景色：亮底用同色系深色调，暗底用白色。
 * 阈值 0.30 把上面两套目标区间（浅色 <= 0.12、深色 >= 0.45）明确分开，不会出现
 * 白字落在中等亮度主色上的低对比情况。
 */
private fun onAccentTone(background: Color, hue: Float, saturation: Float): Color =
    if (background.luminance() > 0.30f) {
        withTargetLuminance(hslColor(hue, saturation, 0.2f), 0f, 0.03f)
    } else {
        Color.White
    }

/** 容器色：浅色主题为高明度粉彩，深色主题为低明度深色调。 */
private fun containerTone(hue: Float, saturation: Float, darkTheme: Boolean): Color =
    if (darkTheme) {
        withTargetLuminance(
            hslColor(hue, saturation, 0.35f),
            DARK_CONTAINER_MIN,
            DARK_CONTAINER_MAX,
        )
    } else {
        withTargetLuminance(
            hslColor(hue, saturation, 0.9f),
            LIGHT_CONTAINER_MIN,
            LIGHT_CONTAINER_MAX,
        )
    }

/** 容器内前景色：浅色主题用深色调，深色主题用亮色调。 */
private fun onContainerTone(hue: Float, saturation: Float, darkTheme: Boolean): Color =
    if (darkTheme) {
        withTargetLuminance(
            hslColor(hue, saturation, 0.9f),
            DARK_ON_CONTAINER_MIN,
            DARK_ON_CONTAINER_MAX,
        )
    } else {
        withTargetLuminance(
            hslColor(hue, saturation, 0.14f),
            LIGHT_ON_CONTAINER_MIN,
            LIGHT_ON_CONTAINER_MAX,
        )
    }

/**
 * 深色模式降饱和：降低 primary/secondary/tertiary 及其容器、inversePrimary、surfaceTint
 * 的饱和度；[desaturate] 会锁住相对亮度，且 on* 前景、背景/表面与错误色保持不变，
 * 因此文字对比度不会因降饱和而下降。
 */
internal fun applyDesaturation(
    scheme: ColorScheme,
    amount: Float = DESATURATION_AMOUNT,
): ColorScheme = scheme.copy(
    primary = desaturate(scheme.primary, amount),
    primaryContainer = desaturate(scheme.primaryContainer, amount),
    inversePrimary = desaturate(scheme.inversePrimary, amount),
    secondary = desaturate(scheme.secondary, amount),
    secondaryContainer = desaturate(scheme.secondaryContainer, amount),
    tertiary = desaturate(scheme.tertiary, amount),
    tertiaryContainer = desaturate(scheme.tertiaryContainer, amount),
    surfaceTint = desaturate(scheme.surfaceTint, amount),
)

/** AMOLED 专用的近黑容器色阶（保持可区分的层级，同时尽量省电）。 */
private val AmoledSurfaceContainerLow = Color(0xFF060606)
private val AmoledSurfaceContainer = Color(0xFF0C0C0C)
private val AmoledSurfaceContainerHigh = Color(0xFF131313)
private val AmoledSurfaceContainerHighest = Color(0xFF1A1A1A)
private val AmoledSurfaceBright = Color(0xFF1F1F1F)
private val AmoledSurfaceVariant = Color(0xFF1C1C1C)
private val AmoledOutlineVariant = Color(0xFF2C2C2C)

/**
 * AMOLED 纯黑：background/surface 等用 #000000，surfaceContainer 系列用 0x06~0x1A 近黑。
 * onBackground/onSurface/onSurfaceVariant/outline 沿用原配色（在纯黑上对比度 > 10:1），
 * 保证可读；surfaceTint 设为黑色，避免 tonalElevation 在纯黑表面上叠出彩色蒙层。
 * 只应由深色主题调用（浅色主题不调用）。
 */
internal fun applyAmoledBlack(scheme: ColorScheme): ColorScheme = scheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = AmoledSurfaceContainerLow,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = AmoledSurfaceContainerHighest,
    surfaceBright = AmoledSurfaceBright,
    surfaceVariant = AmoledSurfaceVariant,
    outlineVariant = AmoledOutlineVariant,
    surfaceTint = Color.Black,
    scrim = Color.Black,
)

/**
 * 在选中基础配色之后统一套用深色专属变换：
 * - [amoledBlack]：纯黑表面；
 * - [desaturatedColor]：降低强调色饱和度。
 * 浅色主题下两个开关都无效，原样返回同一个 scheme（默认/浅色外观完全不变）。
 */
internal fun finalizeColorScheme(
    scheme: ColorScheme,
    darkTheme: Boolean,
    amoledBlack: Boolean,
    desaturatedColor: Boolean,
): ColorScheme {
    if (!darkTheme) return scheme
    var result = scheme
    if (desaturatedColor) result = applyDesaturation(result)
    if (amoledBlack) result = applyAmoledBlack(result)
    return result
}
