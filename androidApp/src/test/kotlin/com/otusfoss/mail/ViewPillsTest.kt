package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.SidebarPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ViewPillsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun pill(name: String) = compose.onNode(hasText(name) and isToggleable())

    private fun choice(name: String) = compose.onNode(hasText(name) and isToggleable() and hasAnyAncestor(isDialog()))

    @Test
    fun saveToTheRowThenReturnToTheInboxAndReapplyTheSavedFilters() {
        val scene = SavedViewScene(compose).apply { show() }
        scene.openFilters()
        compose.filterTab("Unread").performClick()
        scene.tap("Save view")
        compose.onNode(hasSetTextAction() and hasText("Unread")).performTextReplacement("Catch up")
        compose.onNodeWithText("Pin to Inbox").assertIsOff().performClick()
        compose.onNodeWithText("Save").performClick()
        pill("Catch up").assertIsOn().assertIsDisplayed()
        val view =
            scene.store
                .read()
                .values
                .single()
        assertEquals(
            InboxPill.defaults(readLater = false) + InboxPill.View(view.id),
            scene.behavior.behavior.list.pills,
        )
        // A temporary change on the view's page must not replace the filter behind its shortcut.
        pill("Unread").performClick()
        compose.onNodeWithContentDescription("Open filters").assertIsDisplayed()
        pill("Catch up").performClick()
        compose.waitForNode(hasText("Search mail"))
        scene.restart()
        pill("Catch up").assertIsOff().performClick()
        compose.waitForNode(hasText("Search Catch up"))
        pill("Unread").assertIsOn()
        assertEquals(view, scene.store.read()[view.id])
    }

    @Test
    fun theInboxEditsTheOrderAndSettingsCanUnpinWithoutDeleting() {
        val view = SavedViewScene.unread.copy(name = "Orders")
        val scene = SavedViewScene(compose, view)
        scene.behavior.updateSidebar { it.copy(startPage = SidebarPin.Inbox) }
        scene.show()
        scene.openFilters()
        scene.tap("Edit pills")
        choice(view.name).performScrollTo().performClick()
        val move =
            choice(view.name)
                .fetchSemanticsNode()
                .config[SemanticsActions.CustomActions]
                .single { it.label == "Move up" }
        compose.runOnUiThread { move.action() }
        compose.onNodeWithText("Done").performClick()
        scene.tap("Show ", substring = true)
        val expected = listOf(InboxPill.Filter.Unread, InboxPill.View(view.id), InboxPill.Filter.Attachments)
        assertEquals(expected, scene.behavior.behavior.list.pills)
        pill(view.name).assertIsDisplayed()
        compose.openSettings("Mail behavior")
        compose.onNodeWithText("3 shown").assertIsDisplayed()
        compose.onNodeWithText("Pills").performScrollTo().performClick()
        choice(view.name).assertIsOn().performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("2 shown").assertIsDisplayed()
        assertEquals(InboxPill.defaults(readLater = false), scene.behavior.behavior.list.pills)
        assertEquals(view, scene.store.read()[view.id])
        assertTrue(SidebarPin.View(view.id) in scene.layout.pinned)
    }

    @Test
    fun aViewAloneKeepsFiltersAvailableAndReloadsMatchingMail() {
        val view = SavedViewScene.orders
        val scene = SavedViewScene(compose, view)
        scene.behavior.updateSidebar { it.without(SidebarPin.View(view.id)) }
        scene.behavior.updateList { it.copy(pills = listOf(InboxPill.View(view.id))) }
        scene.show()
        pill(view.name).performClick()
        compose.waitForNode(hasText("Order shipped"))
        compose.onNodeWithText("Welcome").assertDoesNotExist()
        scene.server.subjects["r"] = "Order delivered"
        val height = compose.activity.window.decorView.height
        compose.onNodeWithText("Order shipped").performTouchInput {
            swipeDown(startY = centerY, endY = centerY + height * 0.9f, durationMillis = 400)
        }
        compose.waitForNode(hasText("Order delivered"))
        pill(view.name).assertIsOn().performClick()
        compose.waitForNode(hasText("Welcome"))
        scene.openFilters()
        scene.tap("Edit pills")
        choice(view.name).performClick()
        compose.onNodeWithText("Done").performClick()
        scene.tap("Show ", substring = true)
        pill(view.name).assertDoesNotExist()
        scene.openFilters()
        scene.tap("Edit pills")
        choice(view.name).assertIsOff()
    }

    @Test
    fun deletingOneOfTwoViewsWithTheSameNameRemovesOnlyItsShortcut() {
        val view = SavedViewScene.unread
        val twin = view.copy(id = "other", query = "invoice")
        val scene = SavedViewScene(compose, view, twin)
        scene.behavior.updateList { it.copy(pills = listOf(InboxPill.View(view.id), InboxPill.View(twin.id))) }
        scene.show()
        scene.openEditor()
        scene.scrollEditorToEnd()
        compose.onNodeWithText("Delete view").performClick()
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForNode(hasText("Search mail"))
        assertEquals(listOf(InboxPill.View(twin.id)), scene.behavior.behavior.list.pills)
        pill(twin.name).assertIsOff()
    }
}
