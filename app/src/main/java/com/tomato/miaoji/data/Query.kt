package com.tomato.miaoji.data

import java.text.SimpleDateFormat
import java.util.Locale

// 搜索运算符：tag: in: has: is: before: after: 与 -排除词，其余按关键词全部命中
data class Query(
    val words: List<String> = emptyList(),
    val exclude: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val folder: String? = null,
    val has: Set<String> = emptySet(),
    val flags: Set<String> = emptySet(),
    val before: Long = 0,
    val after: Long = 0,
) {
    val isEmpty: Boolean
        get() =
            words.isEmpty() &&
                exclude.isEmpty() &&
                tags.isEmpty() &&
                folder == null &&
                has.isEmpty() &&
                flags.isEmpty() &&
                before == 0L &&
                after == 0L

    val hasOperators: Boolean
        get() =
            exclude.isNotEmpty() ||
                tags.isNotEmpty() ||
                folder != null ||
                has.isNotEmpty() ||
                flags.isNotEmpty() ||
                before > 0 ||
                after > 0

    fun matches(n: Note, folderName: (String?) -> String?): Boolean {
        if (tags.any { t -> n.tags.none { it.equals(t, true) || it.startsWith("$t/", true) } })
            return false
        if (folder != null) {
            val name = folderName(n.folderId)
            if (folder == "未分类") {
                if (n.folderId != null) return false
            } else if (name == null || !name.equals(folder, true)) return false
        }
        for (h in has) when (h) {
            "image",
            "图片" -> if (n.images.isEmpty()) return false
            "todo",
            "清单" -> if (n.checkTotal == 0) return false
            "link",
            "链接" -> if (!n.body.contains("](http") && !n.body.contains("[[")) return false
            "code",
            "代码" -> if (!n.body.contains("```")) return false
            "table",
            "表格" -> if (n.md.none { it is Md.Table }) return false
            "remind",
            "提醒" -> if (n.remindAt <= 0) return false
        }
        for (f in flags) when (f) {
            "pinned",
            "置顶" -> if (!n.pinned) return false
            "starred",
            "收藏" -> if (!n.starred) return false
            "done",
            "完成" -> if (n.checkTotal == 0 || n.checkDone < n.checkTotal) return false
            "undone",
            "未完成" -> if (n.checkTotal == 0 || n.checkDone == n.checkTotal) return false
        }
        if (before > 0 && n.updated >= before) return false
        if (after > 0 && n.updated < after) return false
        val hay = n.title + "\n" + n.plain
        if (words.any { !hay.contains(it, true) }) return false
        if (exclude.any { hay.contains(it, true) }) return false
        return true
    }

    companion object {
        private val dayFmt
            get() = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply { isLenient = false }

        fun parse(raw: String): Query {
            var q = Query()
            for (tok in tokens(raw)) {
                val i = tok.indexOf(':').takeIf { it > 0 } ?: tok.indexOf('：').takeIf { it > 0 }
                val key = i?.let { tok.substring(0, it).lowercase() }
                val v = i?.let { tok.substring(it + 1).trim('"') }.orEmpty()
                q =
                    when {
                        tok.startsWith("#") && tok.length > 1 -> q.copy(tags = q.tags + tok.drop(1))
                        tok.startsWith("-") && tok.length > 1 ->
                            q.copy(exclude = q.exclude + tok.drop(1).trim('"'))
                        key != null && v.isNotEmpty() && key in setOf("tag", "标签") ->
                            q.copy(tags = q.tags + v.removePrefix("#"))
                        key != null && v.isNotEmpty() && key in setOf("in", "文件夹") ->
                            q.copy(folder = v)
                        key != null && v.isNotEmpty() && key in setOf("has", "含") ->
                            q.copy(has = q.has + v.lowercase())
                        key != null && v.isNotEmpty() && key in setOf("is", "是") ->
                            q.copy(flags = q.flags + v.lowercase())
                        key != null && v.isNotEmpty() && key in setOf("before", "早于") ->
                            day(v)?.let { q.copy(before = it) } ?: q.copy(words = q.words + tok)
                        key != null && v.isNotEmpty() && key in setOf("after", "晚于") ->
                            day(v)?.let { q.copy(after = it) } ?: q.copy(words = q.words + tok)
                        else -> q.copy(words = q.words + tok.trim('"'))
                    }
            }
            return q
        }

        private fun day(v: String): Long? = runCatching { dayFmt.parse(v)?.time }.getOrNull()

        // 按空白切分，双引号内的空格保留
        fun tokens(raw: String): List<String> {
            val out = ArrayList<String>()
            val b = StringBuilder()
            var quoted = false
            for (c in raw.trim()) {
                when {
                    c == '"' -> {
                        quoted = !quoted
                        b.append(c)
                    }
                    c.isWhitespace() && !quoted -> {
                        if (b.isNotEmpty()) out += b.toString()
                        b.clear()
                    }
                    else -> b.append(c)
                }
            }
            if (b.isNotEmpty()) out += b.toString()
            return out.filter { it != "\"\"" }
        }

        val help =
            listOf(
                "tag:旅行" to "带有标签 #旅行",
                "in:工作" to "位于“工作”文件夹",
                "has:image" to "含图片，也可用 todo、link、code、table、remind",
                "is:pinned" to "已置顶，也可用 starred、done、undone",
                "after:2026-12-01" to "在该日期之后修改，before: 同理",
                "-草稿" to "排除含“草稿”的笔记",
            )
    }
}

data class SmartFolder(val id: String, val name: String, val query: String) {
    companion object {
        fun encode(list: List<SmartFolder>): String =
            org.json
                .JSONArray()
                .apply {
                    list.forEach {
                        put(
                            org.json
                                .JSONObject()
                                .put("id", it.id)
                                .put("name", it.name)
                                .put("q", it.query)
                        )
                    }
                }
                .toString()

        fun decode(s: String): List<SmartFolder> = runCatching {
            val a = org.json.JSONArray(s)
            (0 until a.length()).map {
                a.getJSONObject(it).let { o ->
                    SmartFolder(o.getString("id"), o.getString("name"), o.getString("q"))
                }
            }
        }
            .getOrDefault(emptyList())
    }
}
