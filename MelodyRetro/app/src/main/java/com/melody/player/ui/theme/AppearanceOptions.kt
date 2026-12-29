package com.melody.player.ui.theme

import com.melody.player.data.MediaLibraryRepository

/**
 * 设置页与播放页共享的外观选项目录。
 *
 * id 与上游 RetroMusicPlayer 的枚举编号保持一致（播放页主题缺 13，仍保留原编号），
 * 这样以后对照上游设置或迁移数据时不用再换算。
 */
data class AppearanceOption(
    val id: Int,
    val label: String,
)

data class AccentOption(
    val argb: Int,
    val label: String,
)

data class LanguageOption(
    val tag: String,
    val label: String,
)

object AppearanceOptions {

    /** 首页专辑 / 艺术家卡片样式（5 种）。 */
    val homeGridStyles = listOf(
        AppearanceOption(0, "圆形"),
        AppearanceOption(1, "彩色卡片"),
        AppearanceOption(2, "卡片"),
        AppearanceOption(3, "小卡片"),
        AppearanceOption(4, "方形卡片"),
    )

    /** 列表页专辑 / 艺术家网格样式（6 种）。 */
    val listGridStyles = listOf(
        AppearanceOption(0, "正常"),
        AppearanceOption(1, "卡片"),
        AppearanceOption(2, "彩色卡片"),
        AppearanceOption(3, "圆形"),
        AppearanceOption(4, "图片"),
        AppearanceOption(5, "渐变图片"),
    )

    /** 各列表页右上角「网格大小」的 1~4 列选项（只保留 4 档）。 */
    val gridSizes = (1..4).map { AppearanceOption(it, "$it") }

    /** 歌单页显示样式（2 种）。 */
    val playlistStyles = listOf(
        AppearanceOption(0, "卡片列表"),
        AppearanceOption(1, "双列网格"),
    )

    /** 歌曲列表排序选项；id 与 MediaLibraryRepository.SORT_* 对齐。 */
    val songSortOptions = listOf(
        AppearanceOption(MediaLibraryRepository.SORT_TITLE, "按标题排序"),
        AppearanceOption(MediaLibraryRepository.SORT_RECENT, "按添加时间排序"),
        AppearanceOption(MediaLibraryRepository.SORT_ARTIST, "按艺术家排序"),
        AppearanceOption(MediaLibraryRepository.SORT_ALBUM, "按专辑排序"),
        AppearanceOption(MediaLibraryRepository.SORT_DURATION, "按时长排序（长→短）"),
        AppearanceOption(MediaLibraryRepository.SORT_YEAR, "按年份排序（新→旧）"),
    )

    /** 专辑页排序选项；id 与 `LibraryOrdering.ALBUM_SORT_*` 对齐。 */
    val albumSortOptions = listOf(
        AppearanceOption(com.melody.player.data.LibraryOrdering.ALBUM_SORT_TITLE_ASC, "A-Z"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.ALBUM_SORT_TITLE_DESC, "Z-A"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.ALBUM_SORT_ARTIST, "按艺术家排序"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.ALBUM_SORT_YEAR, "按年份排序（新→旧）"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.ALBUM_SORT_RECENT, "按添加时间排序"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.ALBUM_SORT_SONG_COUNT, "按歌曲数量排序"),
    )

    /** 艺术家页排序选项；id 与 `LibraryOrdering.ARTIST_SORT_*` 对齐。 */
    val artistSortOptions = listOf(
        AppearanceOption(com.melody.player.data.LibraryOrdering.ARTIST_SORT_NAME_ASC, "A-Z"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.ARTIST_SORT_NAME_DESC, "Z-A"),
    )

    /** 歌单页排序选项；id 与 `LibraryOrdering.PLAYLIST_SORT_*` 对齐。 */
    val playlistSortOptions = listOf(
        AppearanceOption(com.melody.player.data.LibraryOrdering.PLAYLIST_SORT_NAME_ASC, "A-Z"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.PLAYLIST_SORT_NAME_DESC, "Z-A"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.PLAYLIST_SORT_RECENT, "最近创建"),
        AppearanceOption(com.melody.player.data.LibraryOrdering.PLAYLIST_SORT_OLDEST, "最早创建"),
    )

    /** 18 套播放页主题；默认自适应（10）。 */
    val playbackThemes = listOf(
        AppearanceOption(0, "标准"),
        AppearanceOption(1, "扁平"),
        AppearanceOption(2, "全屏"),
        AppearanceOption(3, "简约"),
        AppearanceOption(4, "模糊"),
        AppearanceOption(5, "纯色"),
        AppearanceOption(6, "卡片"),
        AppearanceOption(7, "迷你"),
        AppearanceOption(8, "极简"),
        AppearanceOption(9, "模糊卡片"),
        AppearanceOption(10, "自适应"),
        AppearanceOption(11, "Material"),
        AppearanceOption(12, "贴合"),
        AppearanceOption(14, "半露"),
        AppearanceOption(15, "圆形"),
        AppearanceOption(16, "经典"),
        AppearanceOption(17, "渐变"),
        AppearanceOption(18, "MD3"),
    )

    /** 6 种封面样式。 */
    val coverStyles = listOf(
        AppearanceOption(0, "标准"),
        AppearanceOption(1, "扁平"),
        AppearanceOption(2, "圆形"),
        AppearanceOption(3, "卡片"),
        AppearanceOption(4, "全屏"),
        AppearanceOption(5, "全屏卡片"),
    )

    /** 8 种封面切换动效。 */
    val coverTransforms = listOf(
        AppearanceOption(0, "标准"),
        AppearanceOption(1, "层叠"),
        AppearanceOption(2, "景深"),
        AppearanceOption(3, "垂直翻转"),
        AppearanceOption(4, "水平翻转"),
        AppearanceOption(5, "铰链"),
        AppearanceOption(6, "堆叠"),
        AppearanceOption(7, "简单"),
    )

    /** 自定义主色色板；第一个 0 表示不覆盖，跟随其他主题设置。 */
    val accentColors = listOf(
        AccentOption(0, "跟随主题"),
        AccentOption(0xFF6750A4.toInt(), "紫罗兰"),
        AccentOption(0xFF3F51B5.toInt(), "靛蓝"),
        AccentOption(0xFF1565C0.toInt(), "海蓝"),
        AccentOption(0xFF0097A7.toInt(), "湖蓝"),
        AccentOption(0xFF00796B.toInt(), "青绿"),
        AccentOption(0xFF2E7D32.toInt(), "森林绿"),
        AccentOption(0xFFC25E00.toInt(), "橙色"),
        AccentOption(0xFFB3261E.toInt(), "朱红"),
        AccentOption(0xFFC2185B.toInt(), "玫红"),
        AccentOption(0xFF7B1FA2.toInt(), "紫红"),
        AccentOption(0xFF795548.toInt(), "咖啡棕"),
        AccentOption(0xFF546E7A.toInt(), "蓝灰"),
    )

    /** 语言选项：系统默认 + 8 种具体语言。 */
    val languages = listOf(
        LanguageOption("auto", "跟随系统"),
        LanguageOption("zh-CN", "简体中文"),
        LanguageOption("zh-TW", "繁體中文"),
        LanguageOption("en", "English"),
        LanguageOption("ja", "日本語"),
        LanguageOption("ko", "한국어"),
        LanguageOption("es", "Español"),
        LanguageOption("fr", "Français"),
        LanguageOption("de", "Deutsch"),
    )

    fun labelOf(options: List<AppearanceOption>, id: Int): String =
        options.firstOrNull { it.id == id }?.label ?: options.firstOrNull()?.label.orEmpty()
}
