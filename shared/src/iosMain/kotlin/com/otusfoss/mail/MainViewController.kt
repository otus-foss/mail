package com.otusfoss.mail

import androidx.compose.ui.window.ComposeUIViewController
import com.otusfoss.core.settings.presentation.AnimationSettingsState
import com.otusfoss.core.settings.presentation.DateFormatSettingsState
import com.otusfoss.core.settings.presentation.FontSettingsState
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.app.MailVisibility
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.app.trimCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification

fun mainViewController(push: IosPushRuntime? = null) =
    DateFormatSettingsState(dateFormatChoice()).let { dateFormatState ->
        val services = push?.services ?: iosMailServices(null)
        push?.resume()
        services.followAppVisibility()
        // Cache upkeep outlives the screen; it ends with the process.
        CoroutineScope(Dispatchers.IO).launch { services.trimCache() }
        val behaviorState = iosMailBehavior
        val settings =
            SharedSettings(
                dateFormatState,
                ThemeSettingsState(themeChoice()),
                AnimationSettingsState(animationChoice()),
                FontSettingsState(fontChoice()),
            )
        ComposeUIViewController { App(settings, services, behaviorState) }
    }

/**
 * Tells Mail when the app leaves the screen and comes back, as Android's activity does. Its one
 * scene makes each leaving pair with a coming back, which [MailVisibility] counts on.
 */
private fun MailServices.followAppVisibility() {
    val center = NSNotificationCenter.defaultCenter
    val queue = NSOperationQueue.mainQueue
    center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, queue) { visibility.hide() }
    center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, queue) { visibility.show() }
}
