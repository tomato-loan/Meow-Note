package com.tomato.miaoji

import com.tomato.miaoji.data.Clip
import com.tomato.miaoji.data.CodeLexer
import com.tomato.miaoji.data.Crypto
import com.tomato.miaoji.data.Diff
import com.tomato.miaoji.data.DiffKind
import com.tomato.miaoji.data.Legibility
import com.tomato.miaoji.data.Markdown
import com.tomato.miaoji.data.Md
import com.tomato.miaoji.data.MdImport
import com.tomato.miaoji.data.Merge
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.OnThisDay
import com.tomato.miaoji.data.Query
import com.tomato.miaoji.data.Related
import com.tomato.miaoji.data.SmartFolder
import com.tomato.miaoji.data.Step
import com.tomato.miaoji.data.TableModel
import com.tomato.miaoji.data.TagOps
import com.tomato.miaoji.data.Todo
import com.tomato.miaoji.data.Tok
import com.tomato.miaoji.data.WebDav
import com.tomato.miaoji.data.WrongPasswordException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class QueryTest {
    private val work = Note(id = "a", title = "周会纪要", body = "讨论 #工作/周报 进度\n- [ ] 发纪要\n![img](x.jpg)", folderId = "f1", pinned = true, updated = 1_765_000_000_000)
    private val trip = Note(id = "b", title = "周末去海边", body = "带上防晒 #旅行\n- [x] 订民宿", updated = 1_700_000_000_000)
    private val names = { id: String? -> if (id == "f1") "工作" else null }

    @Test fun parsesOperators() {
        val q = Query.parse("""tag:旅行 in:工作 has:image is:pinned -草稿 "周 会" after:2026-01-01""")
        assertEquals(listOf("旅行"), q.tags)
        assertEquals("工作", q.folder)
        assertEquals(setOf("image"), q.has)
        assertEquals(setOf("pinned"), q.flags)
        assertEquals(listOf("草稿"), q.exclude)
        assertEquals(listOf("周 会"), q.words)
        assertTrue(q.after > 0)
    }

    @Test fun matchesTagsWithNesting() {
        assertTrue(Query.parse("#工作").matches(work, names))
        assertFalse(Query.parse("#工作").matches(trip, names))
        assertTrue(Query.parse("tag:旅行").matches(trip, names))
    }

    @Test fun matchesFolderHasAndFlags() {
        assertTrue(Query.parse("in:工作 has:image is:pinned").matches(work, names))
        assertFalse(Query.parse("in:工作").matches(trip, names))
        assertTrue(Query.parse("in:未分类").matches(trip, names))
        assertTrue(Query.parse("is:done").matches(trip, names))
        assertFalse(Query.parse("is:done").matches(work, names))
    }

    @Test fun wordsAndExclusion() {
        assertTrue(Query.parse("海边 防晒").matches(trip, names))
        assertFalse(Query.parse("海边 -防晒").matches(trip, names))
    }

    @Test fun dates() {
        assertTrue(Query.parse("after:2025-06-01").matches(work, names))
        assertFalse(Query.parse("after:2025-06-01").matches(trip, names))
        val bad = Query.parse("after:2025-13-45")
        assertEquals(0L, bad.after)
    }

    @Test fun smartFolderCodec() {
        val list = listOf(SmartFolder("1", "旅行图片", "tag:旅行 has:image"), SmartFolder("2", "待完成", "is:undone"))
        assertEquals(list, SmartFolder.decode(SmartFolder.encode(list)))
        assertEquals(emptyList<SmartFolder>(), SmartFolder.decode("坏数据"))
    }
}

class DiffTest {
    @Test fun detectsAddAndRemove() {
        val d = Diff.lines("a\nb\nc\nd", "a\nB\nc\nd\ne")
        val st = Diff.stat(d)
        assertEquals(2, st.added)
        assertEquals(1, st.removed)
        assertEquals(listOf("a", "b", "B", "c", "d", "e"), d.map { it.text })
        assertEquals(DiffKind.Removed, d[1].kind)
    }

    @Test fun identicalAndEmpty() {
        assertEquals(0, Diff.stat(Diff.lines("x\ny", "x\ny")).added)
        assertEquals(2, Diff.stat(Diff.lines("", "x\ny")).added)
    }

    @Test fun hunksCollapseUnchanged() {
        val old = (1..30).joinToString("\n") { "行$it" }
        val new = old.replace("行15", "第十五行")
        val h = Diff.hunks(Diff.lines(old, new))
        assertTrue(h.contains(null))
        assertTrue(h.size < 12)
    }
}

class RelatedTest {
    private val a = Note(id = "a", title = "番茄工作法", body = "专注 25 分钟，休息 5 分钟。#效率 [[时间管理]]")
    private val b = Note(id = "b", title = "时间管理", body = "番茄工作法让专注变得简单。#效率")
    private val c = Note(id = "c", title = "红烧肉", body = "五花肉切块，冰糖炒色。#菜谱")

