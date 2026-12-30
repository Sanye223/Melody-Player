package com.melody.player.appwidgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.media3.common.Player
import com.melody.player.playback.KEY_ALBUM_ID
import com.melody.player.playback.NowPlaying
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * 桌面小组件统一刷新入口。
 *
 * 状态来源：
 * 1. [onPlaybackState]：PlayerManager 已连接后的真实状态。有当前曲 → 保存快照并重绘；
 *    已连接但无当前曲 → 清空快照并显示「未在播放」占位。
 * 2. [onServicePlayerChanged]：PlaybackService 的 ExoPlayer 事件（独立于 UI 的兜底来源），
 *    直接从 MediaItem 元数据构造快照；与来源 1 相同的快照会按 key 去重，不重复解码封面。
 * 3. [requestRefresh]：桌面框架的 onUpdate / onEnabled / resize 等，强制按持久化快照重绘
 *    （进程被杀后仍能显示最后一次保存的歌曲信息；从未播放过则显示占位）。
 *
 * 线程模型：所有磁盘 / 图片解码 / 裁剪 / RemoteViews 构建与 AppWidgetManager 更新都在单线程后台
 * 执行器串行完成；同一时刻只保留最新状态（自动合并），主线程只做入队，不做重 IO。
 * 构建好的 Bitmap 只交给 RemoteViews；同一轮里相同尺寸的封面会复用。
 */
object WidgetUpdater {

