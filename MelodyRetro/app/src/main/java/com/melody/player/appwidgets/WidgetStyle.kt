package com.melody.player.appwidgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.os.Bundle
import com.melody.player.R

/** 小组件当前尺寸（dp），来自 AppWidgetManager 的 options。 */
internal data class WidgetSize(val widthDp: Int, val heightDp: Int)

/**
 * 7 种桌面小组件样式的注册表：Provider 类、布局、默认尺寸、是否显示封面与占位图。
 * 顺序与设置页/文档中的样式顺序一致：Big、Card、Circle、Classic、MD3、Small、Text。
 */
internal enum class WidgetStyle(
    val providerClass: Class<out AppWidgetProvider>,
    val layoutRes: Int,
    val defaultWidthDp: Int,
    val defaultHeightDp: Int,
    val usesArtwork: Boolean,
    val placeholderRes: Int,
) {
    BIG(
        providerClass = AppWidgetBig::class.java,
        layoutRes = R.layout.app_widget_big,
        defaultWidthDp = 250,
        defaultHeightDp = 180,
        usesArtwork = true,
        placeholderRes = R.drawable.widget_artwork_placeholder,
    ),
    CARD(
        providerClass = AppWidgetCard::class.java,
        layoutRes = R.layout.app_widget_card,
        defaultWidthDp = 250,
        defaultHeightDp = 110,
        usesArtwork = true,
        placeholderRes = R.drawable.widget_artwork_placeholder,
    ),
    CIRCLE(
        providerClass = AppWidgetCircle::class.java,
        layoutRes = R.layout.app_widget_circle,
        defaultWidthDp = 110,
        defaultHeightDp = 110,
        usesArtwork = true,
        placeholderRes = R.drawable.widget_artwork_placeholder_circle,
    ),
    CLASSIC(
        providerClass = AppWidgetClassic::class.java,
        layoutRes = R.layout.app_widget_classic,
        defaultWidthDp = 250,
        defaultHeightDp = 110,
        usesArtwork = true,
        placeholderRes = R.drawable.widget_artwork_placeholder,
    ),
    MD3(
        providerClass = AppWidgetMD3::class.java,
        layoutRes = R.layout.app_widget_md3,
        defaultWidthDp = 250,
        defaultHeightDp = 110,
        usesArtwork = true,
        placeholderRes = R.drawable.widget_artwork_placeholder,
    ),
    SMALL(
        providerClass = AppWidgetSmall::class.java,
        layoutRes = R.layout.app_widget_small,
        defaultWidthDp = 250,
        defaultHeightDp = 40,
        usesArtwork = true,
        placeholderRes = R.drawable.widget_artwork_placeholder,
    ),
    TEXT(
        providerClass = AppWidgetText::class.java,
        layoutRes = R.layout.app_widget_text,
        defaultWidthDp = 250,
        defaultHeightDp = 40,
        usesArtwork = false,
        placeholderRes = R.drawable.widget_artwork_placeholder,
    ),
    ;

    /** 从 AppWidgetManager 的 options 取当前尺寸（dp）；launcher 没给时退回默认尺寸。 */
    fun sizeFrom(options: Bundle): WidgetSize {
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            .takeIf { it > 0 } ?: defaultWidthDp
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            .takeIf { it > 0 } ?: defaultHeightDp
        return WidgetSize(width, height)
    }
}
