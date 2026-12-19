package com.tomato.miaoji.data

import java.util.Calendar

class TagConflict : Exception()

data class TagEdit(val note: Note, val body: String) {
    fun reversed() = TagEdit(note.copy(body = body), note.body)
}

data class TagEntry(val name: String, val count: Int, val updated: Long)

enum class TagSort(val label: String) {
    Count("次数"),
    Recent("最近"),
    Name("名称"),
}

// 七个刻度按本地自然日划分；同一笔记写了多个标签也只计一次。
class TagIndex(val entries: List<TagEntry>, val notes: Int, val week: IntArray) {
    fun visible(query: String, sort: TagSort, pins: Set<String>): List<TagEntry> {
        val key = query.trim().removePrefix("#").trim()
        val by = compareByDescending<TagEntry> { it.name in pins }
        val ranked =
            when (sort) {
                TagSort.Count -> by.thenByDescending { it.count }
                TagSort.Recent -> by.thenByDescending { it.updated }
                TagSort.Name -> by
            }
        return entries
            .filter { it.name.contains(key, ignoreCase = true) }
            .sortedWith(ranked.thenBy { it.name })
    }

    companion object {
        fun build(notes: List<Note>, now: Long = System.currentTimeMillis()): TagIndex {
            val tags = mutableMapOf<String, TagEntry>()
            val week = IntArray(7)
            val date =
                Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_MONTH, -6)
                }
            val starts =
                LongArray(8) { date.timeInMillis.also { date.add(Calendar.DAY_OF_MONTH, 1) } }
            var count = 0
            for (n in notes) {
                if (n.trashedAt != 0L || n.tags.isEmpty()) continue
                count++
                val day = starts.indexOfLast { n.updated >= it }
                if (day in week.indices) week[day]++
                for (name in n.tags) {
                    val prev = tags[name]
                    tags[name] =
                        TagEntry(name, (prev?.count ?: 0) + 1, maxOf(prev?.updated ?: 0, n.updated))
                }
            }
            return TagIndex(tags.values.toList(), count, week)
        }
    }
}

object TagOps {
    private val validName = Regex("""^[\p{L}\p{N}_\-]+(?:/[\p{L}\p{N}_\-]+)*$""")

    fun valid(tag: String) = tag.length in 1..24 && validName.matches(tag)

    fun belongs(tag: String, parent: String) = tag == parent || tag.startsWith("$parent/")

    fun rename(body: String, old: String, new: String) = rewrite(body, old, new)

    fun remove(body: String, tag: String) = rewrite(body, tag, null)

    private fun rewrite(body: String, old: String, new: String?): String = buildString {
        var pos = 0
        Markdown.forEachTagLine(body) { start, line ->
            for (match in Markdown.tag.findAll(line)) {
                val tag = match.groupValues[1]
                if (tag != old && (new == null || !tag.startsWith("$old/"))) continue
                val from = start + match.range.first
                val end = start + match.range.last + 1
                // 删除词间标签只合并相邻的一个空格，不能整理原文的缩进、空行或代码。
                val trimSpace =
                    new == null &&
                        from > pos &&
                        body[from - 1] == ' ' &&
                        (end == body.length || body[end] == ' ' || body[end] == '\n') &&
                        body.substring(start, from).isNotBlank()
                append(body, pos, if (trimSpace) from - 1 else from)
                if (new != null) append('#').append(new).append(tag.substring(old.length))
                pos = end
            }
        }
        append(body, pos, body.length)
    }

    fun pinsAfter(pins: Set<String>, old: String, new: String?): Set<String> =
        if (new == null) pins - old
        else
            pins.mapTo(mutableSetOf()) {
                if (belongs(it, old)) new + it.substring(old.length) else it
            }
}
