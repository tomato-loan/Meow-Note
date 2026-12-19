package com.tomato.miaoji

import com.tomato.miaoji.data.*
import java.util.Calendar
import org.junit.Assert.*
import org.junit.Test

class JournalTest {
    private val now =
        Calendar.getInstance()
            .apply {
                clear()
                set(2026, 6, 18, 12, 0)
            }
            .timeInMillis
    private val yesterday = now - 86_400_000

    @Test
    fun diaryResumesAfterRenameAndSkipsHiddenAndStaleEntries() {
        val note = Note(id = "today", title = "换了名字", created = now)
        val day = Stats.dayKey(now)
        assertEquals(note, dailyNote(listOf(note), note.id, "今天", day))
        assertNull(
            dailyNote(
                listOf(
                    note.copy(secret = true),
                    note.copy(trashedAt = now),
                    note.copy(created = yesterday),
                ),
                note.id,
                note.title,
                day,
            )
        )
        assertEquals(note, dailyNote(listOf(note), null, note.title, day))
    }

    @Test
    fun templatesAreSearchableAndUsableWithExistingEditor() {
        for (style in DiaryStyle.entries) {
            val note = Note(body = style.body().trimEnd())
            assertTrue(Query.parse("#日记").matches(note) { null })
            if (style == DiaryStyle.Evening)
                assertTrue(Query.parse("is:undone").matches(note) { null })
        }
    }

    @Test
    fun cardOrderRecoversMissingKeysAndIgnoresDuplicates() {
        val order = HomeCard.ordered("Calendar,Goal,unknown,Goal")
        assertEquals(HomeCard.Calendar, order.first())
        assertEquals(HomeCard.Goal, order[1])
        assertEquals(HomeCard.entries.toSet(), order.toSet())
        assertEquals(order.distinct(), order)
    }

    @Test
    fun countOnceAndOrderByPinsThenDate() {
        val first = Note(body = "#读书 #读书 #书摘", created = yesterday)
        val second = Note(body = "#书摘 #idea", created = now)
        val index =
            TagIndex.build(
                listOf(
                    first,
                    second,
                    second.copy(trashedAt = now),
                    first.copy(created = 1, updated = 1),
                ),
                now,
            )
        assertEquals(3, index.notes)
        assertEquals(2, index.week.sum())
        assertEquals(1, index.week.last())
        assertEquals(3, index.visible("", TagSort.Count, emptySet()).first().count)
        assertEquals("读书", index.visible("", TagSort.Recent, setOf("读书")).first().name)
        assertEquals(now, index.visible("", TagSort.Recent, emptySet()).first().updated)
        assertEquals("idea", index.visible("#IDE", TagSort.Name, emptySet()).single().name)
        assertTrue(index.visible("找不到", TagSort.Count, emptySet()).isEmpty())
    }

    @Test
    fun tagsAndRewritesShareBoundariesWithoutChangingCodeLayoutOrChildrenOnDelete() {
        val keep = "## #旅行\n\n```\n#旅行\n\n\n```\n`#旅行` #旅行社\n~~~\n#路线\n~~~\n"
        val src = keep + "#旅行 #旅行/海边\n  正文 #旅行\n\n"
        assertEquals(setOf("旅行社", "旅行", "旅行/海边"), Markdown.tags(src))
        assertEquals(keep + "#周末 #周末/海边\n  正文 #周末\n\n", TagOps.rename(src, "旅行", "周末"))
        assertEquals(keep + " #旅行/海边\n  正文\n\n", TagOps.remove(src, "旅行"))
        val edit = TagEdit(Note(body = src), TagOps.rename(src, "旅行", "周末"))
        assertEquals(src, edit.reversed().body)
        assertEquals(setOf("周末/海边"), TagOps.pinsAfter(setOf("旅行/海边", "周末/海边"), "旅行", "周末"))
    }

    @Test
    fun invalidNamesAndLongInputAreRejected() {
        for (s in
            listOf("", "   ", "#", "/", "abc/", "a//b", "a b", "a!", "旅".repeat(25))) assertFalse(
            s,
            TagOps.valid(s),
        )
        assertTrue(TagOps.valid("回忆/夏天_2026-07"))
        assertTrue(TagOps.valid("旅".repeat(24)))
    }
}
