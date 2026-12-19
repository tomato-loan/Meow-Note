package com.tomato.miaoji

import com.tomato.miaoji.data.Diff
import com.tomato.miaoji.data.DiffKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffTest {
    @Test
    fun detectsAddAndRemove() {
        val d = Diff.lines("a\nb\nc\nd", "a\nB\nc\nd\ne")
        val st = Diff.stat(d)
        assertEquals(2, st.added)
        assertEquals(1, st.removed)
        assertEquals(listOf("a", "b", "B", "c", "d", "e"), d.map { it.text })
        assertEquals(DiffKind.Removed, d[1].kind)
    }

    @Test
    fun identicalAndEmpty() {
        assertEquals(0, Diff.stat(Diff.lines("x\ny", "x\ny")).added)
        assertEquals(2, Diff.stat(Diff.lines("", "x\ny")).added)
    }

    @Test
    fun hunksCollapseUnchanged() {
        val old = (1..30).joinToString("\n") { "行$it" }
        val new = old.replace("行15", "第十五行")
        val h = Diff.hunks(Diff.lines(old, new))
        assertTrue(h.contains(null))
        assertTrue(h.size < 12)
    }
}
