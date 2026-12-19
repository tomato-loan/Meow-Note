package com.tomato.miaoji

import com.tomato.miaoji.data.Clip
import com.tomato.miaoji.data.MdImport
import com.tomato.miaoji.data.WebDav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipImportTest {
    @Test
    fun parsesOpenGraph() {
        val html =
            """<html><head><title>备用标题</title><meta property="og:title" content="喵记 &amp; 笔记"><meta name="description" content="一款笔记应用"><meta property="og:site_name" content="喵记官网"></head></html>"""
        val c = Clip.parse("https://note.tomato.loan/a", html)
        assertEquals("喵记 & 笔记", c.title)
        assertEquals("一款笔记应用", c.summary)
        assertEquals("喵记官网", c.site)
        assertTrue(c.toMarkdown("值得一读").contains("[喵记 & 笔记](https://note.tomato.loan/a)"))
    }

    @Test
    fun fallsBackToTitleAndHost() {
        val c = Clip.parse("https://www.example.com/p", "<title>\n  Example   Page </title>")
        assertEquals("Example Page", c.title)
        assertEquals("example.com", c.site)
        assertEquals("https://b23.tv/abc", Clip.firstUrl("看看这个 https://b23.tv/abc。很好"))
    }

    @Test
    fun importsObsidianNote() {
        val raw =
            "---\ntitle: 读书笔记\ntags:\n  - 读书\n  - 心理学\ncreated: 2025-03-04\n---\n# 读书笔记\n正文 ![[cover.png]] 结尾\n![图](img/a%20b.jpg)\n[[另一篇]]"
        val p =
            MdImport.parse("file.md", raw) { name ->
                if (name == "cover.png") "c1.jpg" else if (name == "a b.jpg") "c2.jpg" else null
            }
        assertEquals("读书笔记", p.title)
        assertTrue(p.body.contains("正文\n![img](c1.jpg)\n结尾"))
        assertTrue(p.body.contains("![img](c2.jpg)"))
        assertTrue(p.body.contains("[[另一篇]]"))
        assertTrue(p.body.endsWith("#读书 #心理学"))
        assertTrue((p.created ?: 0) > 0)
    }

    @Test
    fun webdavPropfindParse() {
        val xml =
            """<d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/%E5%96%B5%E8%AE%B0/</d:href></d:response>
            <d:response><d:href>/dav/%E5%96%B5%E8%AE%B0/%E5%96%B5%E8%AE%B0%E5%A4%87%E4%BB%BD-20261212-0100.zip</d:href><d:propstat><d:prop><d:getcontentlength>2048</d:getcontentlength></d:prop></d:propstat></d:response>
            <D:response><D:href>/dav/x.mjenc</D:href><D:propstat><D:prop><D:getcontentlength>10</D:getcontentlength></D:prop></D:propstat></D:response></d:multistatus>"""
        val files = WebDav.parse(xml)
        assertEquals(2, files.size)
        assertEquals("喵记备份-20261212-0100.zip", files.first { it.name.endsWith(".zip") }.name)
        assertEquals(2048L, files.first { it.name.endsWith(".zip") }.size)
    }
}
