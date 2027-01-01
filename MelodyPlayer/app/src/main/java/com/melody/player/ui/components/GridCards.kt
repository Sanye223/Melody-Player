package com.melody.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.melody.player.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melody.player.data.model.Album
import com.melody.player.data.model.Artist
import com.melody.player.data.model.Track

/**
 * 首页与列表页共用的网格卡片（专辑 / 艺术家两种数据）。
 *
 * 样式编号与 `AppearanceOptions` / `SettingsRepository` 中的定义一一对应：
 * - 首页：`homeGridStyles`（0 圆形 / 1 彩色卡片 / 2 卡片 / 3 小卡片 / 4 方形卡片）；
 * - 列表：`listGridStyles`（0 网格 / 1 卡片 / 2 彩色卡片 / 3 圆形 / 4 图片 / 5 渐变图片）。
 *
 * 配色全部取自 `MaterialTheme.colorScheme`，不逐项解析封面取色；彩色卡片按条目顺序
 * 轮换 primary / secondary / tertiary 三组容器色，保证深浅主题下都有足够对比度。
 * 卡片内部只负责外观与点击，不持有任何业务状态，页面负责读 `LocalDisplayPreferences`。
 */

/** 首页卡片样式编号（5 种），与 `AppearanceOptions.homeGridStyles` 的 id 对齐。 */
object HomeGridStyle {
    const val CIRCLE = 0
    const val COLOR_CARD = 1
    const val CARD = 2
    const val SMALL_CARD = 3
    const val SQUARE_CARD = 4
    const val COUNT = 5

    /** 越界编号兜底到最近的合法样式，避免设置数据损坏时卡片空白。 */
    fun normalize(style: Int): Int = style.coerceIn(0, COUNT - 1)
}

/** 列表页网格样式编号（6 种），与 `AppearanceOptions.listGridStyles` 的 id 对齐。 */
object ListGridStyle {
    const val GRID = 0
    const val CARD = 1
    const val COLOR_CARD = 2
    const val CIRCLE = 3
    const val IMAGE = 4
    const val GRADIENT_IMAGE = 5
    const val COUNT = 6

    /** 越界编号兜底到最近的合法样式，避免设置数据损坏时卡片空白。 */
    fun normalize(style: Int): Int = style.coerceIn(0, COUNT - 1)
}

/** 首页卡片样式的越界保护，页面传入前与卡片内部都会调用（幂等）。 */
fun normalizeHomeGridStyle(style: Int): Int = HomeGridStyle.normalize(style)

/** 列表网格样式的越界保护，页面传入前与卡片内部都会调用（幂等）。 */
fun normalizeListGridStyle(style: Int): Int = ListGridStyle.normalize(style)

/**
 * 首页卡片宽度（dp），按样式与数据类型（专辑 / 艺术家）取值。
 *
 * 默认样式必须保持 2.13 的尺寸节奏：艺术家「圆形」104dp、专辑「方形卡片」152dp
 * （对应原 `ArtistMiniCard` / `AlbumMiniCard` 的宽度）。
 */
internal fun homeCardWidthDp(style: Int, isArtist: Boolean): Int = when (normalizeHomeGridStyle(style)) {
    HomeGridStyle.CIRCLE -> if (isArtist) 104 else 132
    HomeGridStyle.COLOR_CARD -> if (isArtist) 112 else 152
    HomeGridStyle.CARD -> if (isArtist) 112 else 152
    HomeGridStyle.SMALL_CARD -> if (isArtist) 88 else 112
    else -> if (isArtist) 104 else 152
}

/** 彩色卡片第 [index] 张使用哪一组主题容器色（0 / 1 / 2），负数也安全。 */
internal fun gridColorSlot(index: Int): Int = ((index % 3) + 3) % 3

/** 专辑 / 艺术家两种模型归一化后的卡片展示字段。 */
private data class GridCardData(
    val albumId: Long,
    val title: String,
    val subtitle: String,
    /** 非空表示这是艺术家卡片：用 ArtistArt（自定义图 → 在线图 → albumId 对应专辑封面兜底）。 */
    val artistName: String? = null,
)

private fun Album.toCardData(): GridCardData = GridCardData(
    albumId = id,
    title = title,
    subtitle = artist,
)

private fun Artist.toHomeCardData(): GridCardData = GridCardData(
    albumId = tracks.firstOrNull()?.albumId ?: 0L,
    title = name,
    subtitle = "$albumCount 张专辑",
    artistName = name,
)

private fun Artist.toListCardData(): GridCardData = GridCardData(
    albumId = tracks.firstOrNull()?.albumId ?: 0L,
    title = name,
    // 列表页沿用原来列表行的信息量：专辑数 + 歌曲数。
    subtitle = "$albumCount 张专辑 · ${tracks.size} 首歌",
    artistName = name,
)

// ---------------------------------------------------------------- 首页卡片（横向滚动）

