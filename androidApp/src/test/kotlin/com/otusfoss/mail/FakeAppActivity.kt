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
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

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

/**
 * Launches the app like [launchApp], in an activity that handles the configuration changes
 * `MainActivity` declares, so [ActivityController.configurationChange] treats it as Android treats Mail.
 */
internal fun launchTurnableApp(services: MailServices): ActivityController<FakeAppActivity> {
    val context = ApplicationProvider.getApplicationContext<Application>()
    val packages = context.packageManager
    val name = ComponentName(context, FakeAppActivity::class.java)
    shadowOf(packages).addActivityIfNotPresent(name)
    val handled = packages.getActivityInfo(ComponentName(context, MainActivity::class.java), 0).configChanges
    shadowOf(packages).addOrUpdateActivity(packages.getActivityInfo(name, 0).apply { configChanges = handled })
    FakeAppActivity.content = { App(services = services, behaviorState = MailBehaviorState()) }
    return Robolectric.buildActivity(FakeAppActivity::class.java).setup()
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
