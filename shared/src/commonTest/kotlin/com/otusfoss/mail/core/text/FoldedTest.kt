package com.otusfoss.mail.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class FoldedTest {
    @Test
    fun aLimitCutsNoWordInTwo() {
        assertEquals(" pay", "casino pay".wordsBefore(place = 10, most = 6))
        assertEquals("by friday 19 ", "pay by friday 19 november".wordsAfter(place = 4, most = 15))
    }

    @Test
    fun whatFitsStaysWhole() {
        assertEquals("not", "is not due".wordsBefore(place = 6, most = 3))
        assertEquals("zahlungs", "die zahlungsfrist".wordsBefore(place = 12, most = 8))
        assertEquals("due", "is due".wordsAfter(place = 3, most = 20))
    }
}