/**
 * 首页专辑卡片，按 [style]（0~4）渲染；默认的 `SQUARE_CARD` 与 2.13 的
 * `AlbumMiniCard` 外观、尺寸完全一致。
 */
@Composable
fun HomeAlbumCard(
    album: Album,
    style: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    HomeGridCard(
        data = album.toCardData(),
        style = style,
        index = index,
        isArtist = false,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 首页艺术家卡片，按 [style]（0~4）渲染；默认的 `CIRCLE` 与 2.13 的
 * `ArtistMiniCard` 外观、尺寸完全一致。
 */
@Composable
fun HomeArtistCard(
    artist: Artist,
    style: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    HomeGridCard(
        data = artist.toHomeCardData(),
        style = style,
        index = index,
        isArtist = true,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun HomeGridCard(
    data: GridCardData,
    style: Int,
    index: Int,
    isArtist: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalized = normalizeHomeGridStyle(style)
    val cardWidth = homeCardWidthDp(normalized, isArtist).dp

    when (normalized) {
        HomeGridStyle.COLOR_CARD -> {
            // 彩色卡片：整张卡片铺主题容器色，文字用对应的 on* 前景色。
            val (container, content) = colorfulCardColors(index)
            Column(
                modifier = modifier
                    .width(cardWidth)
                    .clip(RoundedCornerShape(20.dp))
                    .background(container)
                    .clickable(onClick = onClick)
                    .padding(10.dp),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = RoundedCornerShape(14.dp),
                    iconFraction = 0.28f,
                )
                Spacer(Modifier.height(8.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    titleColor = content,
                    subtitleColor = content.copy(alpha = 0.72f),
                )
            }
        }

        HomeGridStyle.CARD -> {
            // 卡片：中性容器底（surfaceContainerHigh），封面与文字都收在卡片里。
            Column(
                modifier = modifier
                    .width(cardWidth)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onClick)
                    .padding(10.dp),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = RoundedCornerShape(14.dp),
                    iconFraction = 0.28f,
                )
                Spacer(Modifier.height(8.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HomeGridStyle.SMALL_CARD -> {
            // 小卡片：更窄的紧凑卡片（专辑 112dp / 艺术家 88dp），圆角与间距同步收小。
            Column(
                modifier = modifier
                    .width(cardWidth)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(onClick = onClick)
                    .padding(6.dp),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = RoundedCornerShape(10.dp),
                    iconFraction = if (isArtist) 0.4f else 0.3f,
                )
                Spacer(Modifier.height(6.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HomeGridStyle.CIRCLE -> {
            // 圆形：圆形封面 + 居中文字；首页艺术家默认样式，保持 104dp 宽。
            Column(
                modifier = modifier
                    .width(cardWidth)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClick)
                    .padding(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = CircleShape,
                    iconFraction = if (isArtist) 0.4f else 0.36f,
                )
                Spacer(Modifier.height(8.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        else -> {
            // 方形卡片：首页专辑默认样式（4），与 2.13 的 AlbumMiniCard 一致（152dp）。
            Column(
                modifier = modifier
                    .width(cardWidth)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClick)
                    .padding(2.dp),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = RoundedCornerShape(16.dp),
                    iconFraction = 0.28f,
                )
                Spacer(Modifier.height(8.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 列表页卡片（网格）

/**
 * 列表页专辑网格卡片，按 [style]（0~5）渲染；默认的 `GRID` 与 2.13 的
 * `AlbumCard` 外观一致，外层由 `LazyVerticalGrid` 的单元格决定宽度。
 */
@Composable
fun ListAlbumCard(
    album: Album,
    style: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    ListGridCard(
        data = album.toCardData(),
        style = style,
        index = index,
        isArtist = false,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 列表页艺术家网格卡片，按 [style]（0~5）渲染；默认的 `CIRCLE` 提供圆形头像 +
 * 居中姓名与「X 张专辑 · Y 首歌」的现有列表信息。
 */
@Composable
fun ListArtistCard(
    artist: Artist,
    style: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    ListGridCard(
        data = artist.toListCardData(),
        style = style,
        index = index,
        isArtist = true,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 歌曲页在「网格大小」大于 1 时使用的歌曲卡片。
 *
 * 视觉样式仍复用列表页的 6 种 [ListGridStyle]（正常 / 卡片 / 彩色卡片 / 圆形 /
 * 图片 / 渐变图片），标题与副标题换成歌名 / 艺术家；右上角叠放歌曲的更多菜单，
 * 当前播放曲在左上角显示均衡器小标。网格大小为 1 时歌曲页仍显示原来的
 * [SongRow] 列表行，保持默认外观不变。
 */
@Composable
fun ListSongCard(
    track: Track,
    style: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    isCurrent: Boolean = false,
) {
    val data = GridCardData(
        albumId = track.albumId,
        title = track.title,
        subtitle = track.artist,
    )
    Box(modifier = modifier.fillMaxWidth()) {
        ListGridCard(
            data = data,
            style = style,
            index = index,
            isArtist = false,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "正在播放",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        SongMenuButton(
            track = track,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp),
        )
    }
}

@Composable
private fun ListGridCard(
    data: GridCardData,
    style: Int,
    index: Int,
    isArtist: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalized = normalizeListGridStyle(style)
    val iconFraction = if (isArtist) 0.36f else 0.28f

    when (normalized) {
        ListGridStyle.CARD -> {
            // 卡片：中性容器底 + 内边距，封面与文字都在卡片内部。
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onClick)
                    .padding(10.dp),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = RoundedCornerShape(14.dp),
                    iconFraction = iconFraction,
                )
                Spacer(Modifier.height(8.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        ListGridStyle.COLOR_CARD -> {
            // 彩色卡片：按条目顺序轮换主题容器色，不解析封面取色。
            val (container, content) = colorfulCardColors(index)
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(container)
                    .clickable(onClick = onClick)
                    .padding(10.dp),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = RoundedCornerShape(14.dp),
                    iconFraction = iconFraction,
                )
                Spacer(Modifier.height(8.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    titleColor = content,
                    subtitleColor = content.copy(alpha = 0.72f),
                )
            }
        }

        ListGridStyle.CIRCLE -> {
            // 圆形：圆形封面 + 居中文字；艺术家列表默认样式。
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onClick)
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = CircleShape,
                    iconFraction = if (isArtist) 0.4f else 0.36f,
                )
                Spacer(Modifier.height(8.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        ListGridStyle.IMAGE -> {
            // 图片：方形封面铺满整格，底部压暗色渐变，白色标题 / 副标题直接叠在图上。
            val scrim = MaterialTheme.colorScheme.scrim
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onClick),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(14.dp),
                    iconFraction = iconFraction,
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    scrim.copy(alpha = 0f),
                                    scrim.copy(alpha = 0f),
                                    scrim.copy(alpha = 0.86f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(10.dp),
                ) {
                    CardText(
                        title = data.title,
                        subtitle = data.subtitle,
                        titleColor = Color.White,
                        subtitleColor = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }

        ListGridStyle.GRADIENT_IMAGE -> {
            // 渐变图片：与「图片」同为大图叠字，但底部改用主题主色渐变（onPrimary 文字），
            // 圆角也更大一圈，和纯黑压暗的「图片」一眼可分。
            val primary = MaterialTheme.colorScheme.primary
            val onPrimary = MaterialTheme.colorScheme.onPrimary
            val shape = RoundedCornerShape(18.dp)
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(shape)
                    .clickable(onClick = onClick),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier.fillMaxSize(),
                    shape = shape,
                    iconFraction = iconFraction,
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    primary.copy(alpha = 0f),
                                    primary.copy(alpha = 0.45f),
                                    primary.copy(alpha = 0.94f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(10.dp),
                ) {
                    CardText(
                        title = data.title,
                        subtitle = data.subtitle,
                        titleColor = onPrimary,
                        subtitleColor = onPrimary.copy(alpha = 0.85f),
                    )
                }
            }
        }

        else -> {
            // 网格（0）：专辑列表默认样式，与 2.13 的 AlbumCard 一致（无容器底、16dp 圆角）。
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClick)
                    .padding(4.dp),
            ) {
                GridCardArt(
                    data = data,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    shape = RoundedCornerShape(16.dp),
                    iconFraction = 0.28f,
                )
                Spacer(Modifier.height(10.dp))
                CardText(
                    title = data.title,
                    subtitle = data.subtitle,
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 共用小部件

/**
 * 卡片封面：艺术家卡片走 [ArtistArt]（自定义图 → 在线图 → 专辑封面兜底），
 * 专辑 / 歌曲卡片保持 [AlbumArt]。
 */
@Composable
private fun GridCardArt(
    data: GridCardData,
    modifier: Modifier,
    shape: Shape,
    iconFraction: Float,
) {
    if (data.artistName != null) {
        ArtistArt(
            artistName = data.artistName,
            fallbackAlbumId = data.albumId,
            modifier = modifier,
            shape = shape,
            iconFraction = iconFraction,
        )
    } else {
        AlbumArt(
            albumId = data.albumId,
            modifier = modifier,
            shape = shape,
            iconFraction = iconFraction,
        )
    }
}

/** 卡片文字区：单行省略、不裁切，颜色 / 对齐由样式决定。 */
@Composable
private fun CardText(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleSmall,
    subtitleStyle: TextStyle = MaterialTheme.typography.bodySmall,
    titleColor: Color = Color.Unspecified,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign: TextAlign? = null,
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = titleStyle,
            color = titleColor,
            textAlign = textAlign,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = subtitleStyle,
            color = subtitleColor,
            textAlign = textAlign,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 彩色卡片配色：primaryContainer → secondaryContainer → tertiaryContainer 轮换。 */
@Composable
private fun colorfulCardColors(index: Int): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when (gridColorSlot(index)) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
}
