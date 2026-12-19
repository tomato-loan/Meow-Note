package com.tomato.miaoji.data

import kotlin.math.ln
import kotlin.math.sqrt

// 相似笔记：中文按相邻两字、英文按单词切词，标签加权，TF-IDF 余弦相似度
object Related {
    private val word = Regex("[a-z0-9]{2,}")

    fun terms(n: Note): Map<String, Double> {
        val m = HashMap<String, Double>()
        val text = (n.title + "\n" + n.title + "\n" + n.plain).lowercase()
        var prev = ' '
        for (c in text) {
            val han = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN
            if (han && Character.UnicodeScript.of(prev.code) == Character.UnicodeScript.HAN)
                m.merge("$prev$c", 1.0, Double::plus)
            prev = c
        }
        word.findAll(text).forEach { m.merge(it.value, 1.0, Double::plus) }
        n.tags.forEach { m.merge("#" + it.lowercase(), 4.0, Double::plus) }
        Markdown.wikiLinks(n.body).forEach { m.merge("[[" + it.lowercase(), 3.0, Double::plus) }
        if (n.title.isNotBlank()) m.merge("[[" + n.title.trim().lowercase(), 3.0, Double::plus)
        return m
    }

    fun find(
        target: Note,
        all: List<Note>,
        limit: Int = 3,
        min: Double = 0.08,
    ): List<Pair<Note, Double>> {
        val pool = all.filter {
            it.id != target.id && it.trashedAt == 0L && !it.secret && !it.isEmpty
        }
        if (pool.isEmpty()) return emptyList()
        val docs = pool.map { it to terms(it) }
        val t = terms(target)
        val df = HashMap<String, Int>()
        (docs.map { it.second } + listOf(t)).forEach { d ->
            d.keys.forEach { df.merge(it, 1, Int::plus) }
        }
        val total = docs.size + 1.0
        fun vec(d: Map<String, Double>) = d.mapValues { (k, v) ->
            (1 + ln(v)) * ln(1 + total / (df[k] ?: 1))
        }
        val tv = vec(t)
        val tn = sqrt(tv.values.sumOf { it * it }).takeIf { it > 0 } ?: return emptyList()
        return docs
            .map { (n, d) ->
                val v = vec(d)
                val dot = tv.entries.sumOf { (k, w) -> w * (v[k] ?: 0.0) }
                val nn = sqrt(v.values.sumOf { it * it })
                n to if (nn == 0.0) 0.0 else dot / (tn * nn)
            }
            .filter { it.second >= min }
            .sortedByDescending { it.second }
            .take(limit)
    }
}
