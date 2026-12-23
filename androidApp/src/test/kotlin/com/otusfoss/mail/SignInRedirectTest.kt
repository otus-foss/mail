package com.otusfoss.mail

import android.app.Activity
import android.content.Intent
import android.net.Uri
import com.otusfoss.core.accounts.domain.BrowserReturn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.time.Duration.Companion.milliseconds

/** The way out to the user's browser for a provider's sign-in, and the way back. */
@RunWith(RobolectricTestRunner::class)
class SignInRedirectTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val browser = AndroidSignInBrowser().apply { attach(activity) }
    private val redirect = "${BuildConfig.APPLICATION_ID}:/oauth/mail.example.org:8443?code=c&state=s"

    private fun redirectIntent() =
        Intent(Intent.ACTION_VIEW, Uri.parse(redirect)).addCategory(Intent.CATEGORY_BROWSABLE)

    private fun next(): BrowserReturn? = runBlocking { withTimeoutOrNull(100.milliseconds) { browser.returns.first() } }

    @Test
    fun thePageOpensAsATabOfTheUsersBrowser() {
        assertTrue(browser.open("https://mail.example.org/login?state=s"))
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals("https://mail.example.org/login?state=s", intent.dataString)
        assertNull("The user's own browser opens it", intent.component)
        assertTrue(intent.hasExtra("android.support.customtabs.extra.SESSION"))
    }

    @Test
    fun aDeviceWithoutABrowserSaysSo() {
        shadowOf(activity.application).checkActivities(true)
        assertFalse(browser.open("https://mail.example.org/login"))
        browser.resumed()
        assertNull(next())
    }

    @Test
    fun aRedirectArrivesUnchangedBeforeTheResumeThatFollowsIt() {
        browser.open("https://mail.example.org/login")
        assertTrue(browser.take(redirectIntent()))
        browser.resumed()
        assertEquals(redirect, (next() as BrowserReturn.Redirected).uri)
        assertEquals(BrowserReturn.Resumed, next())
    }

    @Test
    fun comingBackIsReportedOnceForEachPage() {
        browser.resumed()
        assertNull(next())
        browser.open("https://mail.example.org/login")
        browser.resumed()
        browser.resumed()
        assertEquals(BrowserReturn.Resumed, next())
        assertNull(next())
    }

    @Test
    fun otherIntentsAndOldRedirectsAreLeftAlone() {
        assertFalse(browser.take(Intent(Intent.ACTION_VIEW, Uri.parse("mailto:ada@example.org"))))
        assertFalse(browser.take(Intent(Intent.ACTION_MAIN)))
        browser.take(redirectIntent().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertNull(next())
    }

    @Test
    fun theManifestSendsTheRedirectToMailAndMailKeepsNoCode() {
        val found = activity.packageManager.queryIntentActivities(redirectIntent(), 0).map { it.activityInfo.name }
        assertEquals(listOf(MainActivity::class.java.name), found)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup()
        main.newIntent(redirectIntent())
        assertNull(main.get().intent.data)
    }
}
