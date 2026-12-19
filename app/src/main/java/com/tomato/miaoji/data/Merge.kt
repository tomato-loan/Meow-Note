package com.tomato.miaoji.data

// 合并笔记：按创建时间排序，各自标题变成二级标题，正文之间用分割线隔开
object Merge {
    fun notes(list: List<Note>, now: Long = System.currentTimeMillis()): Note {
        require(list.size >= 2) { "至少选择两条笔记" }
        val sorted = list.sortedBy { it.created }
        val body =
            sorted.joinToString("\n\n---\n\n") { n ->
                val head = n.title.trim().takeIf { it.isNotEmpty() }?.let { "## $it\n\n" } ?: ""
                head + n.body.trim()
            }
        val first = sorted.first()
        return Note(
            title =
                first.title
                    .ifBlank { "合并的笔记" }
                    .let { if (sorted.size > 1) "$it 等 ${sorted.size} 条" else it }
                    .take(80),
            body = body,
            folderId = first.folderId,
            color = first.color,
            starred = sorted.any { it.starred },
            secret = sorted.any { it.secret },
            created = now,
            updated = now,
        )
    }
}
