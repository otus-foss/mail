package com.otusfoss.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.components.PersonSheet
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Read view's People sheet, opened from the menu of a message from Grace to Alex and four others. */
@RunWith(RobolectricTestRunner::class)
class ReadPeopleSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures

    @Test
    fun listsEveryoneElseByRole() {
        val own = OwnAddresses(mapOf("acc" to listOf(fixtures.alex.address)))
        val message = fixtures.thread.first()
        val context =
            fixtures.read(listOf(message), setOf("in"), own = own) {
                services =
                    with(services) {
                        ReadServices(
                            newsletters,
                            headers,
                            edits,
                            PersonSheet {
                                _,
                                _,
                                ->
                            },
                            files,
                            categories,
                            sender,
                            links,
                        )
                    }
            }
        compose.show {
            OtusTheme {
                ProvideTextStyle(panelTextStyle()) {
                    Box(Modifier.fillMaxSize()) {
                        MessageScreen(message, fixtures.actions(), null, context, setOf("in"), onClose = {})
                    }
                }
            }
        }
        compose.waitForNode(hasText("Q4", substring = true))
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText("People (5)").performScrollTo().performClick()
        compose.onNodeWithText("Wrote").assertIsDisplayed()
        compose.onNodeWithText("grace@navy.example").assertIsDisplayed()
        compose.screenshot("read/people_sheet")
    }
}
