package com.otusfoss.mail.core.settings.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MailListLayoutTest {
    @Test
    fun aLayoutSurvivesEncoding() {
        val layout =
            MailListLayout(
                order = ListOrder.SenderFirst,
                preview = PreviewLines.Two,
                showSender = false,
                folderIcons = false,
                dateStyle = DateStyle.FullMonths,
                showThisYear = false,
                size = RowSize.Compact,
            )
        assertEquals(layout, MailListLayout.decode(MailListLayout.encode(layout)))
    }

    @Test
    fun aNewUserSeesTheMonthAndNoYearInThisYearsDates() {
        val layout = MailListLayout.decode("")
        assertEquals(DateStyle.RelativeMonths, layout.dateStyle)
        assertFalse(layout.showThisYear)
    }

    @Test
    fun savedListSettingsKeepTheirDates() {
        val layout = MailListLayout.decode("size=compact\ndateStyle=relative\nshowThisYear=true")
        assertEquals(DateStyle.Relative, layout.dateStyle)
        assertTrue(layout.showThisYear)
    }

    @Test
    fun missingAndUnknownValuesReadAsTheDefaults() {
        assertEquals(MailListLayout(), MailListLayout.decode(""))
        assertEquals(
            MailListLayout(preview = PreviewLines.One),
            MailListLayout.decode("order=middle\npreview=one\nshowSender=maybe\nsize=huge\nlater=true"),
        )
    }
}
