package com.otusfoss.mail

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.accounts.data.SignInClient
import com.otusfoss.core.accounts.data.fastmail
import com.otusfoss.core.accounts.domain.BrowserReturn
import com.otusfoss.core.accounts.domain.SignInBrowser
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.AuthMethod
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.BrowserSignIn
import com.otusfoss.mail.app.MailPlatform
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The first run's sign-in step through a provider's page, against a fake Fastmail and browser. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ProviderSignInTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val logins = InMemoryLoginStore()
    private val browser = PageBrowser()

    private val server =
        MockEngine { request ->
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            val isSignedIn = request.headers[HttpHeaders.Authorization] == "Bearer access"
            when {
                request.url.encodedPath == "/oauth/refresh" -> respond(TOKENS, HttpStatusCode.OK, json)
                !isSignedIn -> respond("", HttpStatusCode.Unauthorized)
                request.url.encodedPath == "/jmap/session" -> respond(SESSION, HttpStatusCode.OK, json)
                else -> respond(mailboxes((request.body as TextContent).text), HttpStatusCode.OK, json)
            }
        }

    @Test
    fun aDeniedSignInIsTriedAgainAndConnects() {
        openConnectStep(ThemeBase.Otus)
        compose.screenshot("onboarding/connect_provider")
        compose.onNodeWithText("Sign in with Fastmail").performClick()
        compose.waitForText("Waiting for the browser…")
        compose.waitUntil { browser.pages.size == 1 }
        compose.onNodeWithText("Waiting for the browser…").assertIsNotEnabled()
        compose.screenshot("onboarding/connect_provider_waiting")
        browser.answer("error=access_denied")
        compose.waitForNode(hasText("Access was denied", substring = true))
        compose.screenshot("onboarding/connect_provider_failed")
        compose.onNodeWithText("Try again").performClick()
        compose.waitUntil { browser.pages.size == 2 }
        browser.answer("code=c")
        compose.waitForText("Choose your privacy")
        assertEquals(AuthMethod.OAuth, logins.logins().single().method)
    }

    @Test
    fun providerStepInLight() {
        openConnectStep(ThemeBase.Light)
        compose.screenshot("onboarding/connect_provider_light")
    }

    @Test
    fun providerStepInBlack() {
        openConnectStep(ThemeBase.Black)
        compose.screenshot("onboarding/connect_provider_black")
    }

    private fun openConnectStep(theme: ThemeBase) {
        val signIn =
            BrowserSignIn(
                SignInClient(
                    "Otus Mail",
                    "com.otusfoss.mail",
                    listOfNotNull(fastmail("https://app.example.org/client.json")),
                ),
                browser,
                InMemoryStringMapStore(),
            )
        val services = MailServices(logins, host = MailPlatform(signIn = signIn)) { JmapClient(server) }
        val settings = SharedSettings(theme = ThemeSettingsState(inMemoryChoice()).apply { select(ThemeChoice(theme)) })
        val behavior = MailBehaviorState(initial = MailBehavior(onboarded = false))
        compose.show { App(settings, services, behavior) }
        compose.waitForText("Connect an account")
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForText("Connect your account")
    }

    private class PageBrowser : SignInBrowser {
        private val answers = Channel<BrowserReturn>(Channel.UNLIMITED)
        val pages = mutableListOf<Url>()
        override val returns = answers.receiveAsFlow()

        override fun open(url: String): Boolean = pages.add(Url(url))

        /** The redirect that answers the last page, then the return to the app. */
        fun answer(answer: String) {
            val page = pages.last().parameters
            val state = "state=${page["state"]}&iss=https://api.fastmail.com"
            answers.trySend(BrowserReturn.Redirected("${page["redirect_uri"]}?$answer&$state"))
            answers.trySend(BrowserReturn.Resumed)
        }
    }

    private companion object {
        const val TOKENS = """{"access_token":"access","token_type":"bearer","expires_in":3600,"refresh_token":"r"}"""
        const val SESSION = """{"capabilities": {"urn:ietf:params:jmap:core": {}, "urn:ietf:params:jmap:mail": {}},
            "accounts": {"d1": {"name": "Ada", "accountCapabilities": {"urn:ietf:params:jmap:mail": {}}}},
            "primaryAccounts": {"urn:ietf:params:jmap:mail": "d1"},
            "username": "ada@example.org", "apiUrl": "/jmap/"}"""

        fun mailboxes(body: String) =
            jmapReply(body) { method, _ -> listResult("m", emptyList()).takeIf { method == "Mailbox/get" } }
    }
}