    private const val TAG = "MelodyWidget"

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        // 非 daemon：桌面框架 onUpdate 的 goAsync 期间，进程保持到绘制结束
        Thread(runnable, "melody-widget-updater").apply { isDaemon = false }
    }
    private val pending = AtomicReference<RefreshRequest?>(null)
    private val draining = AtomicBoolean(false)

    /** 最近一次已应用到小组件的快照 key（只在执行器线程读写）；用于合并重复通知。 */
    private var lastAppliedKey: String? = null

    /** 最近一次已写入 SharedPreferences 的 key（只在执行器线程读写）；避免重复 commit。 */
    private var lastSavedKey: String? = null

    // ---------------------------------------------------------------- 对外入口

    /**
     * PlayerManager 的曲目 / 播放态变化钩子。
     * 只在「已连接」或「有当前曲」时调用；未连接时的初始空状态由调用方过滤，不会清掉持久化快照。
     */
    fun onPlaybackState(context: Context, current: NowPlaying?, isPlaying: Boolean) {
        val app = context.applicationContext
        val request = if (current != null) {
            RefreshRequest(
                context = app,
                snapshot = WidgetSnapshot(
                    title = current.title,
                    artist = current.artist,
                    album = current.album,
                    albumId = current.albumId,
                    isPlaying = isPlaying,
                ),
                clearSaved = false,
                force = false,
                onDone = emptyList(),
            )
        } else {
            RefreshRequest(
                context = app,
                snapshot = null,
                clearSaved = true,
                force = false,
                onDone = emptyList(),
            )
        }
        enqueue(request)
    }

    /**
     * PlaybackService 的 ExoPlayer 事件钩子：从当前 MediaItem 元数据构造快照并持久化。
     * 没有当前曲目时直接返回（是否清空由 PlayerManager 的连接状态决定，避免启动瞬间误清快照）。
     */
    fun onServicePlayerChanged(context: Context, player: Player) {
        val app = context.applicationContext
        val item = player.currentMediaItem ?: return
        val metadata = item.mediaMetadata
        // 注意保留负数 albumId：无标签文件用 -trackId 作为合成专辑 id，ArtworkStore 照常能取封面
        val albumId = metadata.extras?.getLong(KEY_ALBUM_ID) ?: 0L
        val snapshot = WidgetSnapshot(
            title = metadata.title?.toString().orEmpty(),
            artist = metadata.artist?.toString().orEmpty(),
            album = metadata.albumTitle?.toString().orEmpty(),
            albumId = albumId,
            isPlaying = player.isPlaying,
        )
        enqueue(
            RefreshRequest(
                context = app,
                snapshot = snapshot,
                clearSaved = false,
                force = false,
                onDone = emptyList(),
            ),
        )
    }

    /**
     * 桌面框架触发 / 外部请求重绘：强制读取持久化快照重绘所有已存在的小组件。
     * [onDone] 在本次（含合并后的）绘制结束后于后台线程回调（供 goAsync 的 PendingResult.finish）。
     */
    fun requestRefresh(context: Context, force: Boolean = true, onDone: (() -> Unit)? = null) {
        enqueue(
            RefreshRequest(
                context = context.applicationContext,
                snapshot = null,
                clearSaved = false,
                force = force,
                onDone = listOfNotNull(onDone),
            ),
        )
    }

    // ---------------------------------------------------------------- 队列 / 合并

    private fun enqueue(request: RefreshRequest) {
        pending.updateAndGet { old -> old?.merge(request) ?: request }
        if (draining.compareAndSet(false, true)) {
            try {
                executor.execute { drain() }
            } catch (t: Throwable) {
                draining.set(false)
                pending.getAndSet(null)?.onDone?.forEach { callback -> runCatching { callback() } }
                Log.w(TAG, "widget refresh rejected", t)
            }
        }
    }

    private fun drain() {
        try {
            while (true) {
                val request = pending.getAndSet(null) ?: break
                try {
                    render(request)
                } catch (t: Throwable) {
                    // 单次绘制失败（如封面 OOM）不能卡死后续刷新，也不能让 goAsync 漏 finish
                    Log.w(TAG, "widget refresh failed", t)
                } finally {
                    request.onDone.forEach { callback -> runCatching { callback() } }
                }
            }
        } finally {
            draining.set(false)
            // 退出前再检查一次：避免「取到 null 之后、置回 false 之前」到达的请求被漏掉
            if (pending.get() != null && draining.compareAndSet(false, true)) {
                try {
                    executor.execute { drain() }
                } catch (t: Throwable) {
                    draining.set(false)
                    pending.getAndSet(null)?.onDone?.forEach { callback -> runCatching { callback() } }
                    Log.w(TAG, "widget refresh reschedule failed", t)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 绘制

    private fun render(request: RefreshRequest) {
        val context = request.context
        val fromStore = request.snapshot == null && !request.clearSaved
        val effective = when {
            request.snapshot != null -> request.snapshot
            request.clearSaved -> null
            else -> runCatching { WidgetStateStore.load(context) }.getOrNull()
        }
        val key = WidgetLogic.stateKey(effective)

        // 只在快照真的变化时写盘：PlaybackService 的 onEvents 可能较频繁，避免每次 commit
        when {
            fromStore -> lastSavedKey = if (effective != null) key else null
            request.clearSaved -> {
                runCatching { WidgetStateStore.clear(context) }
                    .onFailure { Log.w(TAG, "widget snapshot clear failed", it) }
                lastSavedKey = null
            }
            effective != null && key != lastSavedKey -> {
                runCatching { WidgetStateStore.save(context, effective) }
                    .onSuccess { lastSavedKey = key }
                    .onFailure { Log.w(TAG, "widget snapshot persist failed", it) }
            }
        }

        if (!request.force && key == lastAppliedKey) return

        renderAll(context, effective)
        lastAppliedKey = key
    }

    private fun renderAll(context: Context, snapshot: WidgetSnapshot?) {
        val manager = AppWidgetManager.getInstance(context)
        val density = context.resources.displayMetrics.density
        val albumId = if (snapshot != null && snapshot.hasArtwork) snapshot.albumId else 0L

        for (style in WidgetStyle.entries) {
            val ids = manager.getAppWidgetIds(ComponentName(context, style.providerClass))
            if (ids.isEmpty()) continue

            // 同一轮里按 (形状 + 尺寸) 缓存封面：同一专辑的多个同尺寸组件只解码一次
            val artworkCache = HashMap<String, Bitmap?>()
            for (id in ids) {
                val size = style.sizeFrom(manager.getAppWidgetOptions(id))
                var artwork: Bitmap? = null
                if (style.usesArtwork && albumId != 0L) {
                    val artworkRequest = artworkRequest(style, size, density)
                    if (artworkRequest != null) {
                        val cacheKey = artworkRequest.cacheKey
                        if (!artworkCache.containsKey(cacheKey)) {
                            artworkCache[cacheKey] = WidgetArtwork.load(context, albumId, artworkRequest)
                        }
                        artwork = artworkCache[cacheKey]
                    }
                }
                val views = WidgetViews.build(context, style, snapshot, artwork, size)
                manager.updateAppWidget(id, views)
            }
        }
    }

    /** 各样式封面裁切参数：固定尺寸组按布局里的 dp 换算 px；Big 跟随组件实际宽高；Circle 跟随直径。 */
    private fun artworkRequest(style: WidgetStyle, size: WidgetSize, density: Float): ArtworkRequest? =
        when (style) {
            WidgetStyle.BIG -> ArtworkRequest(
                shape = ArtworkShape.ROUNDED,
                widthPx = dpToPx(size.widthDp.toFloat(), density),
                heightPx = dpToPx(size.heightDp.toFloat(), density),
                cornerRadiusPx = 16f * density,
            )
            WidgetStyle.CARD -> ArtworkRequest(
                shape = ArtworkShape.ROUNDED,
                widthPx = dpToPx(48f, density),
                heightPx = dpToPx(48f, density),
                cornerRadiusPx = 10f * density,
            )
            WidgetStyle.CIRCLE -> {
                val diameter = dpToPx(
                    WidgetLogic.circleArtworkSizeDp(size.widthDp, size.heightDp).toFloat(),
                    density,
                )
                ArtworkRequest(
                    shape = ArtworkShape.CIRCLE,
                    widthPx = diameter,
                    heightPx = diameter,
                )
            }
            WidgetStyle.CLASSIC -> ArtworkRequest(
                shape = ArtworkShape.ROUNDED,
                widthPx = dpToPx(84f, density),
                heightPx = dpToPx(84f, density),
                cornerRadiusPx = 10f * density,
            )
            WidgetStyle.MD3 -> ArtworkRequest(
                shape = ArtworkShape.ROUNDED,
                widthPx = dpToPx(72f, density),
                heightPx = dpToPx(72f, density),
                cornerRadiusPx = 16f * density,
            )
            WidgetStyle.SMALL -> ArtworkRequest(
                shape = ArtworkShape.ROUNDED,
                widthPx = dpToPx(36f, density),
                heightPx = dpToPx(36f, density),
                cornerRadiusPx = 8f * density,
            )
            WidgetStyle.TEXT -> null
        }

    private fun dpToPx(dp: Float, density: Float): Int =
        (dp * density + 0.5f).toInt().coerceAtLeast(1)

    // ---------------------------------------------------------------- 请求模型

    /**
     * 一次刷新请求。快照/清空标记是「状态变更」，force 与 onDone 是「附加要求」：
     * 合并时新状态覆盖旧状态，但旧的清空/快照在更新请求只要求强制重绘时保留。
     */
    private data class RefreshRequest(
        val context: Context,
        val snapshot: WidgetSnapshot?,
        val clearSaved: Boolean,
        val force: Boolean,
        val onDone: List<() -> Unit>,
    ) {
        fun merge(newer: RefreshRequest): RefreshRequest {
            val state = WidgetStateChange(snapshot, clearSaved)
                .mergedWith(WidgetStateChange(newer.snapshot, newer.clearSaved))
            return RefreshRequest(
                context = newer.context,
                snapshot = state.snapshot,
                clearSaved = state.clearSaved,
                force = force || newer.force,
                onDone = onDone + newer.onDone,
            )
        }
    }
}
