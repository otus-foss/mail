package com.otusfoss.mail

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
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
): ActivityScenario<FakeAppActivity> = launchContent { App(services = services, behaviorState = behavior) }

/** Launches [content] in an activity a test can recreate. */
internal fun launchContent(content: @Composable () -> Unit): ActivityScenario<FakeAppActivity> {
    val context = ApplicationProvider.getApplicationContext<Application>()
    shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, FakeAppActivity::class.java))
    FakeAppActivity.content = content
    return ActivityScenario.launch(FakeAppActivity::class.java)
}

/** Shows what [launchContent] was given. */
internal class FakeAppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { content() }
    }

    companion object {
        lateinit var content: @Composable () -> Unit
    }
}
