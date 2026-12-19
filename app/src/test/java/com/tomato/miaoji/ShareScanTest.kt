package com.tomato.miaoji

import com.tomato.miaoji.data.Ocr
import com.tomato.miaoji.data.ShareIntake
import com.tomato.miaoji.data.SharePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareScanTest {
    @Test
    fun wechatStyleLinkKeepsNoteAndUrl() {
        val p = ShareIntake.fromText("", "好文推荐 https://mp.weixin.qq.com/s/abc123")
        assertTrue(p is SharePayload.Link)
        p as SharePayload.Link
        assertEquals("https://mp.weixin.qq.com/s/abc123", p.url)
        assertEquals("好文推荐", p.note)
    }

    @Test
    fun browserSubjectBecomesTitle() {
        val p = ShareIntake.fromText("喵记官网", "https://note.tomato.loan/") as SharePayload.Link
        assertEquals("喵记官网", p.subject)
        val n = ShareIntake.linkDraft(p)
        assertEquals("喵记官网", n.title)
        assertTrue(n.body.contains("(https://note.tomato.loan/)"))
    }

    @Test
    fun plainTextShortBecomesTitle() {
        val n = ShareIntake.textNote(ShareIntake.fromText("", "买牛奶") as SharePayload.Text)
        assertEquals("买牛奶", n.title)
    }

    // 拍照识字版面：坐标取自一张真实测试照片的识别框（周会记录）
    private fun it(t: String, x0: Int, y0: Int, x1: Int, y1: Int) =
        Ocr.Item(t, x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat())

    private val page =
        listOf(
            it("周会记录12月18日", 86, 108, 444, 159),
            it("本周主要完成了悬浮快记的交互改版，新的半弧菜单支持按住滑", 138, 180, 853, 231),
            it("动选择，松手即可打开对应功能，整体手感比上一版顺畅很多。", 89, 224, 789, 274),
            it("拍照识字的识别效果仍需优化：长段落被拆成多行、列表序号丢", 140, 290, 856, 340),
            it("失、标题和正文混在一起，下周重点处理版面还原。", 91, 337, 666, 382),
            it("1.整理云端识别服务的部署脚本", 92, 411, 455, 450),
            it("2.压缩上传照片，长边不超过1600像素", 93, 454, 549, 494),
            it("3.服务繁忙时自动改用本机识别", 95, 501, 457, 540),
            it("口更新官网下载页", 96, 616, 318, 653),
            it(
                "English mixed: the OCR service runs on a 24-core build machine",
                101,
                669,
                852,
                723,
            ),
            it("and answers within two seconds for a typical page.", 102, 717, 701, 763),
        )

    @Test
    fun layoutRebuildsParagraphsListsAndCheckboxes() {
        val t = Ocr.layout(Ocr.rows(page))
        assertEquals(
            "## 周会记录12月18日\n\n本周主要完成了悬浮快记的交互改版，新的半弧菜单支持按住滑动选择，松手即可打开对应功能，整体手感比上一版顺畅很多。\n\n" +
                "拍照识字的识别效果仍需优化：长段落被拆成多行、列表序号丢失、标题和正文混在一起，下周重点处理版面还原。\n\n" +
                "1. 整理云端识别服务的部署脚本\n2. 压缩上传照片，长边不超过1600像素\n3. 服务繁忙时自动改用本机识别\n\n- [ ] 更新官网下载页\n\n" +
                "English mixed: the OCR service runs on a 24-core build machine and answers within two seconds for a typical page.",
            t,
        )
    }

    @Test
    fun sameRowBoxesJoinLeftToRight() {
        val rows = Ocr.rows(listOf(it("世界", 300, 100, 380, 140), it("你好", 100, 102, 180, 141)))
        assertEquals(1, rows.size)
        assertEquals("你好  世界", rows[0].text)
    }

    @Test
    fun emptyPageGivesEmptyText() {
        assertEquals("", Ocr.layout(Ocr.rows(emptyList())))
    }
}
