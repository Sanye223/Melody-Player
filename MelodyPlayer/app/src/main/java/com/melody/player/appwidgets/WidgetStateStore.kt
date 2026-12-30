package com.melody.player.appwidgets

import android.content.Context

/**
 * 小组件最后一帧快照的持久化（SharedPreferences）。
 *
 * 应用进程被杀后，桌面框架重新触发 onUpdate / 设备重启后重建组件时，
 * 仍能读取到上一次保存的标题、艺术家、专辑、专辑 id 与播放态。
 * 只在 [WidgetUpdater] 的后台线程读写，不在主线程做磁盘操作。
 */
internal object WidgetStateStore {

    private const val PREFS_NAME = "melody_widget_state"
    private const val KEY_HAS_TRACK = "has_track"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ALBUM = "album"
    private const val KEY_ALBUM_ID = "album_id"
    private const val KEY_IS_PLAYING = "is_playing"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(context: Context, snapshot: WidgetSnapshot) {
        if (!snapshot.hasTrack) return
        // 用 commit 而非 apply：调用方已在后台线程，确保即使随后进程被杀也不丢最后一帧
        prefs(context).edit()
            .putBoolean(KEY_HAS_TRACK, true)
            .putString(KEY_TITLE, snapshot.title)
            .putString(KEY_ARTIST, snapshot.artist)
            .putString(KEY_ALBUM, snapshot.album)
            .putLong(KEY_ALBUM_ID, snapshot.albumId)
            .putBoolean(KEY_IS_PLAYING, snapshot.isPlaying)
            .commit()
    }

    fun load(context: Context): WidgetSnapshot? {
        val p = prefs(context)
        if (!p.getBoolean(KEY_HAS_TRACK, false)) return null
        return WidgetSnapshot(
            title = p.getString(KEY_TITLE, "").orEmpty(),
            artist = p.getString(KEY_ARTIST, "").orEmpty(),
            album = p.getString(KEY_ALBUM, "").orEmpty(),
            albumId = p.getLong(KEY_ALBUM_ID, 0L),
            isPlaying = p.getBoolean(KEY_IS_PLAYING, false),
            hasTrack = true,
        )
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().commit()
    }
}
