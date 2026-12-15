package com.tomato.miaoji

import com.tomato.miaoji.ui.screens.domainSuggestion
import com.tomato.miaoji.ui.screens.pwProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AuthInputTest {
    @Test fun suggestsCommonDomainTypos() {
        assertEquals("3758208070@qq.com", domainSuggestion("3758208070@qq.con"))
        assertEquals("a@gmail.com", domainSuggestion("a@gmial.com"))
        assertEquals("a@163.com", domainSuggestion("a@163.cm"))
    }

    @Test fun leavesValidOrUnknownDomainsAlone() {
        assertNull(domainSuggestion("3758208070@qq.com"))
        assertNull(domainSuggestion("me@tomato.loan"))
        assertNull(domainSuggestion("no-at-sign"))
    }

    @Test fun passwordEdgesMustNotBeSpaces() {
        assertNotNull(pwProblem(" abc12345"))
        assertNotNull(pwProblem("abc12345 "))
        assertNull(pwProblem("abc 12345"))
    }
}
