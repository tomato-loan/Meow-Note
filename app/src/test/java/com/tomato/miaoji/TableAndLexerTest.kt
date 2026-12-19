package com.tomato.miaoji

import com.tomato.miaoji.data.CodeLexer
import com.tomato.miaoji.data.Markdown
import com.tomato.miaoji.data.Md
import com.tomato.miaoji.data.TableModel
import com.tomato.miaoji.data.Tok
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableAndLexerTest {
    @Test
    fun tableRoundTrip() {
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

    @Test
    fun replaceTableInBody() {
        val body = "前\n| a | b |\n| --- | --- |\n| 1 | 2 |\n后"
        val out = TableModel.replaceAt(body, 1, "| x |\n| --- |\n| y |")
        assertEquals("前\n| x |\n| --- |\n| y |\n后", out)
    }

    @Test
    fun lexerHighlightsKotlin() {
        val code = "val s = \"hi\" // 注释\nfun main() = 42"
        val spans = CodeLexer.lex(code, "kt")
        fun kind(word: String) =
            spans.first { code.substring(it.start, it.end).startsWith(word) }.kind
        assertEquals(Tok.Keyword, kind("val"))
        assertEquals(Tok.Str, kind("\"hi\""))
        assertEquals(Tok.Comment, kind("// 注释"))
        assertEquals(Tok.Number, kind("42"))
        assertEquals("Kotlin", CodeLexer.label("kotlin"))
        assertEquals("Python", CodeLexer.label("py"))
    }

    @Test
    fun lexerPythonComments() {
        val spans = CodeLexer.lex("def f(): # x\n  return 'a'", "python")
        assertTrue(spans.any { it.kind == Tok.Comment })
        assertTrue(spans.any { it.kind == Tok.Keyword })
    }
}
