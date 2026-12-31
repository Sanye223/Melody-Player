package com.melody.player.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.melody.player.appwidgets.WidgetUpdater
import com.melody.player.data.PlayStatsRepository
import com.melody.player.data.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

const val KEY_ALBUM_ID = "album_id"
const val KEY_PATH = "file_path"

/** 播放满这个时长才计入播放次数（毫秒）。 */
const val PLAY_COUNT_THRESHOLD_MS = 30_000L
private const val LISTENED_FLUSH_INTERVAL_MS = 30_000L

/** 当前播放歌曲在 UI 层需要的全部信息。 */
data class NowPlaying(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val path: String?,
    val durationMs: Long = 0L,
)

data class PlayerUiState(
    val connected: Boolean = false,
    val current: NowPlaying? = null,
    /**
     * 真实的播放队列：顺序就是实际播放顺序（随机播放时是重排后的顺序），
     * 当前曲用 [QueueItem.isCurrent] 标出，供队列界面高亮。
     */
    val queue: List<QueueItem> = emptyList(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val queueSize: Int = 0,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val playbackSpeed: Float = 1.0f,
    val playbackPitchSemitones: Int = 0,
)

fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setAlbumArtist(artist)
            .setTrackNumber(trackNumber)
            .setDurationMs(durationMs)
            .setArtworkUri(artworkUri)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(
                Bundle().apply {
                    putLong(KEY_ALBUM_ID, albumId)
                    putString(KEY_PATH, path)
                }
            )
            .build()
    )
    .build()

