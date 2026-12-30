package com.melody.player.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.melody.player.MainActivity
import com.melody.player.R
import com.melody.player.appwidgets.WidgetUpdater
import com.melody.player.data.FavoriteRepository
import com.melody.player.data.SettingsRepository
import com.melody.player.ui.i18n.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Media3 播放服务：持有 ExoPlayer 与 MediaSession，
 * 负责后台播放、通知栏媒体控制（含锁屏）与音频焦点。
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var equalizerController: EqualizerController? = null
    private var notificationFavoriteIds: Set<Long> = emptySet()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply {
                setSmallIcon(R.drawable.ic_notification)
            }
        )

        val audioManager = getSystemService(AudioManager::class.java)
        val audioSessionId = audioManager?.generateAudioSessionId()
            ?: C.AUDIO_SESSION_ID_UNSET

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            runCatching { player.setAudioSessionId(audioSessionId) }
        }

        player.repeatMode = Player.REPEAT_MODE_OFF

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(contentIntent())
            .setCallback(PlaybackSessionCallback())
            .build()

        observeNotificationControls()

        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            val controller = EqualizerController(audioSessionId)
            equalizerController = controller
            scope.launch {
                SettingsRepository.settings(applicationContext).collectLatest { settings ->
                    controller.apply(
                        enabled = settings.equalizerEnabled,
                        presetId = settings.equalizerPreset,
                        customLevels = settings.equalizerBandLevels,
                    )
                }
            }
        }

        // 小组件刷新钩子：播放服务侧的曲目/播放态变化也刷新桌面小组件（不改动播放逻辑）
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                runCatching { WidgetUpdater.onServicePlayerChanged(applicationContext, player) }
            }
        })
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    /**
     * 通知栏自定义按钮：随机播放与收藏当前歌曲。
     *
     * 随机状态由 [PlayerManager] 维护（真实重排队列），收藏状态来自 [FavoriteRepository]；
     * 两者都监听状态流后重新下发 [MediaSession.setCustomLayout]，保证通知栏、播放页和队列同步。
     */
    private fun observeNotificationControls() {
        updateNotificationButtons()

        scope.launch {
            PlayerManager.state
                .map { it.shuffle to it.current?.id }
                .distinctUntilChanged()
                .collect { updateNotificationButtons() }
        }
        scope.launch {
            FavoriteRepository.ids(applicationContext).collect { ids ->
                notificationFavoriteIds = ids
                updateNotificationButtons()
            }
        }
        scope.launch {
            SettingsRepository.settings(applicationContext)
                .map { it.language }
                .distinctUntilChanged()
                .collect { language ->
                    AppLanguage.setLanguage(language)
                    updateNotificationButtons()
                }
        }
    }

    private fun updateNotificationButtons() {
        val session = mediaSession ?: return
        val state = PlayerManager.state.value
        val controls = notificationControlsState(
            shuffle = state.shuffle,
            currentTrackId = state.current?.id,
            favoriteIds = notificationFavoriteIds,
        )
        val buttons = buildList {
            add(
                CommandButton.Builder(
                    if (controls.shuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
                )
                    .setSessionCommand(TOGGLE_SHUFFLE_COMMAND)
                    .setDisplayName(AppLanguage.translate(shuffleButtonLabel(controls.shuffle)))
                    .build()
            )
            if (controls.favoriteTrackId != null) {
                add(
                    CommandButton.Builder(
                        if (controls.isFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
                    )
                        .setSessionCommand(TOGGLE_FAVORITE_COMMAND)
                        .setDisplayName(AppLanguage.translate(favoriteButtonLabel(controls.isFavorite)))
                        .build()
                )
            }
        }
        runCatching { session.setCustomLayout(buttons) }
    }

    /**
     * 自定义会话命令：睡眠定时的「播完当前歌曲后停止」。
     *
     * 客户端（[PlayerManager]）是 MediaController，它拿不到 ExoPlayer 专有的
     * setPauseAtEndOfMediaItems，所以由服务端的回调来设置。
     */
    private inner class PlaybackSessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(PAUSE_AT_END_COMMAND)
                .add(TOGGLE_SHUFFLE_COMMAND)
                .add(TOGGLE_FAVORITE_COMMAND)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_PAUSE_AT_END) {
                val enabled = args.getBoolean(EXTRA_PAUSE_AT_END, false)
                (session.player as? ExoPlayer)?.pauseAtEndOfMediaItems = enabled
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ACTION_TOGGLE_SHUFFLE) {
                PlayerManager.toggleShuffle()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ACTION_TOGGLE_FAVORITE) {
                val trackId = session.player.currentMediaItem?.mediaId?.toLongOrNull()
                if (trackId != null && trackId > 0L) {
                    scope.launch { FavoriteRepository.toggle(applicationContext, trackId) }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    private fun contentIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        equalizerController?.release()
        equalizerController = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        internal const val ACTION_PAUSE_AT_END =
            "com.melody.player.action.SET_PAUSE_AT_END_OF_MEDIA_ITEM"
        internal const val EXTRA_PAUSE_AT_END = "enabled"
        internal val PAUSE_AT_END_COMMAND = SessionCommand(ACTION_PAUSE_AT_END, Bundle.EMPTY)

        internal const val ACTION_TOGGLE_SHUFFLE =
            "com.melody.player.action.TOGGLE_SHUFFLE"
        internal const val ACTION_TOGGLE_FAVORITE =
            "com.melody.player.action.TOGGLE_FAVORITE"
        internal val TOGGLE_SHUFFLE_COMMAND = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
        internal val TOGGLE_FAVORITE_COMMAND = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)
    }
}
