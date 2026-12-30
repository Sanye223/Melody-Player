package com.melody.player.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 用户自建歌单。
 *
 * [id] 在创建时分配，之后不随重命名 / 增删歌曲改变；[trackIds] 按用户排定的顺序保存，
 * 不保证每个 id 都还能在媒体库中找到（歌曲被删 / 换设备后可能失效），界面使用时应按
 * `tracksById` 过滤出「有效曲目」。[createdAt] 为创建时的毫秒时间戳。
 *
 * 本文件只包含纯 Kotlin 逻辑（加上 Android 也自带的 org.json），不依赖 Android Context，
 * 可以直接在 JVM 单元测试里验证。
 */
data class Playlist(
    val id: Long,
    val name: String,
    val trackIds: List<Long> = emptyList(),
    val createdAt: Long = 0L,
)

/**
 * 歌单列表的 JSON 编解码。
 *
 * 存储格式是 JSON 数组：
 * ```json
 * [{"id":1,"name":"深夜循环","trackIds":[11,22],"createdAt":1700000000000}]
 * ```
 * [decode] 永远不抛异常：整体不是合法 JSON 数组时返回空列表；单条记录损坏（缺 id、
 * 名称为空、id 重复等）时跳过该条，字段类型不对时尽量清洗成安全值。
 */
object PlaylistCodec {

    fun encode(playlists: List<Playlist>): String {
        val array = JSONArray()
        for (playlist in playlists) {
            val obj = JSONObject()
            obj.put("id", playlist.id)
            obj.put("name", playlist.name)
            obj.put("createdAt", playlist.createdAt)
            val ids = JSONArray()
            for (trackId in playlist.trackIds) ids.put(trackId)
            obj.put("trackIds", ids)
            array.put(obj)
        }
        return array.toString()
    }

    fun decode(raw: String?): List<Playlist> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(raw)
        } catch (_: Exception) {
            // 整段 JSON 坏掉（截断、不是数组等）：当作没有歌单，绝不让读取流崩溃
            return emptyList()
        }
        val seenIds = HashSet<Long>()
        val out = ArrayList<Playlist>(array.length())
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            // id 必须为正数；非数字 / 缺失 / 重复都跳过
            val id = positiveLongOrNull(obj.opt("id")) ?: continue
            if (!seenIds.add(id)) continue
            // 名称必须是字符串且 trim 后非空
            val name = (obj.opt("name") as? String)?.trim().orEmpty()
            if (name.isEmpty()) continue
            val createdAt = nonNegativeLong(obj.opt("createdAt"))
            val trackIds = ArrayList<Long>()
            val seenTrackIds = HashSet<Long>()
            val ids = obj.optJSONArray("trackIds")
            if (ids != null) {
                for (trackIndex in 0 until ids.length()) {
                    val trackId = positiveLongOrNull(ids.opt(trackIndex)) ?: continue
                    if (seenTrackIds.add(trackId)) trackIds.add(trackId)
                }
            }
            out.add(
                Playlist(
                    id = id,
                    name = name,
                    trackIds = trackIds,
                    createdAt = createdAt,
                ),
            )
        }
        return out
    }

    private fun positiveLongOrNull(value: Any?): Long? = when (value) {
        is Number -> value.toLong().takeIf { it > 0L }
        is String -> value.trim().toLongOrNull()?.takeIf { it > 0L }
        else -> null
    }

    private fun nonNegativeLong(value: Any?): Long = when (value) {
        is Number -> value.toLong().coerceAtLeast(0L)
        is String -> value.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        else -> 0L
    }
}

/**
 * 歌单的不可变列表操作（纯函数）。所有函数都接收旧列表并返回新列表，不修改入参；
 * 「歌单不存在 / 名称非法 / 下标越界」等边界一律安全返回原列表（或 null），不抛异常。
 *
 * 仓库层（PlaylistRepository）负责读写 DataStore，这里只做数据变换，方便 JVM 测试。
 */
object PlaylistLogic {

    /** 下一个可用 ID：当前最大 ID + 1；空列表（或只有非法 ID）时从 1 开始。 */
    fun nextId(existing: List<Playlist>): Long {
        val max = existing.maxOfOrNull { it.id } ?: 0L
        return if (max < 1L) 1L else max + 1L
    }

    /** 名称规范化：去掉首尾空白；全部是空白时返回 null（表示名称不合法）。 */
    fun normalizeName(raw: String): String? = raw.trim().takeIf { it.isNotEmpty() }

    /**
     * 生成新歌单（不修改 [existing]）。名称为空或 [id] 非法 / 与已有歌单冲突时返回 null。
     * 默认取 [nextId]，仓库层会传入自己的持久化计数器以保证删除后 ID 也不复用。
     */
    fun create(
        existing: List<Playlist>,
        rawName: String,
        now: Long,
        id: Long = nextId(existing),
    ): Playlist? {
        val name = normalizeName(rawName) ?: return null
        if (id <= 0L || existing.any { it.id == id }) return null
        return Playlist(
            id = id,
            name = name,
            trackIds = emptyList(),
            createdAt = now.coerceAtLeast(0L),
        )
    }

    /** 重命名后的新列表；名称非法或歌单不存在时返回 null。ID / 曲目 / 创建时间保持不变。 */
    fun rename(existing: List<Playlist>, id: Long, rawName: String): List<Playlist>? {
        val name = normalizeName(rawName) ?: return null
        if (existing.none { it.id == id }) return null
        return existing.map { playlist ->
            if (playlist.id == id) playlist.copy(name = name) else playlist
        }
    }

    /** 删除歌单；不存在时返回原列表（内容相等）。 */
    fun delete(existing: List<Playlist>, id: Long): List<Playlist> =
        existing.filterNot { it.id == id }

    /**
     * 向歌单追加曲目：忽略非正数 ID，去掉入参内部以及和已有曲目的重复，
     * 保持首次出现的顺序追加到末尾。歌单不存在时返回原列表。
     */
    fun addTracks(existing: List<Playlist>, id: Long, newTrackIds: List<Long>): List<Playlist> {
        if (existing.none { it.id == id }) return existing
        val incoming = newTrackIds.filter { it > 0L }.distinct()
        if (incoming.isEmpty()) return existing
        return existing.map { playlist ->
            if (playlist.id != id) return@map playlist
            val fresh = incoming.filterNot { it in playlist.trackIds }
            if (fresh.isEmpty()) playlist else playlist.copy(trackIds = playlist.trackIds + fresh)
        }
    }

    /** 从歌单移除某首歌（按 trackId，移除该 ID 的全部出现）；不存在时为无操作。 */
    fun removeTrack(existing: List<Playlist>, id: Long, trackId: Long): List<Playlist> =
        existing.map { playlist ->
            if (playlist.id != id || trackId !in playlist.trackIds) {
                playlist
            } else {
                playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
            }
        }

    /**
     * 把 [fromIndex] 处的曲目移动到 [toIndex]（先移除再插入的语义）。
     * 歌单不存在、任一下标越界、列表为空或 from == to 时都返回原列表，不抛异常。
     */
    fun moveTrack(
        existing: List<Playlist>,
        id: Long,
        fromIndex: Int,
        toIndex: Int,
    ): List<Playlist> = existing.map { playlist ->
        if (playlist.id != id) return@map playlist
        val ids = playlist.trackIds
        if (fromIndex == toIndex || fromIndex !in ids.indices || toIndex !in ids.indices) {
            return@map playlist
        }
        val mutable = ids.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        playlist.copy(trackIds = mutable.toList())
    }
}
