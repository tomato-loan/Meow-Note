package com.tomato.miaoji

import com.tomato.miaoji.data.Note
import com.tomato.miaoji.data.Related
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelatedTest {
    private val a = Note(id = "a", title = "番茄工作法", body = "专注 25 分钟，休息 5 分钟。#效率 [[时间管理]]")
    private val b = Note(id = "b", title = "时间管理", body = "番茄工作法让专注变得简单。#效率")
    private val c = Note(id = "c", title = "红烧肉", body = "五花肉切块，冰糖炒色。#菜谱")

    @Test
    fun relatedPrefersSharedTopic() {
        val r = Related.find(a, listOf(a, b, c))
        assertEquals("b", r.first().first.id)
        assertTrue(r.none { it.first.id == "c" })
    }
}
