package com.tomato.miaoji.data

// 可视化表格编辑使用的模型：二维单元格 + 每列对齐方式，与 Markdown 表格互转
data class TableModel(val cells: List<List<String>>, val align: List<Int>) {
    val rows
        get() = cells.size

    val cols
        get() = cells.firstOrNull()?.size ?: 0

    fun set(r: Int, c: Int, v: String) =
        copy(
            cells =
                cells.mapIndexed { i, row ->
                    if (i == r)
                        row.mapIndexed { j, x ->
                            if (j == c) v.replace('\n', ' ').replace("|", "\\|") else x
                        }
                    else row
                }
        )

    fun addRow(at: Int = rows) =
        copy(cells = cells.toMutableList().apply { add(at.coerceIn(1, rows), List(cols) { "" }) })

    fun addCol(at: Int = cols) =
        copy(
            cells = cells.map { it.toMutableList().apply { add(at.coerceIn(0, cols), "") } },
            align = align.toMutableList().apply { add(at.coerceIn(0, size), 0) },
        )

    fun removeRow(r: Int) =
        if (rows <= 2 || r == 0) this else copy(cells = cells.filterIndexed { i, _ -> i != r })

    fun removeCol(c: Int) =
        if (cols <= 1) this
        else
            copy(
                cells = cells.map { it.filterIndexed { j, _ -> j != c } },
                align = align.filterIndexed { j, _ -> j != c },
            )

    fun cycleAlign(c: Int) =
        copy(align = align.mapIndexed { j, a -> if (j == c) (a + 1) % 3 else a })

    fun toMarkdown(): String {
        val w = (0 until cols).map { c -> maxOf(4, cells.maxOf { width(it[c]) }) }
        fun pad(s: String, c: Int) = s + " ".repeat((w[c] - width(s)).coerceAtLeast(0))
        val head = "| " + cells[0].mapIndexed { c, s -> pad(s, c) }.joinToString(" | ") + " |"
        val sep =
            "| " +
                (0 until cols).joinToString(" | ") { c ->
                    val d = "-".repeat(w[c] - 2)
                    when (align.getOrElse(c) { 0 }) {
                        1 -> ":$d:"
                        2 -> "-$d:"
                        else -> "--$d"
                    }
                } +
                " |"
        val body =
            cells.drop(1).map { r ->
                "| " + r.mapIndexed { c, s -> pad(s, c) }.joinToString(" | ") + " |"
            }
        return (listOf(head, sep) + body).joinToString("\n")
    }

    companion object {
        fun blank(rows: Int = 3, cols: Int = 3) =
            TableModel(
                List(rows) { r -> List(cols) { c -> if (r == 0) "列 ${c + 1}" else "" } },
                List(cols) { 0 },
            )

        fun from(t: Md.Table): TableModel {
            val cols = maxOf(t.head.size, t.rows.maxOfOrNull { it.size } ?: 0, 1)
            fun norm(r: List<String>) = List(cols) { r.getOrElse(it) { "" } }
            return TableModel(
                listOf(norm(t.head)) + t.rows.map(::norm),
                List(cols) { t.align.getOrElse(it) { 0 } },
            )
        }

        // 中文按两个字符宽对齐，让源码在等宽字体下整齐
        fun width(s: String) = s.sumOf { if (it.code > 0x2E80) 2L else 1L }.toInt()

        // 把正文中第 line 行开始的表格替换为新内容
        fun replaceAt(body: String, line: Int, md: String): String {
            val lines = body.split('\n')
            if (line !in lines.indices) return body
            var end = line
            while (end + 1 < lines.size && lines[end + 1].trimStart().startsWith("|")) end++
            return (lines.subList(0, line) + md.split('\n') + lines.subList(end + 1, lines.size))
                .joinToString("\n")
        }
    }
}
