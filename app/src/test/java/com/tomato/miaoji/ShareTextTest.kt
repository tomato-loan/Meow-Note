package com.tomato.miaoji

import com.tomato.miaoji.data.ShareText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTextTest {
    @Test
    fun plainParagraphsAndTagsArePlain() {
        assertTrue(ShareText.isPlain("今晚 22:00 停机维护\n预计 30 分钟\n\n#公告"))
        assertTrue(ShareText.isPlain(""))
    }

    @Test
    fun markdownImagesAndTablesAreNotPlain() {
        assertFalse(ShareText.isPlain("# 标题\n正文"))
        assertFalse(ShareText.isPlain("- 第一项\n- 第二项"))
        assertFalse(ShareText.isPlain("一段 **加粗** 文字"))
        assertFalse(ShareText.isPlain("![img](abcdefgh12.jpg)"))
        assertFalse(ShareText.isPlain("| a | b |\n| --- | --- |\n| 1 | 2 |"))
        assertFalse(ShareText.isPlain("见 [[另一篇]]"))
        assertFalse(ShareText.isPlain("运行 `ls -la`"))
        assertFalse(ShareText.isPlain("> 引用"))
    }
}