    @Test fun relatedPrefersSharedTopic() {
        val r = Related.find(a, listOf(a, b, c))
        assertEquals("b", r.first().first.id)
        assertTrue(r.none { it.first.id == "c" })
    }
}

class TableAndLexerTest {
    @Test fun tableRoundTrip() {
        val md = "| 名称 | 数量 |\n| :---: | ---: |\n| 苹果 | 3 |"
        val t = Markdown.parse(md).filterIsInstance<Md.Table>().first()
        val m = TableModel.from(t).set(1, 1, "5").addRow().addCol()
        val out = m.toMarkdown()
        val back = Markdown.parse(out).filterIsInstance<Md.Table>().first()
        assertEquals(listOf("名称", "数量", ""), back.head)
        assertEquals("5", back.rows[0][1])
        assertEquals(listOf(1, 2, 0), back.align)
        assertEquals(2, back.rows.size)
    }

    @Test fun replaceTableInBody() {
        val body = "前\n| a | b |\n| --- | --- |\n| 1 | 2 |\n后"
        val out = TableModel.replaceAt(body, 1, "| x |\n| --- |\n| y |")
        assertEquals("前\n| x |\n| --- |\n| y |\n后", out)
    }

    @Test fun lexerHighlightsKotlin() {
        val code = "val s = \"hi\" // 注释\nfun main() = 42"
        val spans = CodeLexer.lex(code, "kt")
        fun kind(word: String) = spans.first { code.substring(it.start, it.end).startsWith(word) }.kind
        assertEquals(Tok.Keyword, kind("val"))
        assertEquals(Tok.Str, kind("\"hi\""))
        assertEquals(Tok.Comment, kind("// 注释"))
        assertEquals(Tok.Number, kind("42"))
        assertEquals("Kotlin", CodeLexer.label("kotlin"))
        assertEquals("Python", CodeLexer.label("py"))
    }

    @Test fun lexerPythonComments() {
        val spans = CodeLexer.lex("def f(): # x\n  return 'a'", "python")
        assertTrue(spans.any { it.kind == Tok.Comment })
        assertTrue(spans.any { it.kind == Tok.Keyword })
    }
}

class ClipImportTest {
    @Test fun parsesOpenGraph() {
        val html = """<html><head><title>备用标题</title><meta property="og:title" content="喵记 &amp; 笔记"><meta name="description" content="一款笔记应用"><meta property="og:site_name" content="喵记官网"></head></html>"""
        val c = Clip.parse("https://note.tomato.loan/a", html)
        assertEquals("喵记 & 笔记", c.title)
        assertEquals("一款笔记应用", c.summary)
        assertEquals("喵记官网", c.site)
        assertTrue(c.toMarkdown("值得一读").contains("[喵记 & 笔记](https://note.tomato.loan/a)"))
    }

    @Test fun fallsBackToTitleAndHost() {
        val c = Clip.parse("https://www.example.com/p", "<title>\n  Example   Page </title>")
        assertEquals("Example Page", c.title)
        assertEquals("example.com", c.site)
        assertEquals("https://b23.tv/abc", Clip.firstUrl("看看这个 https://b23.tv/abc。很好"))
    }

    @Test fun importsObsidianNote() {
        val raw = "---\ntitle: 读书笔记\ntags:\n  - 读书\n  - 心理学\ncreated: 2025-03-04\n---\n# 读书笔记\n正文 ![[cover.png]] 结尾\n![图](img/a%20b.jpg)\n[[另一篇]]"
        val p = MdImport.parse("file.md", raw) { name -> if (name == "cover.png") "c1.jpg" else if (name == "a b.jpg") "c2.jpg" else null }
        assertEquals("读书笔记", p.title)
        assertTrue(p.body.contains("正文\n![img](c1.jpg)\n结尾"))
        assertTrue(p.body.contains("![img](c2.jpg)"))
        assertTrue(p.body.contains("[[另一篇]]"))
        assertTrue(p.body.endsWith("#读书 #心理学"))
        assertTrue((p.created ?: 0) > 0)
    }

    @Test fun webdavPropfindParse() {
        val xml = """<d:multistatus xmlns:d="DAV:"><d:response><d:href>/dav/%E5%96%B5%E8%AE%B0/</d:href></d:response>
            <d:response><d:href>/dav/%E5%96%B5%E8%AE%B0/%E5%96%B5%E8%AE%B0%E5%A4%87%E4%BB%BD-20261212-0100.zip</d:href><d:propstat><d:prop><d:getcontentlength>2048</d:getcontentlength></d:prop></d:propstat></d:response>
            <D:response><D:href>/dav/x.mjenc</D:href><D:propstat><D:prop><D:getcontentlength>10</D:getcontentlength></D:prop></D:propstat></D:response></d:multistatus>"""
        val files = WebDav.parse(xml)
        assertEquals(2, files.size)
        assertEquals("喵记备份-20261212-0100.zip", files.first { it.name.endsWith(".zip") }.name)
        assertEquals(2048L, files.first { it.name.endsWith(".zip") }.size)
    }
}

