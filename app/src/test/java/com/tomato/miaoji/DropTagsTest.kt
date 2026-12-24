package com.tomato.miaoji

import com.tomato.miaoji.data.Markdown
import org.junit.Assert.assertEquals
import org.junit.Test

class DropTagsTest {
    @Test
    fun tagOnlyLineRemoved() {
        assertEquals("正文\n\n结尾", Markdown.dropTags("正文\n\n#Linux #命令行\n结尾", listOf("Linux", "命令行")))
    }

    @Test
    fun inlineTagRemovedOthersKept() {
        assertEquals("改了 limits.conf #运维", Markdown.dropTags("改了 #linux limits.conf #运维", listOf("Linux")))
    }

    @Test
    fun codeAndHeadingUntouched() {
        val src = "# Linux\n```\n#Linux\n```\n`#Linux` 与 #Linux"
        assertEquals("# Linux\n```\n#Linux\n```\n`#Linux` 与", Markdown.dropTags(src, listOf("Linux")))
    }

    @Test
    fun noTopicsNoChange() {
        val src = "a #b\n"
        assertEquals(src, Markdown.dropTags(src, emptyList()))
        assertEquals(src, Markdown.dropTags(src, listOf("c")))
    }

    @Test
    fun trailingNewlineKept() {
        assertEquals("a\n", Markdown.dropTags("a\n#b\n", listOf("b")))
    }
}
