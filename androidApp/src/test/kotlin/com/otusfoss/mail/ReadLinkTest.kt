package com.otusfoss.mail

import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The addresses in a plain text email: a tap opens one, holding it does not. */
@RunWith(RobolectricTestRunner::class)
class ReadLinkTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val opened = mutableListOf<String>()
    private val browser =
        object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }

    @Test
    fun aTapOpensALinkAndHoldingItDoesNot() {
        val fixtures = ReadViewFixtures
        val message = fixtures.invoice.copy(id = "link", emailId = "link", body = LINK)
        compose.show {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                OtusTheme {
                    ProvideTextStyle(panelTextStyle()) {
                        val context = fixtures.read(listOf(message))
                        MessageScreen(message, fixtures.actions(), null, context, setOf("in"), onClose = {})
                    }
                }
            }
        }
        compose.waitForNode(hasText(LINK))
        val link = compose.onNode(hasText(LINK))
        link.performTouchInput { longClick(Offset(centerX / 4, 10f)) }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), opened)
        link.performTouchInput { click(Offset(centerX / 4, 10f)) }
        compose.waitForIdle()
        assertEquals(listOf(LINK), opened)
    }

    private companion object {
        const val LINK = "https://plan.example.org/week-52"
    }
}