class CryptoTest {
    @Test fun pbkdf2MatchesJdk() {
        val salt = "盐值salt".toByteArray()
        val jdk = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec("喵记密码".toCharArray(), salt, 2000, 256)).encoded
        assertArrayEquals(jdk, Crypto.pbkdf2("喵记密码".toCharArray(), salt, 2000))
    }

    @Test fun roundTripAndWrongPassword() {
        val data = "笔记内容".repeat(500).toByteArray()
        val enc = Crypto.encrypt(data, "abc123".toCharArray(), iterations = 2000)
        assertTrue(Crypto.isEncrypted(enc))
        assertArrayEquals(data, Crypto.decrypt(enc, "abc123".toCharArray()))
        try { Crypto.decrypt(enc, "wrong1".toCharArray()); fail("应当拒绝错误密码") } catch (_: WrongPasswordException) {}
        val tampered = enc.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        try { Crypto.decrypt(tampered, "abc123".toCharArray()); fail("应当发现篡改") } catch (_: WrongPasswordException) {}
    }

    @Test fun streamingMatches() {
        val data = ByteArray(300_000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        Crypto.encryptingStream(out, "pw1234".toCharArray(), iterations = 2000).use { it.write(data) }
        val back = Crypto.decryptingStream(ByteArrayInputStream(out.toByteArray()), "pw1234".toCharArray()).use { it.readBytes() }
        assertArrayEquals(data, back)
        val wrong = runCatching { Crypto.decryptingStream(ByteArrayInputStream(out.toByteArray()), "nope00".toCharArray()).use { it.readBytes() } }
        assertTrue(wrong.isFailure && Crypto.isAuthFailure(wrong.exceptionOrNull()!!))
        assertNotEquals(0, out.size())
    }
}

class OpsTest {
    @Test fun renameAndRemoveTags() {
        val body = "#工作 记录\n- 子 #工作/周报 和 #工作室\n`#工作` 不动"
        val r = TagOps.rename(body, "工作", "职场")
        assertEquals("#职场 记录\n- 子 #职场/周报 和 #工作室\n`#工作` 不动", r)
        val d = TagOps.remove("今天 #旅行 很好\n  - 缩进 #旅行/海边", "旅行")
        assertEquals("今天 很好\n  - 缩进 #旅行/海边", d)
        assertTrue(TagOps.valid("读书/小说"))
        assertFalse(TagOps.valid("有 空格"))
    }

    @Test fun mergeKeepsOrderAndTitles() {
        val a = Note(id = "1", title = "第二", body = "B", created = 20)
        val b = Note(id = "2", title = "第一", body = "A #标签", created = 10, starred = true)
        val m = Merge.notes(listOf(a, b), now = 99)
        assertEquals("## 第一\n\nA #标签\n\n---\n\n## 第二\n\nB", m.body)
        assertTrue(m.starred)
        assertEquals("第一 等 2 条", m.title)
        assertEquals(setOf("标签"), m.tags)
    }

    @Test fun onThisDay() {
        val now = Calendar.getInstance().apply { set(2026, 11, 12, 10, 0) }.timeInMillis
        val lastYear = Calendar.getInstance().apply { set(2025, 11, 12, 9, 0) }.timeInMillis
        val twoMonths = Calendar.getInstance().apply { set(2026, 9, 12, 9, 0) }.timeInMillis
        val other = Calendar.getInstance().apply { set(2025, 11, 11, 9, 0) }.timeInMillis
        val list = OnThisDay.find(listOf(Note(title = "去年", created = lastYear), Note(title = "两月前", created = twoMonths), Note(title = "不是", created = other)), now)
        assertEquals(listOf("2 个月前", "1 年前"), list.map { it.first })
    }

    @Test fun todoStepsCodec() {
        val steps = listOf(Step("买菜"), Step("做饭\n洗碗", done = true))
        val back = Todo.decodeSteps(Todo.encodeSteps(steps))
        assertEquals(listOf(Step("买菜"), Step("做饭 洗碗", true)), back)
        assertEquals(emptyList<Step>(), Todo.decodeSteps(""))
    }

    @Test
    fun wallpaperScrimMeetsContrast() {
        val surface = 0.97f; val text = 0.11f
        val dark = FloatArray(8) { if (it < 4) 0.05f else 0.6f }
        val bright = FloatArray(8) { 0.9f }
        val a = Legibility.scrim(dark, bright, surface, listOf(text to 4.5f), 0.2f)
        a.forEachIndexed { i, v ->
            val bg = Legibility.linear(surface * v + dark[i] * (1 - v))
            assertTrue("band $i", Legibility.contrast(Legibility.linear(text), bg) >= 4.5f)
            assertTrue(v >= 0.2f && v <= 1f)
        }
        val none = Legibility.scrim(FloatArray(4) { 0.98f }, FloatArray(4) { 0.98f }, surface, listOf(text to 4.5f), 0f)
        assertTrue(none.all { it == 0f })
    }
}
