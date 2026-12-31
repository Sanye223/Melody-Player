package com.melody.player.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import com.melody.player.data.ArtworkStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 由专辑封面提取出来的配色（Retro 风格的核心）：
 * 播放页的整屏渐变、进度条、播放按钮、迷你播放器背景都取自封面的主色。
 */
data class RetroColors(
    /** 强调色：进度条、播放按钮底、当前歌词。 */
    val accent: Color,
    /** 强调色上的前景色。 */
    val onAccent: Color,
    /** 播放页渐变：顶部。 */
    val gradientTop: Color,
    /** 播放页渐变：中部。 */
    val gradientMiddle: Color,
    /** 播放页渐变：底部（回到 surface）。 */
    val gradientBottom: Color,
    /** 迷你播放器背景。 */
    val miniBackground: Color,
    val onMini: Color,
    val onMiniSecondary: Color,
)

/** 已提取过的封面主色缓存上限：超过后清空重来，避免长期占用内存。 */
private const val ARTWORK_ACCENT_CACHE_MAX = 256

/** 已提取过的封面主色：再次播到同一张专辑时立即命中，不用等异步取色。 */
private val artworkAccentCache = mutableMapOf<Long, Color>()

/**
 * 最近一次成功取到的封面主色。换歌时新页面实例还没有自己的取色结果，
 * 先沿用上一次的颜色，避免迷你播放器先闪一帧默认色。
 */
private var lastExtractedAccent: Color? = null

/** 预先提取并缓存 [albumId] 的封面主色（IO 线程执行，失败时什么也不做）。 */
internal suspend fun preloadArtworkAccent(context: Context, albumId: Long) {
    if (albumId == 0L || artworkAccentCache.containsKey(albumId)) return
    val result = withContext(Dispatchers.IO) { extractArtworkAccent(context, albumId) } ?: return
    if (artworkAccentCache.size >= ARTWORK_ACCENT_CACHE_MAX) artworkAccentCache.clear()
    artworkAccentCache[albumId] = result
    lastExtractedAccent = result
}

@Composable
fun rememberRetroColors(albumId: Long): RetroColors {
    val context = LocalContext.current
    val surface = MaterialTheme.colorScheme.surface
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    val fallbackAccent = MaterialTheme.colorScheme.primary
    val dark = surface.luminance() < 0.35f

    val fallback = remember(fallbackAccent, surface, container, dark) {
        buildRetroColors(fallbackAccent, surface, container, dark)
    }
    // 取色还没回来时先用中性色铺底，不能闪主题的蓝色
    val loadingFallback = remember(surface, container, dark) {
        buildRetroColors(container, surface, container, dark)
    }
    val cached = artworkAccentCache[albumId]
    var extracted by remember(albumId) { mutableStateOf(cached) }
    var loaded by remember(albumId) { mutableStateOf(cached != null || albumId <= 0L) }

    LaunchedEffect(albumId, dark) {
        if (albumId <= 0L) {
            loaded = true
            return@LaunchedEffect
        }
        val hit = artworkAccentCache[albumId]
        if (hit != null) {
            extracted = hit
            lastExtractedAccent = hit
            loaded = true
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) { extractArtworkAccent(context, albumId) }
        if (result != null) {
            if (artworkAccentCache.size >= ARTWORK_ACCENT_CACHE_MAX) artworkAccentCache.clear()
            artworkAccentCache[albumId] = result
            lastExtractedAccent = result
        }
        extracted = result
        loaded = true
    }

    val raw = when {
        albumId <= 0L -> null
        extracted != null -> extracted
        // 已确认没有封面：沿用主题强调色兜底
        loaded -> null
        // 取色中：先沿用上一次成功取到的颜色
        else -> lastExtractedAccent
    }
    if (raw != null) {
        return remember(raw, surface, container, dark) {
            buildRetroColors(raw, surface, container, dark)
        }
    }
    return if (albumId > 0L && !loaded) loadingFallback else fallback
}

/** 把封面主色修正到「在深浅主题下都能用」的区间，再派生各种派生色。 */
private fun buildRetroColors(
    raw: Color,
    surface: Color,
    container: Color,
    dark: Boolean,
): RetroColors {
    val accent = when {
        !dark && raw.luminance() > 0.78f -> lerp(raw, Color.Black, 0.38f)
        !dark && raw.luminance() < 0.10f -> lerp(raw, Color.White, 0.32f)
        dark && raw.luminance() < 0.28f -> lerp(raw, Color.White, 0.48f)
        dark && raw.luminance() > 0.94f -> lerp(raw, Color.Black, 0.18f)
        else -> raw
    }
    val miniBackground = lerp(container, accent, if (dark) 0.58f else 0.46f)
    val mini = onColorFor(miniBackground)
    return RetroColors(
        accent = accent,
        onAccent = onColorFor(accent),
        gradientTop = lerp(surface, accent, if (dark) 0.36f else 0.24f),
        gradientMiddle = lerp(surface, accent, if (dark) 0.15f else 0.09f),
        gradientBottom = surface,
        miniBackground = miniBackground,
        onMini = mini,
        onMiniSecondary = mini.copy(alpha = if (dark) 0.86f else 0.62f),
    )
}

private fun onColorFor(background: Color): Color = if (background.luminance() > 0.45f) {
    Color.Black.copy(alpha = 0.87f)
} else {
    Color.White
}

/**
 * 封面取色（播放页 RetroColors 与「全应用封面取色」共用）：
 * 读取专辑封面字节 → 缩放解码 → Palette 提取强调色。
 *
 * 只做取色、不涉及主题；调用方需在 IO 线程执行，失败返回 null 由调用方回退。
 * albumId 允许为负数（无标签文件的合成专辑 id = -trackId），仅 0 表示无封面。
 */
internal fun extractArtworkAccent(context: Context, albumId: Long): Color? {
    if (albumId == 0L) return null
    val bytes = ArtworkStore.artworkBytes(context, albumId) ?: return null
    return extractPaletteAccent(bytes, minWidth = 96)
}

/**
 * 用 Palette 从图片字节提取强调色（壁纸取色复用同一套取色规则）。
 *
 * minWidth 是解码时的最小宽度阈值：尺寸小于它的图保持原分辨率，避免小图被过度缩小。
 */
internal fun extractPaletteAccent(bytes: ByteArray, minWidth: Int = 96): Color? {
    if (bytes.isEmpty()) return null
    val bitmap = decodeSampledBitmap(bytes, minWidth) ?: return null
    return try {
        paletteAccent(bitmap)
    } finally {
        bitmap.recycle()
    }
}

/** 在小尺寸位图上跑 Palette，取「鲜艳 → 柔和 → 主色」的第一命中。 */
internal fun paletteAccent(bitmap: Bitmap): Color? {
    val palette = Palette.from(bitmap)
        .clearFilters()
        .maximumColorCount(24)
        .generate()
    val swatch = palette.vibrantSwatch
        ?: palette.mutedSwatch
        ?: palette.dominantSwatch
        ?: palette.lightVibrantSwatch
        ?: palette.darkMutedSwatch
    return swatch?.let { Color(it.rgb) }
}

/** 按 `inSampleSize` 采样解码，得到不超过约 minWidth 宽度的位图。 */
private fun decodeSampledBitmap(bytes: ByteArray, minWidth: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth > 0 && bounds.outWidth / (sample * 2) >= minWidth) sample *= 2
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )
}
