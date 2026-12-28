package com.melody.player.appwidgets

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.melody.player.MainActivity

/**
 * 小组件点击用的 PendingIntent 工厂。
 *
 * - 点击组件主体 → 打开 [MainActivity]（singleTop，已在前台时复用，不新建界面）；
 * - 上一曲/播放暂停/下一曲 → 显式广播给 [WidgetActionReceiver]（exported=false，仅本应用可触发）。
 */
internal object WidgetIntents {

    private const val REQUEST_OPEN_APP = 4100
    private const val REQUEST_PREVIOUS = 4101
    private const val REQUEST_TOGGLE = 4102
    private const val REQUEST_NEXT = 4103

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(context, REQUEST_OPEN_APP, intent, FLAGS)
    }

    fun previous(context: Context): PendingIntent =
        action(context, WidgetActionReceiver.ACTION_PREVIOUS, REQUEST_PREVIOUS)

    fun togglePlayPause(context: Context): PendingIntent =
        action(context, WidgetActionReceiver.ACTION_TOGGLE_PLAY_PAUSE, REQUEST_TOGGLE)

    fun next(context: Context): PendingIntent =
        action(context, WidgetActionReceiver.ACTION_NEXT, REQUEST_NEXT)

    private fun action(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(context, requestCode, intent, FLAGS)
    }
}
