package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The first run on a device where Calendar is signed in. */
@RunWith(RobolectricTestRunner::class)
class CalendarSignInTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val logins = InMemoryLoginStore()

    @Test
    fun oneTapSignsInWithACopyOfCalendarsLogin() {
        openSignIn(CalendarLogins("ada@example.org"))
        compose.onNodeWithText("Continue as ada@example.org").performClick()
        compose.waitForNode(hasText("Choose your privacy"))
        assertEquals(listOf("ada@example.org"), logins.logins().map { it.username })
    }

    @Test
    fun severalAccountsAreAllPickedAndConnectTogether() {
        openSignIn(CalendarLogins("ada@example.org", "grace@example.org"))
        compose.onNodeWithText("ada@example.org").assertIsOn()
        compose.onNodeWithText("Connect 2 Calendar accounts").performClick()
        compose.waitForNode(hasText("Choose your privacy"))
        assertEquals(listOf("ada@example.org", "grace@example.org"), logins.logins().map { it.username })
    }

    @Test
    fun aCalendarAccountWithoutMailSaysSoAndIsNotSaved() {
        openSignIn(CalendarLogins("ada@example.org"), capability = "urn:ietf:params:jmap:calendars")
        compose.onNodeWithText("Continue as ada@example.org").performClick()
        compose.waitForNode(hasText("doesn't offer mail over JMAP", substring = true))
        assertEquals(0, logins.logins().size)
    }

    @Test
    fun withoutCalendarThereIsOnlyTheForm() {
        openSignIn(CalendarLogins())
        compose.onNodeWithText("Continue as", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Server").assertIsDisplayed()
    }

    private fun openSignIn(
        calendar: CalendarLogins,
        capability: String = "urn:ietf:params:jmap:mail",
    ) {
        val services =
            MailServices(logins, host = MailPlatform(calendarLogins = calendar)) { JmapClient(server(capability)) }
        val behavior = MailBehaviorState(initial = MailBehavior(onboarded = false))
        compose.show { App(services = services, behaviorState = behavior) }
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForIdle()
    }

    /** A server whose one account has only [capability], and which holds nothing. */
    private fun server(capability: String) =
        MockEngine { request ->
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            val body = (request.body as? TextContent)?.text
            respond(
                if (body == null) session(capability) else jmapReply(body) { _, _ -> listResult("s", emptyList()) },
                headers = json,
            )
        }

    private fun session(capability: String) =
        """{"capabilities": {"urn:ietf:params:jmap:core": {}, "$capability": {}},
            "accounts": {"d1": {"name": "Ada", "accountCapabilities": {"$capability": {}}}},
            "primaryAccounts": {"$capability": "d1"}, "username": "ada", "apiUrl": "/jmap/"}"""
}
