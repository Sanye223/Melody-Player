package com.melody.player.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.melody.player.data.artists.ArtistImageStore
import com.melody.player.data.model.ArtworkUris
import com.melody.player.ui.LocalOnlineArtistImages
import com.melody.player.ui.LocalOnlineArtwork
import kotlinx.coroutines.delay

/**
 * 艺术家图片：优先显示自定义图片或已缓存的在线图片，没有时退回专辑封面（首张专辑）。
 *
 * 与上游 RetroMusicPlayer 相同的降级链路（自定义图 → 在线图 → 专辑封面），
 * 但把 Glide 的 Deezer 模型换成：本地 ContentProvider（content://<pkg>.artwork/artist/<key>）
 * + 国内可达的 QQ 音乐 / 网易云音乐在线源（见 [ArtistImageStore]）。
 *
 * - 在线获取只在 [onlineEnabled] 开启时按需触发一次；关闭开关后已有图片照常显示；
 * - 命中后把图片版本号（文件修改时间）写进 Uri query，换掉 Coil 的缓存 key；
 * - 加载失败 / 没有图片时完全静默，底下的专辑封面始终可见，不出现空白或布局跳动。
 */
@Composable
fun ArtistArt(
    artistName: String,
    fallbackAlbumId: Long,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    iconFraction: Float = 0.4f,
    onlineEnabled: Boolean = LocalOnlineArtistImages.current,
    refreshToken: Any? = null,
) {
    val context = LocalContext.current
    val key = remember(artistName) { ArtistImageStore.keyFor(artistName) }

    // 磁盘上当前图片的版本（自定义图 / 在线缓存的修改时间）；refreshToken 变化时重新读取
    val storedRevision = remember(artistName, refreshToken) {
        ArtistImageStore.revision(context, key)
    }
    // 在线获取成功后的版本
    var fetchedRevision by remember(artistName) { mutableLongStateOf(0L) }
    val revision = maxOf(storedRevision, fetchedRevision)
    val hasArtistImage = revision > 0L

    LaunchedEffect(artistName, onlineEnabled) {
        if (artistName.isBlank() || !onlineEnabled) return@LaunchedEffect
        when (ArtistImageStore.ensure(context, artistName)) {
            ArtistImageStore.Result.FETCHED -> {
                fetchedRevision = maxOf(ArtistImageStore.revision(context, key), 1L)
            }

            ArtistImageStore.Result.BUSY -> {
                // 同名艺术家卡片共用缓存键：另一张卡片正在请求时，等它落盘后刷新本卡片
                repeat(BUSY_POLL_COUNT) {
                    delay(BUSY_POLL_INTERVAL_MS)
                    val revision = ArtistImageStore.revision(context, key)
                    if (revision > 0L) {
                        fetchedRevision = revision
                        return@LaunchedEffect
                    }
                }
            }

            ArtistImageStore.Result.HAVE_LOCAL -> {
                val revision = ArtistImageStore.revision(context, key)
                if (revision > 0L) fetchedRevision = revision
            }

            else -> Unit
        }
    }

    Box(
        modifier = modifier.clip(shape),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        // 底层：首张专辑封面（内嵌 / 在线封面缓存）；只有还没有艺术家图时才允许在线补全专辑封面
        AlbumArt(
            albumId = fallbackAlbumId,
            modifier = Modifier.fillMaxSize(),
            shape = shape,
            iconFraction = iconFraction,
            onlineEnabled = if (hasArtistImage) false else LocalOnlineArtwork.current,
        )
        if (hasArtistImage) {
            AsyncImage(
                model = ArtworkUris.forArtist(key, revision),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** 同一艺术家的图片已由其它卡片请求中时，最多轮询约 6 秒等待结果落盘。 */
private const val BUSY_POLL_COUNT = 20
private const val BUSY_POLL_INTERVAL_MS = 300L
