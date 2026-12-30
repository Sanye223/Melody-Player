package com.melody.player.appwidgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

/**
 * 7 种小组件 Provider 的公共基类。
 *
 * - APPWIDGET_UPDATE：用 goAsync() 保活到后台绘制结束再 finish()，降低「onUpdate 返回后
 *   进程被回收、组件停留在旧内容」的风险；随后由 [WidgetUpdater] 读取持久化快照重绘。
 * - onEnabled / onAppWidgetOptionsChanged：同样触发强制重绘（新增组件 / 调整尺寸后需要重新裁图）。
 * - 其余 action 交回 AppWidgetProvider 默认处理（删除、禁用等无需额外逻辑）。
 */
abstract class BaseWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val pendingResult = goAsync()
            WidgetUpdater.requestRefresh(context, force = true) {
                runCatching { pendingResult.finish() }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        WidgetUpdater.requestRefresh(context, force = true)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.requestRefresh(context, force = true)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetUpdater.requestRefresh(context, force = true)
    }
}
