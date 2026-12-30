package com.otusfoss.mail.app

import com.otusfoss.core.jmap.closeIdleConnections
import com.otusfoss.core.jmap.login.LoginOffers
import com.otusfoss.core.settings.data.GitHubContributors
import com.otusfoss.core.settings.domain.ContributorSource
import com.otusfoss.mail.core.dates.domain.PhoneCalendar
import com.otusfoss.mail.core.messages.domain.DevicePrivacy
import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.relay.data.InMemoryRelayTokenStore
import com.otusfoss.mail.core.relay.data.RelayHttpHealth
import com.otusfoss.mail.core.relay.data.platformRelayHttp
import com.otusfoss.mail.core.relay.domain.RelayHealth
import com.otusfoss.mail.core.relay.domain.RelayTokenStore
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.notifications.domain.InstantPush
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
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
 * the relay route's background fetches. [relayTokens] keeps the static token of the user's own
 * relay, protected like login passwords where the platform can; one for the process. [wakeImages]
 * runs the relay route's background fetches at a time, or stops them with null; without it they
 * run from a timer while the process lives. [relayHealth] answers Settings' Test connection; null
 * asks the relay itself, over a connection of its own. [wakeReminders] runs
 * [ReminderServices.check] at a time, even with the app closed, where the platform can. [calendar]
 * opens the phone's calendar app; null where the platform offers none. [savedBehavior] is the
 * settings the process keeps, which say how long each account's mail stays and drop a removed
 * account's choice. [signIn] lets accounts sign in with a provider in the device's browser; null
 * offers a server and a password only. [calendarLogins] are Calendar's logins, which the first run
 * offers to copy; null where apps can't ask each other, such as on iOS. [contributors] makes the
 * source of the people on the Contributors page, once that page opens. [networkReturns] counts up each
 * time the device gets a network, which ends a list's wait after a failed page and, through
 * [followNetworks], replaces the server connections; null where the platform does not tell.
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
    internal val relayTokens: RelayTokenStore = InMemoryRelayTokenStore(),
    internal val wakeImages: ((Instant?) -> Unit)? = null,
    relayHealth: RelayHealth? = null,
    internal val trackForwards: Boolean = false,
    internal val wakeReminders: (Instant) -> Unit = {},
    internal val calendar: PhoneCalendar? = null,
    internal val savedBehavior: () -> MailBehaviorState? = { null },
    internal val signIn: BrowserSignIn? = null,
    internal val calendarLogins: LoginOffers? = null,
    internal val networkReturns: StateFlow<Int>? = null,
    internal val contributors: () -> ContributorSource = { GitHubContributors() },
) {
    /** Answers Settings' Test connection; nothing of it is built before the first tap. */
    internal val relayHealth: RelayHealth by lazy { relayHealth ?: RelayHttpHealth(platformRelayHttp()) }

    /** Whether the saved settings show the user's own folders in the Inbox. */
    internal fun ownFolders(): Boolean =
        savedBehavior()
            ?.behavior
            ?.list
            ?.inbox
            ?.ownFolders == true
}

/** For the process's lifetime: after another network, kept connections may be dead. */
suspend fun MailServices.followNetworks() {
    // The first value is the count so far, not another network.
    host.networkReturns?.drop(1)?.collect { client.closeIdleConnections() }
}
