package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.captureRoboImage
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.MailboxStyle
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarLayout
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Upcoming in the sidebar, as the design's frame 21 draws it, and the ways to its page and back. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class UpcomingSidebarTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    // One test a theme: a second composition in one activity would restore the open sidebar.
    @Test
    fun theTileInOtus() = tileIn(ThemeBase.Otus)

    @Test
    fun theTileInLight() = tileIn(ThemeBase.Light)

    @Test
    fun theTileInBlack() = tileIn(ThemeBase.Black)

    @Test
    fun theRow() {
        openSidebar(MailBehavior(sidebar = SidebarBehavior(SidebarLayout(mailboxes = MailboxStyle.Rows))))
        compose.screenshot("upcoming/sidebar_rows")
    }

    @Test
    @Config(fontScale = 2f)
    fun theTileInLargeType() {
        openSidebar()
        compose.waitForIdle()
        // The sidebar alone: at this size the bar behind it has a height that depends on earlier tests.
        compose
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
            .captureRoboImage("src/test/screenshots/upcoming/sidebar_large_type.png")
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun theTileOnANarrowScreen() {
        openSidebar()
        compose.screenshot("upcoming/sidebar_narrow")
    }

    @Test
    fun theTileRightToLeft() {
        openSidebar(direction = LayoutDirection.Rtl)
        compose.screenshot("upcoming/sidebar_rtl")
    }

    @Test
    fun theTileOpensThePageAndBackReturnsToTheInbox() {
        openSidebar()

        tile().performClick()
        compose.waitForText("Search Upcoming")
        goBack()

        compose.waitForText("Search mail")
    }

    @Test
    fun withFindDatesOffThereIsNoTile() {
        openSidebar(MailBehavior(read = ReadBehavior(findDates = false)))

        tile().assertDoesNotExist()
    }

    @Test
    fun theStartPageOpensOnUpcomingAndBackReturnsToTheInbox() {
        show(startingOnUpcoming())

        compose.waitForText("Search Upcoming")
        goBack()

        compose.waitForText("Search mail")
    }

    @Test
    fun turningFindDatesOffLeavesTheOpenPageForTheInbox() {
        val behavior = show(startingOnUpcoming())
        compose.waitForText("Search Upcoming")

        compose.runOnUiThread { behavior.updateRead { it.copy(findDates = false) } }

        compose.waitForText("Search mail")
    }

    @Test
    fun theStartPageOpensTheInboxWhileFindDatesIsOff() {
        show(startingOnUpcoming().copy(read = ReadBehavior(findDates = false)))

        compose.waitForText("Search mail")
        compose.onNodeWithText("Search Upcoming").assertDoesNotExist()
    }

    private fun tileIn(base: ThemeBase) {
        openSidebar(base = base)
        compose.screenshot("upcoming/sidebar_${base.name.lowercase()}")
    }

    private fun startingOnUpcoming() = MailBehavior(sidebar = SidebarBehavior(startPage = SidebarPin.Upcoming))

    private fun tile() = compose.onNode(hasContentDescription("Upcoming") and isSelectable())

    private fun goBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun openSidebar(
        behavior: MailBehavior = MailBehavior(),
        base: ThemeBase = ThemeBase.Otus,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        show(behavior, base, direction)
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.waitForText("Receipts")
        compose.waitForIdle()
    }

    private fun show(
        behavior: MailBehavior,
        base: ThemeBase = ThemeBase.Otus,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ): MailBehaviorState {
        val theme = ThemeSettingsState(inMemoryChoice()).apply { select(ThemeChoice(base)) }
        val state = MailBehaviorState(initial = behavior)
        val server = FakeFolderServer()
        // The system folders frame 21 draws beside the tile.
        server.folders +=
            listOf("drafts", "sent", "archive", "junk", "trash").map { role ->
                """{"id": "$role", "name": "$role", "role": "$role"}"""
            }
        val services = server.services()
        compose.show {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                App(SharedSettings(theme = theme), services = services, behaviorState = state)
            }
        }
        return state
    }
}
