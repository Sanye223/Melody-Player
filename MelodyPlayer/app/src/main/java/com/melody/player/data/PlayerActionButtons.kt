package com.melody.player.data

/**
 * 播放页操作行可配置的按钮动作。
 *
 * [id] 会写入 DataStore 与备份 JSON，改名时要做兼容读取；顺序以用户保存的列表为准，
 * 可配置范围是 0~[PlayerActionButtons.MAX_SLOTS] 个、不重复。
 */
enum class PlayerActionButton(val id: String) {
    SleepTimer("sleep_timer"),
    SpeedPitch("speed_pitch"),
    Equalizer("equalizer"),
    Favorite("favorite"),
    AddToPlaylist("playlist_add"),
    TrackDetails("track_details"),
    ShareAudioFile("share_audio_file"),
    ShareSongInfo("share_song_info"),
    PlayNext("play_next"),
    AddToQueue("add_to_queue");

    companion object {
        /** 按持久化 id 查动作；未知 id 返回 null。 */
        fun fromId(id: String): PlayerActionButton? = entries.firstOrNull { it.id == id }
    }
}

/**
 * 播放页操作行（封面页那一排图标）的纯逻辑：默认顺序、增删替换、排序与持久化编解码。
 * 不依赖 Android / Compose，方便 JVM 单测。
 */
object PlayerActionButtons {

    /** 操作行最多显示 5 个按钮。 */
    const val MAX_SLOTS = 5

    /** 默认 5 个按钮（从左到右）：睡眠定时、倍速与音调、均衡器、收藏、添加到歌单。 */
    val DEFAULT: List<PlayerActionButton> = listOf(
        PlayerActionButton.SleepTimer,
        PlayerActionButton.SpeedPitch,
        PlayerActionButton.Equalizer,
        PlayerActionButton.Favorite,
        PlayerActionButton.AddToPlaylist,
    )

    /** 默认按钮的持久化 id 列表。 */
    val DEFAULT_IDS: List<String> = DEFAULT.map { it.id }

    /**
     * 清理任意 id 列表：跳过未知 id、去重、最多保留 [MAX_SLOTS] 个；
     * 空输入返回空列表（用户在自定义页删光了所有按钮是合法状态）。
     */
    fun sanitize(ids: Iterable<String>): List<PlayerActionButton> {
        val result = ArrayList<PlayerActionButton>(MAX_SLOTS)
        for (raw in ids) {
            val action = PlayerActionButton.fromId(raw.trim()) ?: continue
            if (action !in result) result += action
            if (result.size == MAX_SLOTS) break
        }
        return result
    }

    /**
     * 解析持久化字符串（逗号分隔的 id）。
     * - null（从未保存过）→ 默认 5 个；
     * - 空串（显式保存了 0 个）→ 空列表；
     * - 非空但没有任何合法 id → 回退默认 5 个，避免脏数据让操作行凭空消失。
     */
    fun decode(raw: String?): List<PlayerActionButton> {
        if (raw == null) return DEFAULT
        if (raw.isBlank()) return emptyList()
        return sanitize(raw.split(',')).ifEmpty { DEFAULT }
    }

    /** 动作列表 → 持久化字符串；空列表保存为空串。 */
    fun encode(buttons: List<PlayerActionButton>): String =
        sanitize(buttons.map { it.id }).joinToString(",") { it.id }

    /** 自定义页展示用：把当前列表按合法规则整理后的 id 列表。 */
    fun sanitizeIds(ids: Iterable<String>): List<String> =
        sanitize(ids).map { it.id }

    /**
     * 把第 [index] 个槽位换成 [action]：
     * - [action] 已在其他槽位 → 两个槽位互换；
     * - [action] 就是当前槽位 → 不变；
     * - [action] 尚未使用 → 直接替换该槽位。
     */
    fun replace(
        buttons: List<PlayerActionButton>,
        index: Int,
        action: PlayerActionButton,
    ): List<PlayerActionButton> {
        if (index !in buttons.indices) return buttons
        val existing = buttons.indexOf(action)
        return when {
            existing == index -> buttons
            existing >= 0 -> buttons.toMutableList().apply {
                set(existing, buttons[index])
                set(index, action)
            }
            else -> buttons.toMutableList().apply { set(index, action) }
        }
    }

    /** 移除第 [index] 个槽位；下标越界时原样返回。 */
    fun removeAt(buttons: List<PlayerActionButton>, index: Int): List<PlayerActionButton> {
        if (index !in buttons.indices) return buttons
        return buttons.toMutableList().apply { removeAt(index) }
    }

    /** 追加到末尾：满 5 个或已存在时不变。 */
    fun add(buttons: List<PlayerActionButton>, action: PlayerActionButton): List<PlayerActionButton> {
        val current = sanitize(buttons.map { it.id })
        if (action in current || current.size >= MAX_SLOTS) return current
        return current + action
    }

    /** 把 [from] 位置的按钮移动到 [to]（移动后的最终下标）；下标越界或原地不动时原样返回。 */
    fun move(
        buttons: List<PlayerActionButton>,
        from: Int,
        to: Int,
    ): List<PlayerActionButton> {
        if (from !in buttons.indices || to !in buttons.indices || from == to) return buttons
        return buttons.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** 可用于「添加动作」的候选：动作池里尚未出现在当前列表中的动作。 */
    fun available(buttons: List<PlayerActionButton>): List<PlayerActionButton> =
        PlayerActionButton.entries.filter { it !in buttons }

    /** 恢复默认 5 个及其顺序。 */
    fun reset(): List<PlayerActionButton> = DEFAULT
}
