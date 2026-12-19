package com.tomato.miaoji.ui.kit

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Fmt {
    private fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }

    private fun f(p: String, t: Long) = SimpleDateFormat(p, Locale.CHINA).format(Date(t))

    fun sameDay(a: Long, b: Long): Boolean {
        val x = cal(a)
        val y = cal(b)
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) &&
            x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }

    fun relative(t: Long, now: Long = System.currentTimeMillis()): String {
        val diff = now - t
        return when {
            diff in 0 until 60_000 -> "刚刚"
            diff in 0 until 3_600_000 -> "${diff / 60_000} 分钟前"
            sameDay(t, now) -> f("HH:mm", t)
            sameDay(t, now - 86_400_000) -> "昨天 " + f("HH:mm", t)
            cal(t).get(Calendar.YEAR) == cal(now).get(Calendar.YEAR) -> f("M月d日", t)
            else -> f("yyyy年M月d日", t)
        }
    }

    fun full(t: Long) = f("yyyy年M月d日 HH:mm", t)

    fun due(t: Long, now: Long = System.currentTimeMillis()): String =
        when {
            sameDay(t, now) -> "今天 " + f("HH:mm", t)
            sameDay(t, now + 86_400_000) -> "明天 " + f("HH:mm", t)
            sameDay(t, now - 86_400_000) -> "昨天 " + f("HH:mm", t)
            cal(t).get(Calendar.YEAR) == cal(now).get(Calendar.YEAR) -> f("M月d日 HH:mm", t)
            else -> f("yyyy年M月d日 HH:mm", t)
        }

    fun stamp(t: Long) = f("yyyy-MM-dd HH:mm", t)

    fun bytes(n: Long): String =
        when {
            n < 1024 -> "$n B"
            n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
            else -> "%.1f MB".format(n / 1048576.0)
        }

    fun greeting(now: Long = System.currentTimeMillis()): String =
        when (cal(now).get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "早上好"
            in 11..13 -> "中午好"
            in 14..17 -> "下午好"
            in 18..22 -> "晚上好"
            else -> "夜深了"
        }

    fun weekday(now: Long = System.currentTimeMillis()): String =
        f("M月d日 ", now) +
            listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")[cal(now).get(Calendar.DAY_OF_WEEK) - 1]
}
