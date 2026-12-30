package com.melody.player.appwidgets

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import com.melody.player.R

/**
 * 把 [WidgetSnapshot] 渲染成各样式 RemoteViews。
 *
 * 只使用 RemoteViews 支持的控件（LinearLayout / FrameLayout / ImageView / ImageButton / TextView），
 * 不依赖 Compose、ConstraintLayout、CardView 等；封面解码与磁盘读写已由 [WidgetUpdater] 在后台完成，
 * 这里只做轻量的视图赋值。
 */
internal object WidgetViews {

    private val ID_ROOT = R.id.widget_root
    private val ID_ARTWORK = R.id.widget_artwork
    private val ID_TITLE = R.id.widget_title
    private val ID_SUBTITLE = R.id.widget_subtitle
    private val ID_PREV = R.id.widget_prev
    private val ID_PLAY_PAUSE = R.id.widget_play_pause
    private val ID_NEXT = R.id.widget_next

    fun build(
        context: Context,
        style: WidgetStyle,
        snapshot: WidgetSnapshot?,
        artwork: Bitmap?,
        size: WidgetSize,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, style.layoutRes)
        val track = snapshot?.takeIf { it.hasTrack }
        val playing = track?.isPlaying == true

        val title = if (track != null) {
            WidgetLogic.displayTitle(track.title, context.getString(R.string.widget_unknown_title))
        } else {
            context.getString(R.string.widget_not_playing)
        }
        val subtitle = if (track != null) {
            WidgetLogic.displaySubtitle(track.artist, track.album, "")
        } else {
            context.getString(R.string.widget_placeholder_hint)
        }

        views.setTextViewText(ID_TITLE, title)
        views.setTextViewText(ID_SUBTITLE, subtitle)

        if (style.usesArtwork) {
            if (artwork != null) {
                views.setImageViewBitmap(ID_ARTWORK, artwork)
            } else {
                views.setImageViewResource(ID_ARTWORK, style.placeholderRes)
            }
        }

        views.setImageViewResource(
            ID_PLAY_PAUSE,
            if (playing) R.drawable.widget_ic_pause else R.drawable.widget_ic_play,
        )
        views.setContentDescription(
            ID_PLAY_PAUSE,
            context.getString(if (playing) R.string.widget_pause else R.string.widget_play),
        )

        // 圆形样式：只有拉高到一定高度才显示标题/艺术家，默认 2x2 只保留封面 + 控制条
        if (style == WidgetStyle.CIRCLE) {
            val showTitle = WidgetLogic.shouldShowCircleTitle(size.heightDp)
            views.setViewVisibility(ID_TITLE, if (showTitle) View.VISIBLE else View.GONE)
            views.setViewVisibility(ID_SUBTITLE, if (showTitle) View.VISIBLE else View.GONE)
        }

        views.setOnClickPendingIntent(ID_ROOT, WidgetIntents.openApp(context))
        views.setOnClickPendingIntent(ID_PREV, WidgetIntents.previous(context))
        views.setOnClickPendingIntent(ID_PLAY_PAUSE, WidgetIntents.togglePlayPause(context))
        views.setOnClickPendingIntent(ID_NEXT, WidgetIntents.next(context))

        return views
    }
}