/**
 * 应用级播放控制器：绑定 [PlaybackService] 的 MediaSession，
 * 对 UI 暴露单一 [PlayerUiState] 与一组播放操作。
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
object PlayerManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var appContext: Context
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var ticker: Job? = null
    private val sleepTimer = SleepTimerController()

    private val pendingActions = ArrayDeque<(MediaController) -> Unit>()

    /** mediaId -> Track，用于在 MediaSession 往返后仍然取到专辑/文件路径等附加信息。 */
    private val knownTracks = HashMap<String, Track>()

    /**
     * 基准队列（未随机时的原始顺序）。
     *
     * ExoPlayer 自带的随机播放顺序只存在于服务端内部，客户端拿不到，
     * 队列界面就无法和实际播放对齐。所以随机播放改由本管理器维护：
     * 开关随机时按 [shuffleOrder] 真正重排 MediaController 里的播放列表，
     * 同时让 ExoPlayer 自己的 shuffle 始终关闭 —— 看到的顺序 = 实际播放顺序。
     */
    private var baseQueue: List<Track> = emptyList()

    /**
     * 随机播放开启时的可见/实际播放顺序：元素是 [baseQueue] 的下标，且是一个排列
     * （一轮内每首歌恰好出现一次）。关闭随机时为空。
     */
    private var shuffleOrder: List<Int> = emptyList()

    /** 随机播放开关（由本管理器维护；ExoPlayer 内部的 shuffle 始终关闭）。 */
    private var shuffleEnabled = false

    /** 当前下发给播放器的速度 / 音调（切歌保持，重启后由设置重新下发）。 */
    private var desiredSpeed = 1.0f
    private var desiredPitchSemitones = 0

    /** 上一次已经记入播放统计的曲目，避免同一首反复触发。 */
    private var lastRecordedTrackId = 0L

    /** 当前这首是否已经记过数（换曲后重置）。 */
    private var recordedForCurrent = false

    /** 当前曲目实际累计收听的毫秒数（只在播放中按 250ms ticker 的墙钟增量累计）。 */
    private var currentListenedTrackId = 0L
    private var currentListenedMs = 0L
    private var lastFlushedListenedMs = 0L
    private var lastStatsTickAtMs = 0L
    private var wasPlaying = false

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        observeForWidgets()
        connect()
    }

    /**
     * 小组件刷新钩子（不改动播放核心逻辑）：
     * 只观察「当前曲目身份 / 播放态」的变化并交给 [WidgetUpdater]；进度位置（250ms ticker）不触发刷新。
     * 尚未连接且没有当前曲的初始状态不通知，避免进程刚启动时误清桌面组件保存的最后快照。
     */
    private fun observeForWidgets() {
        scope.launch {
            state
                .map { WidgetUiKey(it.connected, it.current, it.isPlaying) }
                .distinctUntilChanged()
                .collect { key ->
                    if (!key.connected && key.current == null) return@collect
                    WidgetUpdater.onPlaybackState(appContext, key.current, key.isPlaying)
                }
        }
    }

    /** 小组件刷新去重用的状态投影：只包含会影响桌面显示的字段。 */
    private data class WidgetUiKey(
        val connected: Boolean,
        val current: NowPlaying?,
        val isPlaying: Boolean,
    )

    private fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mediaController ->
                    controller = mediaController
                    mediaController.addListener(listener)
                    while (pendingActions.isNotEmpty()) {
                        runCatching { pendingActions.removeFirst().invoke(mediaController) }
                    }
                    sync(mediaController)
                    _state.update { it.copy(connected = true) }
                    startTicker()
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                finishSleepTimerAtTrackEnd()
            }
        }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                val expired = sleepTimer.tick(SystemClock.elapsedRealtime())
                controller?.let { c ->
                    if (expired) c.pause()
                    maybeFinishSleepTimerAtTrackEnd(c)
                    _state.update {
                        it.copy(
                            positionMs = c.currentPosition.coerceAtLeast(0L),
                            isPlaying = c.isPlaying,
                            durationMs = if (c.duration > 0) c.duration else it.durationMs,
                            sleepTimer = sleepTimer.state,
                        )
                    }
                    updatePlayStats(
                        current = _state.value.current,
                        isPlaying = c.isPlaying,
                        positionMs = c.currentPosition,
                        durationMs = _state.value.durationMs,
                    )
                }
                delay(250L)
            }
        }
    }

    /**
     * 「播完当前歌曲」的兜底判断：播放服务通过 pauseAtEndOfMediaItems 在曲末暂停，
     * 正常情况下会收到 END_OF_MEDIA_ITEM 原因的回调；若该原因在跨进程事件里丢了，
     * 这里根据「已暂停 + 位置到末尾」收尾。
     */
    private fun maybeFinishSleepTimerAtTrackEnd(player: MediaController) {
        if (sleepTimer.state.mode != SleepTimerMode.END_OF_TRACK) return
        if (player.isPlaying) return
        val duration = player.duration.takeIf { it > 0L } ?: _state.value.durationMs
        if (duration > 0L && player.currentPosition >= duration - 400L) {
            finishSleepTimerAtTrackEnd()
        }
    }

    private fun finishSleepTimerAtTrackEnd() {
        if (!sleepTimer.onTrackFinished()) return
        _state.update { it.copy(sleepTimer = sleepTimer.state) }
        notifyPauseAtEnd(enabled = false)
    }

    /**
     * 设置睡眠定时。固定时长由 [PlayerManager] 自己的计时器负责；
     * 「播完当前歌曲」需要让服务端的 ExoPlayer 在曲末停住，所以通过会话自定义命令下发。
     */
    fun setSleepTimer(mode: SleepTimerMode) {
        sleepTimer.select(mode, SystemClock.elapsedRealtime())
        _state.update { it.copy(sleepTimer = sleepTimer.state) }
        notifyPauseAtEnd(enabled = mode == SleepTimerMode.END_OF_TRACK)
    }

    private fun notifyPauseAtEnd(enabled: Boolean) {
        withController { c ->
            runCatching {
                c.sendCustomCommand(
                    PlaybackService.PAUSE_AT_END_COMMAND,
                    Bundle().apply { putBoolean(PlaybackService.EXTRA_PAUSE_AT_END, enabled) },
                )
            }
        }
    }

    private fun sync(player: Player) {
        val item = player.currentMediaItem
        val metadata = item?.mediaMetadata
        val fallback = item?.mediaId?.let { knownTracks[it] }
        val current = if (item == null) {
            null
        } else {
            NowPlaying(
                id = item.mediaId.toLongOrNull() ?: 0L,
                title = metadata?.title?.toString()?.takeIf { it.isNotBlank() }
                    ?: fallback?.title.orEmpty(),
                artist = metadata?.artist?.toString()?.takeIf { it.isNotBlank() }
                    ?: fallback?.artist.orEmpty(),
                album = metadata?.albumTitle?.toString()?.takeIf { it.isNotBlank() }
                    ?: fallback?.album.orEmpty(),
                albumId = metadata?.extras?.getLong(KEY_ALBUM_ID)?.takeIf { it > 0L }
                    ?: fallback?.albumId ?: 0L,
                path = metadata?.extras?.getString(KEY_PATH) ?: fallback?.path,
                durationMs = metadata?.durationMs?.takeIf { it > 0L } ?: fallback?.durationMs ?: 0L,
            )
        }
        val duration = player.duration
        val metaDuration = metadata?.durationMs ?: fallback?.durationMs ?: 0L

        // 播放统计分两层：
        // - **历史**：换曲即记（touchPlay，只刷新最后播放时间）——用户点开就出现在历史里
        // - **次数**：播放满 30 秒才 +1（recordPlay）——秒切试听不刷次数
        // sync 与 250ms ticker 都会调用，去重靠 recordedForCurrent（次数只记一次）。
        updatePlayStats(
            current = current,
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition,
            durationMs = if (metaDuration > 0L) metaDuration else duration,
        )

        // 内存队列兜底：正常流程下 baseQueue 与控制器同步；若这里发现模型还是空的
        // 而控制器里已经有歌（例如连接恢复），就以控制器里的真实队列重建。
        if (baseQueue.isEmpty() && player.mediaItemCount > 0) {
            baseQueue = (0 until player.mediaItemCount).map { trackFromMediaItem(player.getMediaItemAt(it)) }
            if (shuffleEnabled) shuffleOrder = baseQueue.indices.toList()
        }
        val queue = buildQueue(player)

        _state.update {
            it.copy(
                connected = true,
                current = current,
                queue = queue,
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = when {
                    duration > 0 -> duration
                    metaDuration > 0 -> metaDuration
                    current == null -> 0L
                    else -> it.durationMs
                },
                // 不用 player.shuffleModeEnabled：那是 ExoPlayer 内部 shuffle 的状态，
                // 本应用自己重排队列，真实开关以 shuffleEnabled 为准
                shuffle = shuffleEnabled,
                repeatMode = player.repeatMode,
                hasPrevious = player.hasPreviousMediaItem(),
                hasNext = player.hasNextMediaItem(),
                queueSize = player.mediaItemCount,
                playbackSpeed = desiredSpeed,
                playbackPitchSemitones = desiredPitchSemitones,
            )
        }
    }

    /** 更新播放历史与播放次数 / 事件；sync 与 ticker 共用，按曲目去重。 */
    private fun updatePlayStats(
        current: NowPlaying?,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
    ) {
        val now = SystemClock.elapsedRealtime()
        val delta = if (lastStatsTickAtMs > 0L) {
            (now - lastStatsTickAtMs).coerceIn(0L, 1000L)
        } else {
            0L
        }
        lastStatsTickAtMs = now

        if (current == null) {
            flushListened()
            lastRecordedTrackId = 0L
            recordedForCurrent = false
            currentListenedTrackId = 0L
            currentListenedMs = 0L
            lastFlushedListenedMs = 0L
            wasPlaying = false
            return
        }
        if (current.id != lastRecordedTrackId) {
            flushListened()
            lastRecordedTrackId = current.id
            currentListenedTrackId = current.id
            currentListenedMs = 0L
            lastFlushedListenedMs = 0L
            recordedForCurrent = false
            if (::appContext.isInitialized) {
                val id = current.id
                val ctx = appContext
                scope.launch { PlayStatsRepository.touchPlay(ctx, id) }
            }
        }
        if (isPlaying) {
            currentListenedMs += delta
        }
        if (!isPlaying && wasPlaying) {
            flushListened()
        }
        wasPlaying = isPlaying
        if (!recordedForCurrent && isPlaying &&
            positionMs >= PLAY_COUNT_THRESHOLD_MS &&
            ::appContext.isInitialized
        ) {
            recordedForCurrent = true
            val id = current.id
            val ctx = appContext
            val listened = currentListenedMs
            lastFlushedListenedMs = listened
            scope.launch { PlayStatsRepository.recordPlay(ctx, id, durationMs, listened) }
        } else if (recordedForCurrent &&
            currentListenedMs - lastFlushedListenedMs >= LISTENED_FLUSH_INTERVAL_MS
        ) {
            flushListened()
        }
    }

    /** 把当前曲目已记录事件的实际收听时长落盘（暂停 / 切歌 / 每约 30 秒调用）。 */
    private fun flushListened() {
        if (!recordedForCurrent || !::appContext.isInitialized) return
        val id = currentListenedTrackId
        val listened = currentListenedMs
        if (id <= 0L || listened <= lastFlushedListenedMs) return
        lastFlushedListenedMs = listened
        val ctx = appContext
        scope.launch { PlayStatsRepository.updateLatestEventListened(ctx, id, listened) }
    }

    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) {
            runCatching { action(c) }
        } else {
            pendingActions.addLast(action)
        }
    }

    private fun rememberTracks(tracks: List<Track>) {
        if (knownTracks.size > 2000) knownTracks.clear()
        tracks.forEach { knownTracks[it.id.toString()] = it }
    }

    private fun rememberTrack(track: Track) = rememberTracks(listOf(track))

    /** 当前可见顺序（随机开启时按 [shuffleOrder]，否则按 [baseQueue]）对应的曲目列表。 */
    private fun visibleTracks(): List<Track> =
        if (shuffleEnabled) shuffleOrder.map { baseQueue[it] } else baseQueue

    /** 从 MediaItem 还原 Track（优先用 knownTracks 里的完整信息，缺失时用媒体元数据兜底）。 */
    private fun trackFromMediaItem(item: MediaItem): Track {
        knownTracks[item.mediaId]?.let { return it }
        val metadata = item.mediaMetadata
        return Track(
            id = item.mediaId.toLongOrNull() ?: 0L,
            title = metadata.title?.toString().orEmpty(),
            artist = metadata.artist?.toString().orEmpty(),
            artistId = 0L,
            album = metadata.albumTitle?.toString().orEmpty(),
            albumId = metadata.extras?.getLong(KEY_ALBUM_ID)?.takeIf { it > 0L } ?: 0L,
            durationMs = metadata.durationMs?.takeIf { it > 0L } ?: 0L,
            trackNumber = metadata.trackNumber ?: 0,
            // 兜底还原时不需要年份（MediaMetadata.year 已废弃），给 0 即可
            year = 0,
            path = metadata.extras?.getString(KEY_PATH),
            uriString = item.localConfiguration?.uri?.toString().orEmpty(),
            dateAdded = 0L,
        )
    }

    /** 把控制器里的真实队列映射成 UI 用的 [QueueItem] 列表（顺序即实际播放顺序）。 */
    private fun buildQueue(player: Player): List<QueueItem> {
        val count = player.mediaItemCount
        if (count <= 0) return emptyList()
        val currentIndex = player.currentMediaItemIndex
        return List(count) { index ->
            val item = player.getMediaItemAt(index)
            val metadata = item.mediaMetadata
            val fallback = knownTracks[item.mediaId]
            QueueItem(
                index = index,
                trackId = item.mediaId.toLongOrNull() ?: fallback?.id ?: 0L,
                title = metadata.title?.toString()?.takeIf { it.isNotBlank() }
                    ?: fallback?.title.orEmpty(),
                artist = metadata.artist?.toString()?.takeIf { it.isNotBlank() }
                    ?: fallback?.artist.orEmpty(),
                albumId = metadata.extras?.getLong(KEY_ALBUM_ID)?.takeIf { it > 0L }
                    ?: fallback?.albumId ?: 0L,
                album = metadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
                    ?: fallback?.album.orEmpty(),
                durationMs = metadata.durationMs?.takeIf { it > 0L } ?: fallback?.durationMs ?: 0L,
                isCurrent = index == currentIndex,
            )
        }
    }

    /**
     * 以控制器当前的真实队列为准重建内存模型。
     * 只在检测到内存模型与控制器不一致时兜底（正常流程两者始终同步）。
     */
    private fun rebuildModelFrom(player: Player) {
        baseQueue = (0 until player.mediaItemCount).map { trackFromMediaItem(player.getMediaItemAt(it)) }
        // 控制器里的顺序就是当前真实播放顺序：随机开启时把它当作这一轮的排列
        shuffleOrder = if (shuffleEnabled) baseQueue.indices.toList() else emptyList()
    }

    /**
     * 用给定列表替换播放队列并从 [startIndex] 开始播放。
     *
     * [shuffle] 为 true（或当前已开启随机）时进入随机播放模式：从 [startIndex] 指定的
     * 那首开始播，其余曲目随机排在后面，一轮内不重复。随机顺序由本管理器真实重排播放列表，
     * 所以 [PlayerUiState.queue] 显示的顺序就是实际播放顺序。
     */
    fun playQueue(tracks: List<Track>, startIndex: Int, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        rememberTracks(tracks)

        val chosen = startIndex.coerceIn(0, tracks.lastIndex)
        // 随机开关是粘性的：之前开着随机，点列表里的某首歌播放时仍然保持随机
        val useShuffle = shuffle || shuffleEnabled
        // 快照一份：之后对队列的增删改都不会影响调用方传入的列表
        baseQueue = tracks.toList()
        val start: Int
        val items: List<MediaItem>
        if (useShuffle) {
            shuffleEnabled = true
            shuffleOrder = shuffledOrder(tracks.size, chosen)
            // 当前曲（被点中的那首）排在队首，其余随机
            start = 0
            items = shuffleOrder.map { baseQueue[it].toMediaItem() }
        } else {
            shuffleEnabled = false
            shuffleOrder = emptyList()
            start = chosen
            items = tracks.map { it.toMediaItem() }
        }
        withController { c ->
            // 随机顺序已经真实写进播放列表，ExoPlayer 自己的 shuffle 必须关掉
            c.shuffleModeEnabled = false
            c.setMediaItems(items, start, 0L)
            c.prepare()
            c.play()
        }
        // 立即反映开关状态；队列/当前曲等随后由控制器回调的 sync 补齐
        _state.update { it.copy(shuffle = shuffleEnabled) }
    }

    /**
     * 「下一首播放」：把 [track] 插到当前曲之后。
     * 队列为空时直接开始播放该曲；否则只插入一项，不打断当前曲。
     * 随机模式下同时插到基准队列里当前曲之后，并放进本轮随机排列的当前位置之后。
     */
    fun playNext(track: Track) {
        rememberTrack(track)
        withController { c ->
            val visible = visibleTracks()
            if (visible.isEmpty()) {
                startPlaybackOfSingleTrack(c, track)
                return@withController
            }
            // 当前可见下标以控制器为准（插入发生在当前曲之后，不会改变当前下标）
            val currentVisible = c.currentMediaItemIndex.takeIf { it in visible.indices } ?: -1
            val insertAt = if (currentVisible >= 0) currentVisible + 1 else 0
            if (shuffleEnabled) {
                val currentBase = shuffleOrder.getOrNull(currentVisible)
                val basePos = if (currentBase != null) {
                    (currentBase + 1).coerceIn(0, baseQueue.size)
                } else {
                    baseQueue.size
                }
                baseQueue = baseQueue.insertedItem(basePos, track)
                shuffleOrder = insertIntoShuffleOrder(shuffleOrder, basePos, insertAt)
            } else {
                baseQueue = baseQueue.insertedItem(insertAt, track)
            }
            c.addMediaItem(insertAt, track.toMediaItem())
        }
    }

    /**
     * 「加入播放队列」：追加到队尾。
     * 队列为空时直接开始播放该曲；否则只追加一项，不打断当前曲。
     * 随机模式下追加在基准队列末尾，同时追加在本轮随机排列末尾。
     */
    fun addToQueue(track: Track) {
        rememberTrack(track)
        withController { c ->
            if (visibleTracks().isEmpty()) {
                startPlaybackOfSingleTrack(c, track)
                return@withController
            }
            if (shuffleEnabled) {
                val newBaseIndex = baseQueue.size
                baseQueue = baseQueue.insertedItem(newBaseIndex, track)
                shuffleOrder = insertIntoShuffleOrder(shuffleOrder, newBaseIndex, shuffleOrder.size)
            } else {
                baseQueue = baseQueue + track
            }
            c.addMediaItem(track.toMediaItem())
        }
    }

    /** 队列为空时直接用 [track] 建队并开始播放（保持当前随机开关状态）。 */
    private fun startPlaybackOfSingleTrack(c: MediaController, track: Track) {
        baseQueue = listOf(track)
        shuffleOrder = if (shuffleEnabled) listOf(0) else emptyList()
        c.shuffleModeEnabled = false
        c.setMediaItems(listOf(track.toMediaItem()), 0, 0L)
        c.prepare()
        c.play()
        _state.update { it.copy(shuffle = shuffleEnabled) }
    }

    /** 点击队列里的一项：跳到该曲并开始播放（保持当前随机/循环设置）。 */
    fun queueSeek(index: Int) = withController { c ->
        if (index !in visibleTracks().indices) return@withController
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.seekTo(index, 0L)
        c.play()
    }

    /**
     * 跳到队列第 [index] 项并从头开始，但**不改变播放/暂停状态**。
     *
     * 供迷你播放器左右滑切歌提交使用：[previous] 在已播放超过 3 秒时会重播当前曲，
     * [queueSeek] 会强制 `play()`，都不适合「滑一下换一首、原本暂停的仍保持暂停」的语义。
     * 下标越界（例如队列刚被编辑过）时什么都不做。
     */
    fun skipToQueueIndex(index: Int) = withController { c ->
        if (index !in 0 until c.mediaItemCount) return@withController
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.seekTo(index, 0L)
    }

    /**
     * 从队列里移除第 [index] 项，同步真实播放队列与基准队列。
     * 随机模式下只改「随机排列 + 基准队列里的对应曲目」，关闭随机后不会把删掉的歌带回来。
     * 删除当前曲时由 ExoPlayer 决定后续行为（有下一首则接着播下一首，没有则停止）。
     */
    fun queueRemove(index: Int) = withController { c ->
        val visible = visibleTracks()
        if (index !in visible.indices) return@withController
        if (shuffleEnabled) {
            val baseIndex = shuffleOrder.getOrNull(index)
            if (baseIndex != null && baseIndex in baseQueue.indices) {
                baseQueue = baseQueue.removedItemAt(baseIndex)
                shuffleOrder = removeFromShuffleOrder(shuffleOrder, baseIndex)
            }
        } else {
            baseQueue = baseQueue.removedItemAt(index)
        }
        c.removeMediaItem(index)
    }

    /**
     * 把队列里第 [from] 项移动到第 [to] 项（[to] 为移动后的最终下标），
     * 同步真实播放队列与内存中的顺序。
     *
     * 随机模式下移动的是本轮随机排列（即实际播放顺序），基准队列保持原样，
     * 这样关闭随机时仍能恢复原始顺序。
     */
    fun queueMove(from: Int, to: Int) = withController { c ->
        val visible = visibleTracks()
        if (from !in visible.indices) return@withController
        val target = to.coerceIn(0, visible.lastIndex)
        if (from == target) return@withController
        if (shuffleEnabled) {
            shuffleOrder = shuffleOrder.movedItem(from, target)
        } else {
            baseQueue = baseQueue.movedItem(from, target)
        }
        c.moveMediaItem(from, target)
    }

    private fun applyShuffle(c: MediaController, enable: Boolean) {
        if (enable == shuffleEnabled) {
            _state.update { it.copy(shuffle = shuffleEnabled) }
            return
        }
        // 内存模型与控制器不一致时（极少见，例如外部改过播放列表），以控制器为准重建
        if (c.mediaItemCount != baseQueue.size) rebuildModelFrom(c)
        val count = baseQueue.size
        if (count == 0) {
            // 空队列：只记住开关，等下一次 playQueue/playNext 生效
            shuffleEnabled = enable
            shuffleOrder = emptyList()
            _state.update { it.copy(shuffle = shuffleEnabled) }
            return
        }
        val currentVisible = c.currentMediaItemIndex.coerceIn(0, count - 1)
        if (count == 1) {
            // 只有一首歌：不需要重排，避免无谓地重启当前播放
            shuffleEnabled = enable
            shuffleOrder = if (enable) listOf(0) else emptyList()
            c.shuffleModeEnabled = false
            _state.update { it.copy(shuffle = shuffleEnabled) }
            return
        }
        // 当前曲在基准队列里的下标（关闭随机时可见顺序就是基准顺序）
        val currentBase = if (shuffleEnabled) {
            shuffleOrder.getOrNull(currentVisible) ?: currentVisible
        } else {
            currentVisible
        }
        // 记住当前播放位置与播放意愿：重排后从同一位置继续，正在播的继续播、暂停的仍暂停
        val positionMs = c.currentPosition.coerceAtLeast(0L)
        val wasPlaying = c.playWhenReady
        if (enable) {
            val order = shuffledOrder(count, currentBase)
            shuffleEnabled = true
            shuffleOrder = order
            c.shuffleModeEnabled = false
            // 当前曲排在最前（下标 0），其余曲目随机且一轮内不重复
            c.setMediaItems(order.map { baseQueue[it].toMediaItem() }, 0, positionMs)
        } else {
            shuffleEnabled = false
            shuffleOrder = emptyList()
            c.shuffleModeEnabled = false
            // 恢复原始顺序，并定位到当前曲在原始顺序里的位置
            c.setMediaItems(baseQueue.map { it.toMediaItem() }, currentBase, positionMs)
        }
        c.prepare()
        if (wasPlaying) c.play()
        _state.update { it.copy(shuffle = shuffleEnabled) }
    }

    /**
     * 设置播放速度与音调偏移：速度 0.5~2.0 倍，音调 -6~+6 半音。
     * 参数持久化在设置里，这里负责下发到播放器并在切歌时保持。
     */
    fun setPlaybackParameters(speed: Float, pitchSemitones: Int) {
        val clampedSpeed = speed.coerceIn(0.5f, 2.0f)
        val clampedPitch = pitchSemitones.coerceIn(-6, 6)
        desiredSpeed = clampedSpeed
        desiredPitchSemitones = clampedPitch
        _state.update {
            it.copy(playbackSpeed = clampedSpeed, playbackPitchSemitones = clampedPitch)
        }
        withController { c ->
            c.setPlaybackParameters(
                PlaybackParameters(clampedSpeed, EqualizerPresets.semitonesToPitch(clampedPitch))
            )
        }
    }

    fun togglePlayPause() = withController { c ->
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() = withController { it.seekToNextMediaItem() }

    fun previous() = withController { c ->
        if (c.currentPosition > 3_000L) c.seekTo(0L) else c.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs.coerceAtLeast(0L)) }

    /**
     * 跳转进度但保持原播放状态：原本在播放就立刻继续播放，原本暂停就保持暂停。
     * 供圆形主题进度环使用（避免 seek 后短暂停在暂停态）。
     */
    fun seekToKeepingPlayState(positionMs: Long) = withController { c ->
        val wasPlaying = c.playWhenReady
        c.seekTo(positionMs.coerceAtLeast(0L))
        if (wasPlaying) {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    /**
     * 开关随机播放：由本管理器真实重排播放列表（详见 [applyShuffle]）。
     *
     * - 开启：当前曲保持最前且播放位置不变，其余曲目随机、一轮内不重复；
     * - 关闭：恢复原始顺序，当前曲与播放位置保持不变。
     */
    fun toggleShuffle() = withController { c -> applyShuffle(c, !shuffleEnabled) }

    fun cycleRepeatMode() = withController { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
}
