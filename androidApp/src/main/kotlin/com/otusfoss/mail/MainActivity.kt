package com.otusfoss.mail

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.otusfoss.core.designsystem.theme.colors.systemTheme
import com.otusfoss.core.settings.presentation.AnimationSettingsState
import com.otusfoss.core.settings.presentation.AppIconSettingsState
import com.otusfoss.core.settings.presentation.DateFormatSettingsState
import com.otusfoss.core.settings.presentation.FontSettingsState
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.IncognitoKeyboard
import com.otusfoss.mail.app.LocalAllowNotifications
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.feature.updates.domain.InstalledBuild
import com.otusfoss.mail.feature.updates.domain.ReleaseChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private lateinit var themeState: ThemeSettingsState
    private lateinit var appIconState: AppIconSettingsState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dateFormatState = DateFormatSettingsState(dateFormatChoice())
        val app = application as OtusMailApplication
        app.photoPicker.attach(this)
        app.attachmentFiles.attach(this)
        app.fileExport.attach(this)
        app.printer.attach(this)
        app.signInBrowser.attach(this)
        val services = app.services
        if (savedInstanceState == null) {
            askForNotifications(services)
            // A recreated activity gets its first intent again, which it has already handled.
            take(intent)
        }
        val behaviorState = app.behavior
        // A change of wallpaper or of light and dark mode recreates the activity, which reads them again.
        themeState = ThemeSettingsState(themeChoice(), systemTheme())
        appIconState = AppIconSettingsState(appIconChoice())
        // Until Compose draws, the window shows the theme's color behind the launch animation.
        window.setBackgroundDrawable(
            themeState.palette.bgDark
                .toArgb()
                .toDrawable(),
        )
        val settings =
            SharedSettings(
                dateFormatState,
                themeState,
                AnimationSettingsState(animationChoice()),
                FontSettingsState(fontChoice()),
                appIconState,
            )
        val build =
            InstalledBuild(
                ReleaseChannel.valueOf(BuildConfig.CHANNEL),
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
                BuildConfig.COMMIT,
            )
        setContent {
            // System bar icons stay readable on the theme's page color.
            val light = themeState.palette.isLight
            // A turn resets the icons to the phone's light or dark mode, so set them again after one.
            key(LocalConfiguration.current) {
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
            }
            val secure = behaviorState.behavior.privacy.screenSecurity
            SideEffect { keepScreenPrivate(secure) }
            IncognitoKeyboard(behaviorState.behavior.privacy.incognitoKeyboard) {
                CompositionLocalProvider(LocalAllowNotifications provides notificationRequest()) {
                    App(settings, services, behaviorState, build)
                }
            }
        }
    }

    /** Keeps the window out of screenshots, screen recordings, casting, and the recent apps preview while [on]. */
    private fun keepScreenPrivate(on: Boolean) {
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!on)
    }

    /** A `mailto:` link, a tapped alert, or a sign-in's redirect while Mail runs comes here. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    /**
     * Hands [intent]'s `mailto:` draft or its sign-in's redirect to Mail; a tapped alert's message
     * comes through [AlertOpenActivity]. The activity does not keep a redirect, which holds a code.
     */
    private fun take(intent: Intent) {
        val app = application as OtusMailApplication
        val isRedirect = app.signInBrowser.take(intent)
        setIntent(if (isRedirect) Intent(Intent.ACTION_MAIN) else intent)
        if (!isRedirect) app.services.requests.take(intent)
    }

    override fun onResume() {
        super.onResume()
        (application as OtusMailApplication).signInBrowser.resumed()
    }

    override fun onStart() {
        super.onStart()
        (application as OtusMailApplication).services.visibility.show()
    }

    // Switching the launcher icon can close the app on some launchers, so it waits until Mail is hidden.
    override fun onStop() {
        super.onStop()
        (application as OtusMailApplication).services.visibility.hide()
        showLauncherIcon(appIconState.style, themeState.choice.accent)
    }

    /** Asks for permission to show alerts, for the first run; null where Android grants it without asking. */
    private fun notificationRequest(): (() -> Unit)? {
        val needed =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        return if (needed) ({ notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) else null
    }

    /** Asks once per launch, and only when there is mail to notify about. */
    private fun askForNotifications(services: MailServices) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        lifecycleScope.launch {
            if (withContext(Dispatchers.IO) { services.logins().isNotEmpty() }) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
