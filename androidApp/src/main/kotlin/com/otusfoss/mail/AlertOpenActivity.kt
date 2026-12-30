package com.otusfoss.mail

import android.app.Activity
import android.os.Bundle
import kotlinx.coroutines.launch

/**
 * Opens Mail on the message of a tapped alert, or on a reply from the alert's Reply button, and
 * then brings Mail to the front. It is not exported, so only Mail's own alerts reach it: other apps
 * can send intents to the exported [MainActivity], and must not open messages or clear alerts.
 */
class AlertOpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OtusMailApplication
        app.services.requests.takeAlert(intent)
        // Android leaves an alert showing after a button that opens an app. The clear waits while
        // alerts post, so it runs off the main thread, in a scope that outlives this activity.
        intent.repliedAlert()?.let { replied ->
            app.processScope.launch { MailNotifications(app).clear(listOf(replied)) }
        }
        startActivity(mailInPlace())
        finish()
    }
}
