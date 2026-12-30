package com.otusfoss.mail

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import com.otusfoss.core.accounts.domain.BrowserReturn
import com.otusfoss.core.accounts.domain.SignInBrowser
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import java.lang.ref.WeakReference

/**
 * Shows a provider's page in a tab of the user's own browser, over Mail, or in the browser itself
 * when it has no such tabs. The page needs an activity, so [attach] names the one in front.
 * Returns wait until the account setup reads them, as after a start from a redirect.
 */
class AndroidSignInBrowser : SignInBrowser {
    private var activity = WeakReference<Activity>(null)
    private val pending = Channel<BrowserReturn>(Channel.UNLIMITED)
    private var showsPage = false
    override val returns = pending.receiveAsFlow()

    /** Call it from `onCreate`; the browser keeps only a weak reference. */
    fun attach(activity: Activity) {
        this.activity = WeakReference(activity)
    }

    override fun open(url: String): Boolean {
        val host = activity.get()?.takeUnless { it.isFinishing } ?: return false
        showsPage =
            try {
                host.startActivity(pageIntent(url))
                true
            } catch (expected: ActivityNotFoundException) {
                false
            }
        return showsPage
    }

    /** Takes the redirect that [intent] brings, and returns whether it was one. */
    fun take(intent: Intent): Boolean {
        val uri = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW && it.scheme == BuildConfig.APPLICATION_ID }
        if (uri != null && !intent.fromHistory) pending.trySend(BrowserReturn.Redirected(uri.toString()))
        return uri != null
    }

    /** Call it from `onResume`: with a page shown before, the user has just left it. */
    fun resumed() {
        if (showsPage) pending.trySend(BrowserReturn.Resumed)
        showsPage = false
    }
}

/** Any browser opens this; the extra, empty as it is, asks one with custom tabs for a tab over Mail. */
private fun pageIntent(url: String): Intent =
    Intent(Intent.ACTION_VIEW, url.toUri())
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .putExtras(Bundle().apply { putBinder(CUSTOM_TABS_SESSION, null) })

private const val CUSTOM_TABS_SESSION = "android.support.customtabs.extra.SESSION"
