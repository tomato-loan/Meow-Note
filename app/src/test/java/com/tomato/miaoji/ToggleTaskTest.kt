package com.tomato.miaoji

import com.tomato.miaoji.data.Markdown
import com.tomato.miaoji.data.Md
import org.junit.Assert.assertEquals
import org.junit.Test

class ToggleTaskTest {
    @Test
    fun togglesOnlyLeadingCheckbox() {
        assertEquals("- [x] 买菜", Markdown.toggleTask("- [ ] 买菜", 0))
        assertEquals("- [ ] 买菜", Markdown.toggleTask("- [x] 买菜", 0))
        assertEquals("- [ ] 买菜", Markdown.toggleTask("- [X] 买菜", 0))
    }

    @Test
    fun keepsBracketsInTaskText() {
        assertEquals("- [ ] 示例 [ ] 表示未完成", Markdown.toggleTask("- [x] 示例 [ ] 表示未完成", 0))
        assertEquals("- [x] 示例 [x] 表示已完成", Markdown.toggleTask("- [ ] 示例 [x] 表示已完成", 0))
        assertEquals("- [ ] 写成 [X] 也可以", Markdown.toggleTask("- [X] 写成 [X] 也可以", 0))
    }

    @Test
    fun supportsListMarkersAndIndent() {
        assertEquals("  - [x] 子任务", Markdown.toggleTask("  - [ ] 子任务", 0))
        assertEquals("* [x] 星号", Markdown.toggleTask("* [ ] 星号", 0))
        assertEquals("1. [x] 第一项", Markdown.toggleTask("1. [ ] 第一项", 0))
        assertEquals("2) [ ] 第二项", Markdown.toggleTask("2) [x] 第二项", 0))
    }

    @Test
    fun leavesNonTaskLinesUntouched() {
        val src = "# 标题 [ ]\n正文里写 [ ] 不是任务\n> - [ ] 引用\n- 没有复选框 [ ] 也不该被改"
        src.lines().forEachIndexed { i, _ -> assertEquals(src, Markdown.toggleTask(src, i)) }
        assertEquals(src, Markdown.toggleTask(src, -1))
        assertEquals(src, Markdown.toggleTask(src, 4))
    }

    @Test
    fun toggledLineFlipsParsedTaskAndKeepsText() {
        val src = "标题\n- [ ] 任务甲 [x]\n  - [x] 任务乙 [ ]\n1. [X] 任务丙"
        val tasks = Markdown.parse(src).filterIsInstance<Md.Item>().filter { it.task }
        assertEquals(3, tasks.size)
        for (item in tasks) {
            val next = Markdown.toggleTask(src, item.line)
            val toggled =
                Markdown.parse(next).filterIsInstance<Md.Item>().first { it.line == item.line }
            assertEquals(!item.done, toggled.done)
            assertEquals(item.text, toggled.text)
        }
    }

    @Test
    fun preservesOtherLinesAndTrailingNewline() {
        val src = "标题\n- [x] 第一行 [ ]\n- [ ] 第二行\n"
        assertEquals("标题\n- [ ] 第一行 [ ]\n- [ ] 第二行\n", Markdown.toggleTask(src, 1))
    }
}
