package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.core.settings.domain.Contributor
import com.otusfoss.core.settings.domain.ContributorSource
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPlatform
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Reaching Contributors from Settings, which asks for the people only then. */
@RunWith(RobolectricTestRunner::class)
class ContributorsPageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var asked = 0

    @Test
    fun settingsOpensTheContributorsAndBackReturns() {
        val host = MailPlatform(contributors = { people })
        compose.show { App(services = FakeFolderServer().services(host = host)) }
        compose.openSettings()
        assertEquals(0, asked)

        openContributors()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Folders & rules").assertIsDisplayed()
        openContributors()
        assertEquals(1, asked)
    }

    private fun openContributors() {
        compose.tapRow("Contributors")
        val person = hasContentDescription("mira-solberg, 12 contributions")
        compose.waitUntil { compose.onAllNodes(person).fetchSemanticsNodes().isNotEmpty() }
    }

    private val people =
        object : ContributorSource {
            override suspend fun contributors(): List<Contributor> {
                asked++
                return listOf(Contributor("mira-solberg", 12, null))
            }

            override suspend fun picture(
                contributor: Contributor,
                size: Int,
            ): ByteArray? = null
        }
}
