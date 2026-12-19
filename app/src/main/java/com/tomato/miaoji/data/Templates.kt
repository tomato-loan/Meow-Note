package com.tomato.miaoji.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Template(
    val id: String,
    val name: String,
    val title: () -> String,
    val body: () -> String,
)

object Templates {
    private fun f(p: String, t: Long = System.currentTimeMillis()) =
        SimpleDateFormat(p, Locale.CHINA).format(Date(t))

    private fun week() =
        listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")[
            Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1]

    val dailyTitle
        get() = f("M月d日") + " " + week()

    val all =
        listOf(
            Template(
                "diary",
                "日记",
                { dailyTitle },
                {
                    "#日记\n\n## 今天发生了什么\n\n\n## 心情\n\n\n## 想记住的一件事\n\n"
                },
            ),
            Template(
                "meeting",
                "会议纪要",
                { "会议纪要 " + f("M月d日") },
                {
                    "> [!note] ${f("yyyy-MM-dd HH:mm")}\n\n## 参会人\n\n- \n\n## 议题\n\n1. \n\n## 结论\n\n\n## 待办\n\n- [ ] \n"
                },
            ),
            Template(
                "reading",
                "读书笔记",
                { "读书笔记" },
                {
                    "#读书\n\n| 书名 | 作者 | 进度 |\n| --- | --- | --- |\n|  |  |  |\n\n## 摘录\n\n> \n\n## 想法\n\n"
                },
            ),
            Template(
                "week",
                "周计划",
                { f("M月d日") + " 这一周" },
                {
                    "## 本周目标\n\n- [ ] \n- [ ] \n- [ ] \n\n## 每日安排\n\n| 日期 | 安排 |\n| --- | --- |\n| 周一 |  |\n| 周二 |  |\n| 周三 |  |\n| 周四 |  |\n| 周五 |  |\n\n## 复盘\n\n"
                },
            ),
            Template(
                "travel",
                "出行清单",
                { "出行清单" },
                {
                    "## 证件\n\n- [ ] 身份证\n- [ ] 充电器\n- [ ] 耳机\n\n## 衣物\n\n- [ ] \n\n## 行程\n\n1. \n"
                },
            ),
            Template(
                "idea",
                "灵感速记",
                { "" },
                {
                    "#灵感\n\n**一句话：**\n\n**为什么值得做：**\n\n**下一步：**\n- [ ] \n"
                },
            ),
        )
}
