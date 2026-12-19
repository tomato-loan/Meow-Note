package com.tomato.miaoji.data

// 偏好只存稳定的键名。旧版本缺少的卡片追加在最后，未知项不影响整条。
enum class HomeCard(val label: String) {
    Streak("连续记录"),
    Goal("今日字数"),
    Recall("回顾"),
    Calendar("日历"),
    Daily("今日日记"),
    Anniversary("那年今日");

    companion object {
        fun ordered(keys: String): List<HomeCard> = buildList {
            keys.split(',').forEach { key ->
                entries.firstOrNull { it.name == key && it !in this }?.let { add(it) }
            }
            entries.forEach { if (it !in this) add(it) }
        }
    }
}

enum class DiaryStyle(val label: String) {
    Classic("经典三问"),
    Line("一句话"),
    Evening("晚间复盘");

    fun body(): String =
        when (this) {
            Classic -> Templates.all.first().body()
            Line -> "#日记\n\n"
            Evening -> "#日记 #复盘\n\n## 今天的小确幸\n\n\n## 学到的一件事\n\n\n## 明天想做的事\n\n- [ ] "
        }
}

// 优先认本机今天写过的那篇，改过标题也能续写；旧版本和同步来的日记仍可按日期标题找到。
fun dailyNote(notes: List<Note>, id: String?, title: String, day: String): Note? {
    fun eligible(n: Note) =
        !n.secret && n.trashedAt == 0L && !n.isEmpty && Stats.dayKey(n.created) == day
    if (id != null)
        notes
            .firstOrNull { it.id == id && eligible(it) }
            ?.let {
                return it
            }
    return notes.firstOrNull { it.title == title && eligible(it) }
}
