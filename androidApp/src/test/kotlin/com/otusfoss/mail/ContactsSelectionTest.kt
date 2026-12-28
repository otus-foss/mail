package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Selecting people in Contacts by their avatars, as mail in the inbox. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ContactsSelectionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer().apply { contacts = FakeContactBooks() }

    @Test
    fun aTapOnAnAvatarSelectsAndAnotherTapDeselects() {
        compose.openContacts(server)
        tapAvatar(ALAN)
        compose.onNode(hasText(ALAN) and isSelected()).assertIsDisplayed()
        tapAvatar(CHARLES)
        compose.onNode(hasText(CHARLES) and isSelected()).assertIsDisplayed()
        tapAvatar(ALAN)
        compose.onNode(hasText(ALAN) and isSelected()).assertDoesNotExist()
        compose.onNode(hasText(CHARLES) and isSelected()).assertIsDisplayed()
    }

    private fun tapAvatar(name: String) {
        compose.onNode(hasText(name) and hasClickAction()).performTouchInput { click(avatar()) }
        compose.waitForIdle()
    }

    private companion object {
        const val ALAN = "Alan Turing"
        const val CHARLES = "Charles Babbage"
    }
}
