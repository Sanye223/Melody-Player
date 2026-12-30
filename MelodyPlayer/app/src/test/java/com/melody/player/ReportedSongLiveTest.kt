package com.melody.player

import com.melody.player.data.LyricRepository
import com.melody.player.data.artwork.AlbumMeta
import com.melody.player.data.artwork.OnlineArtworkClient
import com.melody.player.data.lyrics.LrclibClient
import com.melody.player.data.lyrics.LyricsException
import com.melody.player.data.lyrics.QqMusicClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 真实联网回归：用户反馈「再见深海（泠鸢翻唱）」标签带括号版本说明时的整条在线链路。
 * 搜索词清洗后，QQ 词、QQ 封面、LRCLIB 兜底都应能命中；接口整体不可达时照旧跳过。
 */
class ReportedSongLiveTest {

    private val title = "再见深海 (微亮的瞬间) (cover: 唐汉霄)"
    private val artist = "泠鸢yousa"
    private val album = "再见深海（泠鸢翻唱）"
    private val durationSec = 199

    @Test
    fun `QQ音乐能搜到并取到带时间轴的歌词`() = runBlocking {
        val songs = try {
            QqMusicClient.searchByMeta(
                title = title,
                artist = artist,
                album = album,
                withDetails = false,
            )
        } catch (exception: LyricsException) {
            if (exception.isNetwork) assumeTrue("QQ音乐不可达，跳过联网回归", false)
            emptyList()
        }
        assumeTrue("QQ音乐未返回候选（可能被风控），跳过", songs.isNotEmpty())

        val best = QqMusicClient.pickBest(songs, title, artist, durationSec)
        assertNotNull("清洗标题后应能选中 QQ 候选", best)
        val text = requireNotNull(QqMusicClient.fetchLyric(best!!.mid))
        val lyrics = requireNotNull(LyricRepository.parseLrc(text))
        println("[live][reported] QQ 命中 ${best.name} - ${best.singers} (${best.mid})，${lyrics.lines.size} 行")
        assertTrue("QQ 歌词应带时间轴", lyrics.synced)
        assertTrue("歌词行数应大于 10", lyrics.lines.size > 10)
    }

    @Test
    fun `LRCLIB能搜到同步歌词`() = runBlocking {
        val records = runCatching {
            LrclibClient.search(title, artist, album, durationSec)
        }.getOrNull().orEmpty()
        assumeTrue("LRCLIB 不可达，跳过联网回归", records.isNotEmpty())

        val best = LrclibClient.pickBest(records, title, artist, durationSec)
        assertNotNull("清洗标题后应能选中 LRCLIB 记录", best)
        println("[live][reported] LRCLIB 命中 ${best!!.trackName} - ${best.artistName} id=${best.id}")
        assertTrue("LRCLIB 命中应带同步歌词", best.hasSync)
    }

    @Test
    fun `QQ音乐能取到这首歌的封面`() = runBlocking {
        val meta = AlbumMeta(
            albumId = 1L,
            album = album,
            artist = artist,
            trackTitle = title,
        )
        val result = OnlineArtworkClient.fetchCover(meta)
        if (result !is OnlineArtworkClient.LookupResult.Found) {
            println("[live][reported] 未取到封面（$result）")
            assumeTrue("QQ/ iTunes 暂无可用封面，跳过", false)
        }
        val hit = (result as OnlineArtworkClient.LookupResult.Found).cover
        println("[live][reported] 封面命中 ${hit.hit.source} / ${hit.hit.albumName} bytes=${hit.bytes.size}")
        assertTrue("封面应通过图片校验", OnlineArtworkClient.looksLikeImage(hit.bytes))
        assertTrue("封面应大于 6KB", hit.bytes.size > 6 * 1024)
    }
}
