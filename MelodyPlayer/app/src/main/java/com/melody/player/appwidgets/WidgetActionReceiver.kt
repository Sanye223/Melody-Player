package com.melody.player.appwidgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.melody.player.MainActivity
import com.melody.player.playback.PlayerManager

/**
 * 小组件播放控制按钮的广播接收器（manifest 中 exported=false）。
 *
 * 点击来自本应用创建的 PendingIntent，只有上一曲 / 播放暂停 / 下一曲三个 action 会被处理。
 *
 * 进程被杀后点击按钮时，系统会先创建 Application 并执行 [PlayerManager.init]：
 * - 若控制器已连接且存在当前曲目（例如后台播放仍在进行）→ 调用现有播放操作；
 * - 若没有可控制的播放会话（典型情况：播放服务已随进程退出、只剩持久化快照）→
 *   尝试打开 App 让用户继续选歌，不向空队列发送命令；受后台启动限制时静默忽略；
 * - 任何异常都在这里兜住，保证桌面点击不会让应用崩溃。
 */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return
        val app = context.applicationContext
        try {
            PlayerManager.init(app)
            val state = PlayerManager.state.value
            val live = WidgetLogic.isLivePlayback(state.connected, state.current != null)
            if (!live) {
                openApp(context)
                return
            }
            when (action) {
                ACTION_PREVIOUS -> PlayerManager.previous()
                ACTION_TOGGLE_PLAY_PAUSE -> PlayerManager.togglePlayPause()
                ACTION_NEXT -> PlayerManager.next()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "widget action failed: $action", t)
        }
    }

    /** 没有可控制的播放队列时打开 App；后台启动被限制时静默失败，不崩溃。 */
    private fun openApp(context: Context) {
        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(intent)
        }.onFailure { Log.w(TAG, "cannot open app from widget", it) }
    }

    companion object {
        const val ACTION_PREVIOUS = "com.melody.player.action.WIDGET_PREVIOUS"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.melody.player.action.WIDGET_TOGGLE_PLAY_PAUSE"
        const val ACTION_NEXT = "com.melody.player.action.WIDGET_NEXT"

        private val HANDLED_ACTIONS = setOf(
            ACTION_PREVIOUS,
            ACTION_TOGGLE_PLAY_PAUSE,
            ACTION_NEXT,
        )
        private const val TAG = "MelodyWidget"
    }
}
