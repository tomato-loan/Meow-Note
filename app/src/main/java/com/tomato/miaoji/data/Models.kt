package com.tomato.miaoji.data

import java.util.UUID
import org.json.JSONObject

fun newId(): String = UUID.randomUUID().toString().replace("-", "")

data class Note(
    val id: String = newId(),
    val title: String = "",
    val body: String = "",
    val folderId: String? = null,
    val color: Int = 0,
    val bg: String = "",
    val pinned: Boolean = false,
    val starred: Boolean = false,
    val secret: Boolean = false,
    val remindAt: Long = 0,
    val created: Long = System.currentTimeMillis(),
    val updated: Long = created,
    val trashedAt: Long = 0,
    val dirty: Boolean = true,
) {
    val blocks: List<Block> by lazy { Blocks.parse(body) }
    val md: List<Md> by lazy { Markdown.parse(body) }
    val plain: String by lazy { Markdown.plain(body) }
    val tags: Set<String> by lazy { Markdown.tags(body) }
    val isEmpty: Boolean
        get() = title.isBlank() && body.isBlank()

    private val checks: Pair<Int, Int> by lazy { Markdown.countTasks(body) }
    val checkTotal: Int
        get() = checks.first

    val checkDone: Int
        get() = checks.second

    val images: List<String>
        get() = blocks.filterIsInstance<Block.Image>().map { it.name }

    // 需要同步和备份的全部图片：正文插图加背景图
    val files: List<String>
        get() = if (bg.isEmpty()) images else images + bg

    fun toJson(): JSONObject =
        JSONObject()
            .put("title", title)
            .put("body", body)
            .put("folderId", folderId ?: "")
            .put("color", color)
            .put("bg", bg)
            .put("pinned", pinned)
            .put("starred", starred)
            .put("secret", secret)
            .put("remindAt", remindAt)
            .put("created", created)
            .put("trashedAt", trashedAt)

    companion object {
        fun fromJson(id: String, updated: Long, o: JSONObject) =
            Note(
                id = id,
                title = o.optString("title"),
                body = o.optString("body"),
                folderId = o.optString("folderId").ifEmpty { null },
                color = o.optInt("color"),
                bg = o.optString("bg"),
                pinned = o.optBoolean("pinned"),
                starred = o.optBoolean("starred"),
                secret = o.optBoolean("secret"),
                remindAt = o.optLong("remindAt"),
                created = o.optLong("created", updated),
                updated = updated,
                trashedAt = o.optLong("trashedAt"),
                dirty = false,
            )
    }
}

data class Folder(
    val id: String = newId(),
    val name: String,
    val icon: Int = 0,
    val order: Int = 0,
    val updated: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val dirty: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("icon", icon).put("order", order)

    companion object {
        fun fromJson(id: String, updated: Long, deleted: Boolean, o: JSONObject) =
            Folder(
                id = id,
                name = o.optString("name"),
                icon = o.optInt("icon"),
                order = o.optInt("order"),
                updated = updated,
                deleted = deleted,
                dirty = false,
            )
    }
}

data class Step(val text: String, val done: Boolean = false)

data class Todo(
    val id: String = newId(),
    val text: String,
    val done: Boolean = false,
    val dueAt: Long = 0,
    val important: Boolean = false,
    val created: Long = System.currentTimeMillis(),
    val doneAt: Long = 0,
    val updated: Long = created,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
    val steps: List<Step> = emptyList(),
) {
    fun toJson(): JSONObject =
        JSONObject()
            .put("text", text)
            .put("done", done)
            .put("dueAt", dueAt)
            .put("important", important)
            .put("created", created)
            .put("doneAt", doneAt)
            .put("steps", encodeSteps(steps))

    companion object {
        fun fromJson(id: String, updated: Long, deleted: Boolean, o: JSONObject) =
            Todo(
                id = id,
                text = o.optString("text"),
                done = o.optBoolean("done"),
                dueAt = o.optLong("dueAt"),
                important = o.optBoolean("important"),
                created = o.optLong("created", updated),
                doneAt = o.optLong("doneAt"),
                updated = updated,
                deleted = deleted,
                dirty = false,
                steps = decodeSteps(o.optString("steps")),
            )

        // 子步骤按行存储，行首 x 表示已完成
        fun encodeSteps(list: List<Step>) =
            list.joinToString("\n") { (if (it.done) "x " else "- ") + it.text.replace('\n', ' ') }

        fun decodeSteps(s: String): List<Step> =
            s.lines().filter { it.length > 2 }.map { Step(it.drop(2), it.startsWith("x ")) }
    }
}

sealed interface Block {
    val isBlank: Boolean

    data class Text(val text: String) : Block {
        override val isBlank
            get() = text.isBlank()
    }

    data class Check(val text: String, val done: Boolean) : Block {
        override val isBlank
            get() = text.isBlank()
    }

    data class Image(val name: String) : Block {
        override val isBlank
            get() = false
    }
}

object Blocks {
    private val imageRe = Regex("""^!\[(?:img|sketch)]\(([A-Za-z0-9_\-]+\.(?:jpg|png|webp))\)$""")

    fun parse(body: String): List<Block> {
        if (body.isEmpty()) return listOf(Block.Text(""))
        val out = ArrayList<Block>()
        val para = StringBuilder()
        var hasPara = false
        fun flush() {
            if (hasPara) out += Block.Text(para.toString())
            para.clear()
            hasPara = false
        }
        for (line in body.split('\n')) {
            val img = imageRe.matchEntire(line)
            when {
                line.startsWith("- [ ] ") || line == "- [ ]" -> {
                    flush()
                    out += Block.Check(line.drop(6), false)
                }
                line.startsWith("- [x] ") || line == "- [x]" -> {
                    flush()
                    out += Block.Check(line.drop(6), true)
                }
                img != null -> {
                    flush()
                    out += Block.Image(img.groupValues[1])
                }
                else -> {
                    if (hasPara) para.append('\n')
                    para.append(line)
                    hasPara = true
                }
            }
        }
        flush()
        if (out.isEmpty()) out += Block.Text("")
        return out
    }

    fun serialize(blocks: List<Block>): String =
        blocks
            .joinToString("\n") {
                when (it) {
                    is Block.Text -> it.text
                    is Block.Check ->
                        (if (it.done) "- [x] " else "- [ ] ") + it.text.replace('\n', ' ')
                    is Block.Image -> "![img](${it.name})"
                }
            }
            .trimEnd()

    fun plain(blocks: List<Block>): String =
        blocks
            .mapNotNull {
                when (it) {
                    is Block.Text ->
                        it.text.lines().joinToString("\n") { l ->
                            l.removePrefix("## ")
                                .removePrefix("# ")
                                .removePrefix("> ")
                                .replace("**", "")
                        }
                    is Block.Check -> (if (it.done) "☑ " else "☐ ") + it.text
                    is Block.Image -> null
                }
            }
            .joinToString("\n")
            .trim()

    fun wordCount(note: Note): Int {
        val s = note.title + note.plain
        var n = 0
        var inWord = false
        for (ch in s) {
            when {
                Character.UnicodeScript.of(ch.code) == Character.UnicodeScript.HAN -> {
                    n++
                    inWord = false
                }
                ch.isLetterOrDigit() -> {
                    if (!inWord) n++
                    inWord = true
                }
                else -> inWord = false
            }
        }
        return n
    }
}

enum class SortMode {
    Updated,
    Created,
    Title,
}

enum class ThemeMode {
    System,
    Light,
    Dark,
}
