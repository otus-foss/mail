package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The search room's filter chips, the People and Accounts sheets they open, and the Folders filter sheet. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class SearchRoomScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun openSearch() {
        compose.showControlInbox(mailboxSearch = ControlPanelFixtures.mailboxSearch)
        compose.openSearch()
    }

    @Test
    fun filterChips() = compose.screenshot("search_room/chips")

    /** People first, then the mail that matches. */
    @Test
    fun typedName() {
        compose.searchField().performTextInput("gra")
        compose.screenshot("search_room/typed")
    }

    @Test
    fun peopleSheet() {
        compose.onNodeWithText("People").performClick()
        compose.pickRow("grace.hopper@example.org").performClick()
        compose.screenshot("search_room/people")
    }

    @Test
    fun peopleSheetInLight() {
        compose.showControlInbox(palette(ThemeBase.Light))
        compose.openSearch()
        compose.onNodeWithText("People").performClick()
        compose.pickRow("grace.hopper@example.org").performClick()
        compose.screenshot("search_room/people_light")
    }

    @Test
    fun pickedPerson() {
        compose.onNodeWithText("People").performClick()
        compose.pickRow("grace.hopper@example.org").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.screenshot("search_room/picked")
    }

    @Test
    fun accountsSheet() {
        compose.onNodeWithText("All accounts").performScrollTo().performClick()
        compose.pickRow("florian@rubylabs.design").performClick()
        compose.screenshot("search_room/accounts")
    }

    @Test
    fun foldersSheet() {
        compose.onNodeWithContentDescription("All filters").performClick()
        compose.onNodeWithContentDescription("Folders, Any, opens page").performScrollTo().performClick()
        compose.waitForText("Spam")
        compose.pickRow("Acme").performScrollTo().performClick()
        compose.screenshot("search_room/folders_sheet")
    }
}
