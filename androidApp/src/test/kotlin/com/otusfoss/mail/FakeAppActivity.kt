package com.otusfoss.mail

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.robolectric.Shadows.shadowOf

/**
 * Launches the app on [services] and [behavior], which outlive its activity as in `MainActivity`, so
 * a test can recreate it.
 */
internal fun launchApp(
    services: MailServices,
    behavior: MailBehaviorState = MailBehaviorState(),
): ActivityScenario<FakeAppActivity> {
    val context = ApplicationProvider.getApplicationContext<Application>()
    shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, FakeAppActivity::class.java))
    FakeAppActivity.services = services
    FakeAppActivity.behavior = behavior
    return ActivityScenario.launch(FakeAppActivity::class.java)
}

/** The app as [launchApp] shows it. */
internal class FakeAppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App(services = services, behaviorState = behavior) }
    }

    companion object {
        lateinit var services: MailServices
        lateinit var behavior: MailBehaviorState
    }
}
