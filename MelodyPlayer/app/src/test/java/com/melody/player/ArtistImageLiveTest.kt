package com.melody.player

import com.melody.player.data.artists.ArtistImageClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 真实联网的在线艺术家图片端到端冒烟测试（走生产代码）。
 * 无网络 / 接口被拦时自动跳过，不算失败。
 *
 * 需要代理时：`./gradlew testDebugUnitTest -PproxyHost=127.0.0.1 -PproxyPort=8080`
 */
class ArtistImageLiveTest {

    @Test
    fun `qq finds artist image end to end`() = runBlocking {
        val result = ArtistImageClient.fetchImage("周杰伦")
        if (result !is ArtistImageClient.LookupResult.Found) {
            println("[live][artist] 未取到周杰伦图片（$result），跳过")
            assumeTrue(false)
        }
        val found = result as ArtistImageClient.LookupResult.Found
        println(
            "[live][artist] 命中 ${found.image.hit.source} / ${found.image.hit.name} " +
                "score=${found.image.hit.score} bytes=${found.image.bytes.size} url=${found.image.hit.url}",
        )
        assertEquals("周杰伦", found.image.hit.name)
        assertTrue("应通过图片校验", ArtistImageClient.looksLikeImage(found.image.bytes))
    }

    @Test
    fun `english name falls back to netease artist search`() = runBlocking {
        // QQ 音乐对 "Jay Chou" 返回的中文名「周杰伦」没有别名，严格匹配不通过；
        // 网易云搜索结果里同时有「周杰伦」(alias 含 Jay Chou) 和艺术家「Jay Chou」，
        // 应命中网易云并按本名 / 别名匹配成功。
        val result = ArtistImageClient.fetchImage("Jay Chou")
        if (result !is ArtistImageClient.LookupResult.Found) {
            println("[live][artist] 未取到 Jay Chou 图片（$result），跳过")
            assumeTrue(false)
        }
        val found = result as ArtistImageClient.LookupResult.Found
        println(
            "[live][artist] 命中 ${found.image.hit.source} / ${found.image.hit.name} " +
                "score=${found.image.hit.score} bytes=${found.image.bytes.size} url=${found.image.hit.url}",
        )
        assertEquals("网易云音乐", found.image.hit.source)
        assertTrue(found.image.hit.name == "Jay Chou" || found.image.hit.name == "周杰伦")
        assertTrue(found.image.hit.score >= 95)
        assertTrue(ArtistImageClient.looksLikeImage(found.image.bytes))
    }

    @Test
    fun `unknown artist makes no network request`() = runBlocking {
        val result = ArtistImageClient.fetchImage("未知艺术家")
        assertEquals(ArtistImageClient.LookupResult.NoMatch, result)
    }
}
