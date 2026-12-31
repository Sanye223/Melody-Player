package com.melody.player

import com.melody.player.data.ReleaseNoteBlock
import com.melody.player.data.ReleaseNotesHtml
import com.melody.player.data.ReleaseNotesParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** GitHub Release 页面 HTML → Markdown → 更新弹窗块列表的兜底解析。 */
class ReleaseNotesHtmlTest {

    private val pageHtml = """
        <html><body>
        <div class="release-header"><h1>Melody Player 2.19.0</h1></div>
        <div data-pjax="true" data-test-selector="body-content" data-view-component="true" class="markdown-body tmp-my-3"><p>本地优先的 Android 音乐播放器，以 <strong>GPL-3.0</strong> 开源。</p>
        <h2>2.19.0 更新</h2>
        <h3>2.19.0：播放页操作按钮自定义</h3>
        <ul>
        <li><strong>默认 5 个操作按钮</strong>：播放页封面页操作行从 3 个补齐为 5 个</li>
        <li>支持 <code>player_action_buttons</code> 持久化与 <a href="https://example.com/notes">查看说明</a></li>
        </ul>
        <h2>安装</h2>
        <ol>
        <li>下载 <code>Melody-Player-2.19.0-release.apk</code></li>
        </ol>
        </div>
        <footer>页面其它内容</footer>
        </body></html>
    """.trimIndent()

    @Test
    fun `从 Release 页面 HTML 提取正文并只保留更新小节`() {
        val blocks = ReleaseNotesParser.parse(ReleaseNotesHtml.extractMarkdown(pageHtml))

        assertEquals(
            listOf(
                ReleaseNoteBlock.Heading("2.19.0：播放页操作按钮自定义"),
                ReleaseNoteBlock.Bullet("默认 5 个操作按钮：播放页封面页操作行从 3 个补齐为 5 个"),
                ReleaseNoteBlock.Bullet("支持 player_action_buttons 持久化与 查看说明"),
            ),
            blocks,
        )
    }

    @Test
    fun `只取 markdown-body 容器并停在配对的闭合标签`() {
        val markdown = ReleaseNotesHtml.extractMarkdown(pageHtml)

        assertTrue(markdown.contains("## 2.19.0 更新"))
        assertFalse(markdown.contains("release-header"))
        assertFalse(markdown.contains("页面其它内容"))
        assertFalse(markdown.contains("data-pjax"))
    }

    @Test
    fun `嵌套 div 不会截断正文`() {
        val html = """
            <div class="markdown-body"><p>第一段</p><div class="note"><p>内嵌说明</p></div><p>第二段</p></div>
            <div class="markdown-body"><p>不该取到的第二份</p></div>
        """.trimIndent()

        val markdown = ReleaseNotesHtml.extractMarkdown(html)

        assertTrue(markdown.contains("第一段"))
        assertTrue(markdown.contains("内嵌说明"))
        assertTrue(markdown.contains("第二段"))
        assertFalse(markdown.contains("不该取到的第二份"))
    }

    @Test
    fun `HTML 实体被还原且小于号不会被当成标签吞掉`() {
        val html = """<div class="markdown-body"><p>A &amp; B &lt; C &#39;quote&#39; &quot;x&quot; &#x4e2d; &nbsp;end</p></div>"""

        val blocks = ReleaseNotesParser.parse(ReleaseNotesHtml.extractMarkdown(html))

        assertEquals(
            listOf(ReleaseNoteBlock.Paragraph("A & B < C 'quote' \"x\" 中 end")),
            blocks,
        )
    }

    @Test
    fun `粗体斜体与行内代码在 HTML 层保留为可读文本`() {
        val html = """<div class="markdown-body"><p><strong>粗体</strong>、<em>斜体</em>与<code>行内代码</code></p></div>"""

        val blocks = ReleaseNotesParser.parse(ReleaseNotesHtml.extractMarkdown(html))

        assertEquals(listOf(ReleaseNoteBlock.Paragraph("粗体、斜体与行内代码")), blocks)
    }

    @Test
    fun `段落内换行与有序列表转成条目`() {
        val html = """<div class="markdown-body"><p>第一行<br>第二行</p><ol><li>条目一</li><li>条目二</li></ol></div>"""

        val markdown = ReleaseNotesHtml.extractMarkdown(html)

        assertTrue(markdown.contains("第一行\n第二行"))
        assertTrue(markdown.contains("- 条目一"))
        assertTrue(markdown.contains("- 条目二"))
    }

    @Test
    fun `页面没有 markdown-body 或为空时返回空字符串`() {
        assertEquals("", ReleaseNotesHtml.extractMarkdown(""))
        assertEquals("", ReleaseNotesHtml.extractMarkdown("<html><body><p>没有正文容器</p></body></html>"))
        assertNull(ReleaseNotesHtml.extractBodyHtml("<div class=\"other\">x</div>"))
    }

    @Test
    fun `class 属性在 markdown-body 之后也能识别`() {
        val html = """<div id="release" data-x="1" class="tmp-my-3 markdown-body"><p>正文</p></div>"""

        assertEquals("正文", ReleaseNotesHtml.extractMarkdown(html))
    }
}
