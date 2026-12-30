package com.otusfoss.mail.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class GroupPlacesTest {
    @Test
    fun aGroupThatOpensItsMatchStartsWithIt() {
        val stay = checkNotNull(Regex("""(?<= )(\d{1,2})\. to $""").find("from 3. to "))
        assertEquals(5..5, stay.openingGroup)
        assertEquals("3", "from 3. to ".substring(stay.openingGroup))
    }

    @Test
    fun aGroupThatClosesItsMatchEndsWithIt() {
        // The word stands twice, and only the place of the match tells which one the group holds.
        val label = checkNotNull(Regex("""new (date)(?=:)""").find("date, new date: 4 May"))
        assertEquals(10..13, label.closingGroup)
        assertEquals("date", "date, new date: 4 May".substring(label.closingGroup))
    }
}
