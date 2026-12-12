package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.DevicePrivacy
import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.remoteimages.domain.MessageImageFetcher
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.feature.notifications.domain.InstantPush
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import kotlin.time.Instant

/**
 * What the platform the app runs on offers [MailServices]: how [nightly] builds install, and which
 * screen and keyboard protections, [devicePrivacy], it can apply. [wakeOutbox] runs
 * [MailServices.resumeOutbox] at a time, even with the app closed, where the platform can.
 * [instantPush] delivers pushes through the selected service; null where the platform has none.
 * [categoriesOn] reads whether the user has Inbox categories on, from the settings the process
 * keeps, so lists sort before any screen shows; see docs/categories.md. [alerts] are the device's
 * new-mail alerts, which go with their account; null where the platform posts none. [network] is
 * what the device says its connection costs, which holds downloads ahead of need back.
 * [readBehavior] reads the saved Read settings, whose image route and remote images rule decide
 * the relay route's background fetches. [imageFetcher] fetches images through the relay; null
 * leaves the relay route unavailable, never direct. [wakeImages] runs the relay route's
 * background fetches at a time, or stops them with null; without it they run from a timer while
 * the process lives. [refillRelayTokens] tops up the relay's Privacy Pass tokens when few are left,
 * before a background run fetches.
 */
class MailPlatform(
    internal val nightly: NightlyUpdates = NightlyUpdates(),
    internal val devicePrivacy: DevicePrivacy = DevicePrivacy(),
    internal val wakeOutbox: (Instant) -> Unit = {},
    internal val instantPush: InstantPush? = null,
    internal val categoriesOn: () -> Boolean = { false },
    internal val alerts: MailAlerts? = null,
    internal val network: NetworkCost = NetworkCost.Free,
    internal val readBehavior: () -> ReadBehavior = { ReadBehavior() },
    internal val imageFetcher: MessageImageFetcher? = null,
    internal val wakeImages: ((Instant?) -> Unit)? = null,
    internal val refillRelayTokens: suspend () -> Unit = {},
)
