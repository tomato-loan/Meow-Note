package com.tomato.miaoji

import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.Query
import com.tomato.miaoji.data.SmartFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryTest {
    private val work =
        Note(
            id = "a",
            title = "周会纪要",
            body = "讨论 #工作/周报 进度\n- [ ] 发纪要\n![img](x.jpg)",
            folderId = "f1",
            pinned = true,
            updated = 1_765_000_000_000,
        )
    private val trip =
        Note(id = "b", title = "周末去海边", body = "带上防晒 #旅行\n- [x] 订民宿", updated = 1_700_000_000_000)
    private val names = { id: String? -> if (id == "f1") "工作" else null }

    @Test
    fun parsesOperators() {
        val q = Query.parse("""tag:旅行 in:工作 has:image is:pinned -草稿 "周 会" after:2026-01-01""")
        assertEquals(listOf("旅行"), q.tags)
        assertEquals("工作", q.folder)
        assertEquals(setOf("image"), q.has)
        assertEquals(setOf("pinned"), q.flags)
        assertEquals(listOf("草稿"), q.exclude)
        assertEquals(listOf("周 会"), q.words)
        assertTrue(q.after > 0)
    }

    @Test
    fun matchesTagsWithNesting() {
        assertTrue(Query.parse("#工作").matches(work, names))
        assertFalse(Query.parse("#工作").matches(trip, names))
        assertTrue(Query.parse("tag:旅行").matches(trip, names))
    }

    @Test
    fun matchesFolderHasAndFlags() {
        assertTrue(Query.parse("in:工作 has:image is:pinned").matches(work, names))
        assertFalse(Query.parse("in:工作").matches(trip, names))
        assertTrue(Query.parse("in:未分类").matches(trip, names))
        assertTrue(Query.parse("is:done").matches(trip, names))
        assertFalse(Query.parse("is:done").matches(work, names))
    }

    @Test
    fun wordsAndExclusion() {
        assertTrue(Query.parse("海边 防晒").matches(trip, names))
        assertFalse(Query.parse("海边 -防晒").matches(trip, names))
    }

    @Test
    fun dates() {
        assertTrue(Query.parse("after:2025-06-01").matches(work, names))
        assertFalse(Query.parse("after:2025-06-01").matches(trip, names))
        val bad = Query.parse("after:2025-13-45")
        assertEquals(0L, bad.after)
    }

    @Test
    fun smartFolderCodec() {
        val list =
            listOf(
                SmartFolder("1", "旅行图片", "tag:旅行 has:image"),
                SmartFolder("2", "待完成", "is:undone"),
            )
        assertEquals(list, SmartFolder.decode(SmartFolder.encode(list)))
        assertEquals(emptyList<SmartFolder>(), SmartFolder.decode("坏数据"))
    }
}
