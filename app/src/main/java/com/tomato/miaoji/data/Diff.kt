package com.tomato.miaoji.data

data class Revision(
    val id: Long,
    val noteId: String,
    val at: Long,
    val title: String,
    val body: String,
) {
    val words: Int
        get() = Blocks.wordCount(Note(title = title, body = body))
}

enum class DiffKind {
    Same,
    Added,
    Removed,
}

data class DiffLine(val kind: DiffKind, val text: String)

data class DiffStat(val added: Int, val removed: Int)

// 按行比较两段文字，最长公共子序列；超长时退化为整段替换，避免卡顿
object Diff {
    private const val LIMIT = 4_000_000L

    fun lines(old: String, new: String): List<DiffLine> {
        val a = if (old.isEmpty()) emptyList() else old.split('\n')
        val b = if (new.isEmpty()) emptyList() else new.split('\n')
        var head = 0
        while (head < a.size && head < b.size && a[head] == b[head]) head++
        var tail = 0
        while (
            tail < a.size - head &&
                tail < b.size - head &&
                a[a.size - 1 - tail] == b[b.size - 1 - tail]
        ) tail++
        val am = a.subList(head, a.size - tail)
        val bm = b.subList(head, b.size - tail)
        val out = ArrayList<DiffLine>(a.size + b.size)
        a.subList(0, head).forEach { out += DiffLine(DiffKind.Same, it) }
        if (am.size.toLong() * bm.size > LIMIT) {
            am.forEach { out += DiffLine(DiffKind.Removed, it) }
            bm.forEach { out += DiffLine(DiffKind.Added, it) }
        } else out += middle(am, bm)
        a.subList(a.size - tail, a.size).forEach { out += DiffLine(DiffKind.Same, it) }
        return out
    }

    private fun middle(a: List<String>, b: List<String>): List<DiffLine> {
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        }
        val out = ArrayList<DiffLine>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    out += DiffLine(DiffKind.Same, a[i])
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out += DiffLine(DiffKind.Removed, a[i])
                    i++
                }
                else -> {
                    out += DiffLine(DiffKind.Added, b[j])
                    j++
                }
            }
        }
        while (i < n) out += DiffLine(DiffKind.Removed, a[i++])
        while (j < m) out += DiffLine(DiffKind.Added, b[j++])
        return out
    }

    fun stat(d: List<DiffLine>) =
        DiffStat(d.count { it.kind == DiffKind.Added }, d.count { it.kind == DiffKind.Removed })

    // 只保留改动行及其上下文，长段未改动折叠
    fun hunks(d: List<DiffLine>, context: Int = 2): List<DiffLine?> {
        val keep = BooleanArray(d.size)
        d.forEachIndexed { i, l ->
            if (l.kind != DiffKind.Same)
                for (k in
                    (i - context).coerceAtLeast(0)..(i + context).coerceAtMost(d.lastIndex)) keep[
                    k] = true
        }
        val out = ArrayList<DiffLine?>()
        var gap = false
        d.forEachIndexed { i, l ->
            if (keep[i]) {
                out += l
                gap = false
            } else if (!gap) {
                out += null
                gap = true
            }
        }
        return out
    }
}
