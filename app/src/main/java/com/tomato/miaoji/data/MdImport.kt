package com.tomato.miaoji.data

// 导入 Markdown / Obsidian 笔记：解析 front matter 标签与标题，改写图片引用为喵记本地图片
object MdImport {
    data class Parsed(val title: String, val body: String, val created: Long?)

    private val embed = Regex("""!\[\[([^\]|#]+)(?:[|#][^\]]*)?]]""")
    private val mdImage = Regex("""!\[([^\]]*)]\((?!https?://)([^)\s]+)(?:\s+"[^"]*")?\)""")
    private val imageExt = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic")

    fun isImage(name: String) = name.substringAfterLast('.', "").lowercase() in imageExt

    fun parse(fileName: String, raw: String, image: (String) -> String?): Parsed {
        var text = raw.replace("\r\n", "\n").removePrefix("\uFEFF")
        var title = fileName.substringBeforeLast('.').trim()
        val tags = LinkedHashSet<String>()
        var created: Long? = null
        if (text.startsWith("---\n")) {
            val end = text.indexOf("\n---", 4)
            if (end > 0) {
                val fm = text.substring(4, end)
                text = text.substring((end + 4).coerceAtMost(text.length)).trimStart('\n')
                var inTags = false
                for (l in fm.lines()) {
                    val kv = Regex("""^(\w+):\s*(.*)$""").matchEntire(l)
                    if (kv != null) {
                        val (k, v) = kv.destructured
                        inTags = false
                        when (k.lowercase()) {
                            "title" -> if (v.isNotBlank()) title = v.trim().trim('"', '\'')
                            "tags",
                            "tag" ->
                                if (v.isBlank()) inTags = true
                                else
                                    tags +=
                                        v.trim('[', ']')
                                            .split(',', ' ')
                                            .map { it.trim().trim('"', '\'', '#') }
                                            .filter { it.isNotEmpty() }
                            "created",
                            "date" ->
                                created =
                                    runCatching {
                                            java.text
                                                .SimpleDateFormat(
                                                    "yyyy-MM-dd",
                                                    java.util.Locale.CHINA,
                                                )
                                                .parse(v.trim().take(10))
                                                ?.time
                                        }
                                        .getOrNull()
                        }
                    } else if (inTags) {
                        Regex("""^\s*-\s*(.+)$""").matchEntire(l)?.let {
                            tags += it.groupValues[1].trim().trim('"', '\'', '#')
                        }
                    }
                }
            }
        }
        val first = text.lineSequence().firstOrNull { it.isNotBlank() }
        if (first != null && first.startsWith("# ") && first.removePrefix("# ").trim() == title) {
            text = text.substringAfter(first).trimStart('\n')
        }
        text =
            embed.replace(text) { m ->
                val name = m.groupValues[1].trim()
                if (isImage(name)) image(name)?.let { "![img]($it)" } ?: "（图片未找到：$name）"
                else "[[${name.substringBeforeLast(".md")}]]"
            }
        text =
            mdImage.replace(text) { m ->
                val path = java.net.URLDecoder.decode(m.groupValues[2], "UTF-8")
                if (isImage(path))
                    image(path.substringAfterLast('/'))?.let { "![img]($it)" } ?: m.value
                else m.value
            }
        // 图片必须独占一行，喵记才会识别为图片段
        text =
            text
                .replace(Regex("""(?<=\S)[ \t]*(!\[img]\([^)]+\))""")) { "\n" + it.groupValues[1] }
                .replace(Regex("""(!\[img]\([^)]+\))[ \t]*(?=\S)""")) { it.groupValues[1] + "\n" }
        val known = Markdown.tags(text)
        val extra = tags.map { it.replace(' ', '_') }.filter { it.isNotEmpty() && it !in known }
        val body =
            text.trimEnd() +
                if (extra.isNotEmpty()) "\n\n" + extra.joinToString(" ") { "#$it" } else ""
        return Parsed(title, body, created)
    }
}
