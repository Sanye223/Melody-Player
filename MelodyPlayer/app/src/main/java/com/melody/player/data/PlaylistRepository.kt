package com.melody.player.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.melody.player.data.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * 自建歌单的 DataStore（独立文件 `playlists`，与收藏 / 设置 / 播放统计互不影响）。
 */
private val Context.playlistsDataStore by preferencesDataStore(name = "playlists")

/**
 * 自建歌单仓库：把歌单列表编码成一个 JSON 字符串存进 Preferences DataStore。
 *
 * 存储键：
 * - `playlists_json`：JSON 数组，形如 `[{"id":1,"name":"深夜循环","trackIds":[11,22],"createdAt":...}]`
 * - `next_id`：下一个可分配的歌单 ID（只增不减，删除歌单后也不复用）
 *
 * 写操作全部通过 DataStore 的 `edit` 完成（串行、原子），每次都在事务里重新解码当前数据
 * 再应用纯函数操作（[PlaylistLogic]），因此不会丢失并发写入。
 *
 * 返回值约定：
 * - [create]：成功返回新歌单；名称为空返回 null。
 * - [rename] / [delete] / [addTracks] / [removeTrack] / [moveTrack]：返回数据是否**实际发生了变化**。
 *   歌单不存在、名称为空、越界移动、没有新歌可加等无操作情况返回 false。
 */
object PlaylistRepository {

    private val KEY_PLAYLISTS = stringPreferencesKey("playlists_json")
    private val KEY_NEXT_ID = longPreferencesKey("next_id")

    /** 所有歌单（按创建顺序）。读取到损坏 JSON 时容错为空列表；IO 异常按空数据处理。 */
    fun playlists(context: Context): Flow<List<Playlist>> = context.playlistsDataStore.data
        .catch { throwable ->
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { prefs -> PlaylistCodec.decode(prefs[KEY_PLAYLISTS]) }

    /**
     * 按歌单顺序解析出有效曲目：过滤掉当前媒体库里已经不存在的 trackId，保持歌单内顺序。
     * 供歌单详情页的 `tracks` 参数与歌单卡片统计使用（纯函数，不读写存储）。
     */
    fun resolveTracks(playlist: Playlist, tracksById: Map<Long, Track>): List<Track> =
        playlist.trackIds.mapNotNull { tracksById[it] }

    /**
     * 新建歌单。名称会 trim，空名返回 null。成功时返回带新 ID 的歌单。
     * ID 取「持久化计数器」和「现有最大 ID + 1」的较大值，保证唯一且删除后不复用。
     */
    suspend fun create(context: Context, name: String): Playlist? {
        var created: Playlist? = null
        context.playlistsDataStore.edit { prefs ->
            val current = PlaylistCodec.decode(prefs[KEY_PLAYLISTS])
            val nextId = maxOf(prefs[KEY_NEXT_ID] ?: 1L, PlaylistLogic.nextId(current))
            val playlist = PlaylistLogic.create(
                existing = current,
                rawName = name,
                now = System.currentTimeMillis(),
                id = nextId,
            ) ?: return@edit
            prefs[KEY_PLAYLISTS] = PlaylistCodec.encode(current + playlist)
            prefs[KEY_NEXT_ID] = playlist.id + 1L
            created = playlist
        }
        return created
    }

    /**
     * 导入歌单：按 [rawName] 生成唯一名称（重名自动追加 (2)、(3)…），并一次性写入曲目列表。
     * 名称非法或曲目列表为空时返回 null。
     */
    suspend fun createWithTracks(
        context: Context,
        rawName: String,
        trackIds: List<Long>,
    ): Playlist? {
        val ids = trackIds.filter { it > 0L }.distinct()
        if (ids.isEmpty()) return null
        var created: Playlist? = null
        context.playlistsDataStore.edit { prefs ->
            val current = PlaylistCodec.decode(prefs[KEY_PLAYLISTS])
            val base = PlaylistLogic.normalizeName(rawName) ?: "导入的歌单"
            val name = M3uCodec.uniquePlaylistName(base, current.map { it.name })
            val nextId = maxOf(prefs[KEY_NEXT_ID] ?: 1L, PlaylistLogic.nextId(current))
            val playlist = PlaylistLogic.create(
                existing = current,
                rawName = name,
                now = System.currentTimeMillis(),
                id = nextId,
            )?.copy(trackIds = ids) ?: return@edit
            prefs[KEY_PLAYLISTS] = PlaylistCodec.encode(current + playlist)
            prefs[KEY_NEXT_ID] = playlist.id + 1L
            created = playlist
        }
        return created
    }

    /** 备份用：读取当前全部歌单。 */
    suspend fun snapshot(context: Context): List<Playlist> = playlists(context).first()

    /** 备份恢复用：用 [playlists] 整体替换当前歌单，并把下一个 ID 推到最大 ID 之后。 */
    suspend fun replaceAll(context: Context, playlists: List<Playlist>) {
        val sanitized = PlaylistCodec.decode(PlaylistCodec.encode(playlists))
        context.playlistsDataStore.edit { prefs ->
            prefs[KEY_PLAYLISTS] = PlaylistCodec.encode(sanitized)
            prefs[KEY_NEXT_ID] = maxOf(
                prefs[KEY_NEXT_ID] ?: 1L,
                PlaylistLogic.nextId(sanitized),
            )
        }
    }

    /** 重命名歌单。名称为空或歌单不存在时不改动数据。 */
    suspend fun rename(context: Context, id: Long, name: String): Boolean =
        mutate(context) { current -> PlaylistLogic.rename(current, id, name) }

    /** 删除歌单（歌单里的歌曲本身不受影响）。 */
    suspend fun delete(context: Context, id: Long): Boolean =
        mutate(context) { current -> PlaylistLogic.delete(current, id) }

    /** 按顺序追加曲目：自动去重（含与已有曲目重复）并忽略非正 ID。 */
    suspend fun addTracks(context: Context, id: Long, trackIds: List<Long>): Boolean =
        mutate(context) { current -> PlaylistLogic.addTracks(current, id, trackIds) }

    /** 从歌单移除一首歌（按曲目 ID）；曲目不在歌单里时为无操作。 */
    suspend fun removeTrack(context: Context, id: Long, trackId: Long): Boolean =
        mutate(context) { current -> PlaylistLogic.removeTrack(current, id, trackId) }

    /**
     * 把歌单内 [fromIndex] 处的曲目移动到 [toIndex]（先移除再插入）。
     * 下标越界 / 歌单不存在 / from == to 时安全地不做任何修改。
     */
    suspend fun moveTrack(context: Context, id: Long, fromIndex: Int, toIndex: Int): Boolean =
        mutate(context) { current -> PlaylistLogic.moveTrack(current, id, fromIndex, toIndex) }

    /**
     * 通用写事务：在 DataStore 的 edit 中解码当前列表，应用 [transform]，
     * 只有结果和旧数据不同才写回。transform 返回 null 视为无效操作（如空名重命名）。
     */
    private suspend fun mutate(
        context: Context,
        transform: (List<Playlist>) -> List<Playlist>?,
    ): Boolean {
        var changed = false
        context.playlistsDataStore.edit { prefs ->
            val current = PlaylistCodec.decode(prefs[KEY_PLAYLISTS])
            val updated = transform(current) ?: return@edit
            if (updated != current) {
                prefs[KEY_PLAYLISTS] = PlaylistCodec.encode(updated)
                changed = true
            }
        }
        return changed
    }
}
