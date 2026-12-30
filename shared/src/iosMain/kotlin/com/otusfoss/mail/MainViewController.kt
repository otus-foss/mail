package com.otusfoss.mail

import androidx.compose.ui.window.ComposeUIViewController
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.deviceStrain
import com.otusfoss.core.settings.presentation.AnimationSettingsState
import com.otusfoss.core.settings.presentation.DateFormatSettingsState
import com.otusfoss.core.settings.presentation.FontSettingsState
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.app.trimCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch

fun mainViewController(push: IosPushRuntime? = null) =
    DateFormatSettingsState(dateFormatChoice()).let { dateFormatState ->
        val services = push?.services ?: iosMailServices(null)
        push?.resume()
        // Cache upkeep and watching the device's strain outlive the screen; they end with the process.
        CoroutineScope(Dispatchers.IO).run {
            launch { services.trimCache() }
            launch { CpuScheduler.shared.easedWhile(deviceStrain()) }
        }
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
