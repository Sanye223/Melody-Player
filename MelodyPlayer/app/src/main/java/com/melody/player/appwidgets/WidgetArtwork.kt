package com.melody.player.appwidgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import com.melody.player.data.ArtworkStore

/** 封面的裁切形状。 */
internal enum class ArtworkShape { ROUNDED, CIRCLE }

/** 一次封面裁切请求：目标像素尺寸 + 形状（单位：px）。 */
internal data class ArtworkRequest(
    val shape: ArtworkShape,
    val widthPx: Int,
    val heightPx: Int,
    val cornerRadiusPx: Float = 0f,
) {
    val cacheKey: String get() = "${shape.name}:${widthPx}x${heightPx}:${cornerRadiusPx.toInt()}"
}

/**
 * 小组件封面处理：ArtworkStore 读字节 → 降采样解码 → 居中裁剪 → 圆角 / 圆形 Canvas 裁切。
 * 全部在 [WidgetUpdater] 的工作线程执行；RemoteViews 只接收最终 Bitmap，不依赖 Compose。
 */
internal object WidgetArtwork {

    /** 小组件封面最长边上限：现代系统可用 720px；旧系统用 448px 避开 RemoteViews 大 Bitmap 事务风险。 */
    private const val MAX_BITMAP_PX_MODERN = 720
    private const val MAX_BITMAP_PX_LEGACY = 448

    private fun maxBitmapPx(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) MAX_BITMAP_PX_MODERN else MAX_BITMAP_PX_LEGACY

    /**
     * 读取并处理专辑封面；无封面 / 读取失败 / 专辑 id 无效时返回 null（由调用方使用占位图）。
     */
    fun load(context: Context, albumId: Long, request: ArtworkRequest?): Bitmap? {
        if (request == null || albumId == 0L) return null
        val bytes = runCatching {
            ArtworkStore.artworkBytes(context.applicationContext, albumId)
        }.getOrNull() ?: return null
        return runCatching { decode(bytes, request) }.getOrNull()
    }

    /** 把原始 JPEG/PNG 字节解码并裁成目标尺寸与形状。 */
    fun decode(bytes: ByteArray, request: ArtworkRequest): Bitmap? {
        if (bytes.isEmpty()) return null
        // 等比缩到上限内，避免只压一边导致比例失真（圆角被裁掉 / 画面拉伸）
        val requestedW = request.widthPx.coerceAtLeast(1)
        val requestedH = request.heightPx.coerceAtLeast(1)
        val clamp = minOf(1f, maxBitmapPx().toFloat() / maxOf(requestedW, requestedH))
        val width = (requestedW * clamp).toInt().coerceAtLeast(1)
        val height = (requestedH * clamp).toInt().coerceAtLeast(1)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= width && bounds.outHeight / (sample * 2) >= height) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null

        val cropped = centerCrop(decoded, width, height)
        return when (request.shape) {
            ArtworkShape.CIRCLE -> circle(cropped)
            ArtworkShape.ROUNDED -> rounded(cropped, request.cornerRadiusPx * clamp)
        }
    }

    /** 居中裁剪并缩放到 width x height，返回新 Bitmap（会回收 [source]）。 */
    private fun centerCrop(source: Bitmap, width: Int, height: Int): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val srcW = source.width
        val srcH = source.height
        val scale = maxOf(width.toFloat() / srcW, height.toFloat() / srcH)
        val cropW = (width / scale).coerceAtMost(srcW.toFloat())
        val cropH = (height / scale).coerceAtMost(srcH.toFloat())
        val left = ((srcW - cropW) / 2f).toInt().coerceIn(0, (srcW - 1).coerceAtLeast(0))
        val top = ((srcH - cropH) / 2f).toInt().coerceIn(0, (srcH - 1).coerceAtLeast(0))
        val right = (left + cropW).toInt().coerceIn(left + 1, srcW)
        val bottom = (top + cropH).toInt().coerceIn(top + 1, srcH)
        canvas.drawBitmap(source, Rect(left, top, right, bottom), Rect(0, 0, width, height), paint)
        if (source !== output && !source.isRecycled) source.recycle()
        return output
    }

    /** 圆角矩形裁切：BitmapShader + drawRoundRect，透明圆角外区域。 */
    private fun rounded(source: Bitmap, radiusPx: Float): Bitmap {
        val width = source.width
        val height = source.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = radiusPx.coerceIn(0f, minOf(width, height) / 2f)
        if (radius > 0f) {
            canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, paint)
        } else {
            canvas.drawRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), paint)
        }
        source.recycle()
        return output
    }

    /** 圆形裁切：BitmapShader + drawCircle，圆外透明。 */
    private fun circle(source: Bitmap): Bitmap {
        val size = minOf(source.width, source.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = size / 2f
        canvas.drawCircle(radius, radius, radius, paint)
        source.recycle()
        return output
    }
}
