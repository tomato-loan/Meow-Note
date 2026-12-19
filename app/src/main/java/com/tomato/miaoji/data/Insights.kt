package com.tomato.miaoji.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Insights(
    val days: Map<String, Int>,
    val streak: Int,
    val longest: Int,
    val notes: Int,
    val words: Int,
    val todayNotes: Int,
    val topHour: Int,
    val hours: IntArray,
    val tags: List<Pair<String, Int>>,
)

// 写作统计：合并编辑日志与笔记的创建、修改时间
object Stats {
    private val fmt = SimpleDateFormat("yyyyMMdd", Locale.CHINA)

    fun dayKey(t: Long): String = fmt.format(Date(t))

    fun compute(
        notes: List<Note>,
        log: Map<String, Int>,
        now: Long = System.currentTimeMillis(),
    ): Insights {
        val live = notes.filter { it.trashedAt == 0L }
        val days = HashMap<String, Int>(log)
        val hours = IntArray(24)
        val cal = Calendar.getInstance()
        live.forEach { n ->
            days.merge(dayKey(n.created), 1, Int::plus)
            if (dayKey(n.updated) != dayKey(n.created)) days.merge(dayKey(n.updated), 1, Int::plus)
            cal.timeInMillis = n.created
            hours[cal.get(Calendar.HOUR_OF_DAY)]++
        }
        fun run(from: Long): Int {
            var n = 0
            val c = Calendar.getInstance().apply { timeInMillis = from }
            while ((days[dayKey(c.timeInMillis)] ?: 0) > 0) {
                n++
                c.add(Calendar.DAY_OF_YEAR, -1)
            }
            return n
        }
        val today = run(now)
        val streak = if (today > 0) today else run(now - 86_400_000)
        var longest = 0
        var cur = 0
        val sorted = days.filter { it.value > 0 }.keys.sorted()
        var prev: Calendar? = null
        sorted.forEach { k ->
            val c = Calendar.getInstance().apply { time = fmt.parse(k)!! }
            cur = if (prev != null && isNextDay(prev!!, c)) cur + 1 else 1
            longest = maxOf(longest, cur)
            prev = c
        }
        return Insights(
            days = days,
            streak = streak,
            longest = maxOf(longest, streak),
            notes = live.count { !it.secret },
            words = live.filter { !it.secret }.sumOf { Blocks.wordCount(it) },
            todayNotes = live.count { dayKey(it.updated) == dayKey(now) },
            topHour = hours.indices.maxByOrNull { hours[it] } ?: 21,
            hours = hours,
            tags =
                live
                    .filter { !it.secret }
                    .flatMap { it.tags }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .take(12)
                    .map { it.key to it.value },
        )
    }

    private fun isNextDay(a: Calendar, b: Calendar): Boolean {
        val x = a.clone() as Calendar
        x.add(Calendar.DAY_OF_YEAR, 1)
        return x.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            x.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}
