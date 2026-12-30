package com.otusfoss.mail

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.mail.core.messages.domain.MailMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pills above an open mail: a long name fades beside the date, and gets its own line on a narrow screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadHeaderPillsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun show(
        mail: MailMessage,
        fontScale: Float = 1f,
    ) {
        compose.showDated(mail, dateContext(listOf(mail), mailDates()), fontScale = fontScale)
        compose.waitForIdle()
    }

    /** The name in the pill, not the one in the reply button. */
    private fun name(mail: MailMessage): SemanticsNodeInteraction {
        val name = mail.sender.name
        val pill = hasContentDescription("From $name. Show details")
        return compose.onNode(hasText(name) and hasAnyAncestor(pill), useUnmergedTree = true)
    }

    private val date get() = compose.onNodeWithText(DATE, useUnmergedTree = true)

    private fun SemanticsNodeInteraction.place(): Rect = fetchSemanticsNode().boundsInRoot

    @Test
    fun theDateStandsBesideANameThatLeavesRoom() {
        show(DateScene.ticket)

        name(DateScene.ticket).assertWhole()
        assertEquals(name(DateScene.ticket).place().center.y, date.place().center.y, 1f)
    }

    @Test
    fun aLongNameGivesWayToTheDate() {
        val mail = DateScene.bill.copy(sender = DateScene.bill.sender.copy(name = "Die Schweizerische Post"))
        show(mail)

        assertEquals(name(mail).place().center.y, date.place().center.y, 1f)
        date.assertWhole()
    }

    @Test
    fun largeTextKeepsTheNameWholeOverTheDate() {
        val mail = DateScene.bill.copy(sender = DateScene.bill.sender.copy(name = "Radia Perlman"))
        show(mail, fontScale = LARGE)

        name(mail).assertWhole()
        assertTrue(date.place().top >= name(mail).place().bottom)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun theDateGoesBelowANameThatNeedsTheLine() {
        show(DateScene.bill, fontScale = LARGE)

        assertTrue(date.place().top >= name(DateScene.bill).place().bottom)
        assertTrue("The name takes most of the line", name(DateScene.bill).place().width > date.place().width)
    }

    private companion object {
        const val DATE = "Yesterday"
        const val LARGE = 2f
    }
}
