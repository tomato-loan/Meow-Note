package com.tomato.miaoji

import com.tomato.miaoji.data.Legibility
import com.tomato.miaoji.data.Merge
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.OnThisDay
import com.tomato.miaoji.data.Step
import com.tomato.miaoji.data.TagOps
import com.tomato.miaoji.data.Todo
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpsTest {
    @Test
    fun renameAndRemoveTags() {
        val body = "#工作 记录\n- 子 #工作/周报 和 #工作室\n`#工作` 不动"
        val r = TagOps.rename(body, "工作", "职场")
        assertEquals("#职场 记录\n- 子 #职场/周报 和 #工作室\n`#工作` 不动", r)
        val d = TagOps.remove("今天 #旅行 很好\n  - 缩进 #旅行/海边", "旅行")
        assertEquals("今天 很好\n  - 缩进 #旅行/海边", d)
        assertTrue(TagOps.valid("读书/小说"))
        assertFalse(TagOps.valid("有 空格"))
    }

    @Test
    fun mergeKeepsOrderAndTitles() {
        val a = Note(id = "1", title = "第二", body = "B", created = 20)
        val b = Note(id = "2", title = "第一", body = "A #标签", created = 10, starred = true)
        val m = Merge.notes(listOf(a, b), now = 99)
        assertEquals("## 第一\n\nA #标签\n\n---\n\n## 第二\n\nB", m.body)
        assertTrue(m.starred)
        assertEquals("第一 等 2 条", m.title)
        assertEquals(setOf("标签"), m.tags)
    }

    @Test
    fun onThisDay() {
        val now = Calendar.getInstance().apply { set(2026, 11, 12, 10, 0) }.timeInMillis
        val lastYear = Calendar.getInstance().apply { set(2025, 11, 12, 9, 0) }.timeInMillis
        val twoMonths = Calendar.getInstance().apply { set(2026, 9, 12, 9, 0) }.timeInMillis
        val other = Calendar.getInstance().apply { set(2025, 11, 11, 9, 0) }.timeInMillis
        val list =
            OnThisDay.find(
                listOf(
                    Note(title = "去年", created = lastYear),
                    Note(title = "两月前", created = twoMonths),
                    Note(title = "不是", created = other),
                ),
                now,
            )
        assertEquals(listOf("2 个月前", "1 年前"), list.map { it.first })
    }

    @Test
    fun todoStepsCodec() {
        val steps = listOf(Step("买菜"), Step("做饭\n洗碗", done = true))
        val back = Todo.decodeSteps(Todo.encodeSteps(steps))
        assertEquals(listOf(Step("买菜"), Step("做饭 洗碗", true)), back)
        assertEquals(emptyList<Step>(), Todo.decodeSteps(""))
    }

    @Test
    fun wallpaperScrimMeetsContrast() {
        val surface = 0.97f
        val text = 0.11f
        val dark = FloatArray(8) { if (it < 4) 0.05f else 0.6f }
        val bright = FloatArray(8) { 0.9f }
        val a = Legibility.scrim(dark, bright, surface, listOf(text to 4.5f), 0.2f)
        a.forEachIndexed { i, v ->
            val bg = Legibility.linear(surface * v + dark[i] * (1 - v))
            assertTrue("band $i", Legibility.contrast(Legibility.linear(text), bg) >= 4.5f)
            assertTrue(v >= 0.2f && v <= 1f)
        }
        val none =
            Legibility.scrim(
                FloatArray(4) { 0.98f },
                FloatArray(4) { 0.98f },
                surface,
                listOf(text to 4.5f),
                0f,
            )
        assertTrue(none.all { it == 0f })
    }
}
