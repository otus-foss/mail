package com.otusfoss.mail.feature.mailsettings.presentation

import com.otusfoss.mail.core.relay.domain.RelayHealth
import com.otusfoss.mail.core.relay.domain.RelayHealthResult
import com.otusfoss.mail.core.relay.domain.RelayTokenStore
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.MailBehaviorStore
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent

internal const val RELAY = "https://relay.example.org"

/** An [ImageRouteState] over settings that start as [read], with every save kept in [saved]. */
internal class RouteScene(
    scope: TestScope,
    tokens: RelayTokenStore,
    read: ReadBehavior,
    health: RelayHealth,
) {
    val saved = mutableListOf<MailBehavior>()
    private val store =
        object : MailBehaviorStore {
            override fun read() = MailBehavior(read = read)

            override fun write(behavior: MailBehavior) {
                saved += behavior
            }
        }
    val behavior = MailBehaviorState(store)

    // The token store runs on the test's clock, so runCurrent finishes what a tap started.
    val state =
        ImageRouteState(behavior, tokens, health, scope.backgroundScope, StandardTestDispatcher(scope.testScheduler))
    private val scheduler = scope.testScheduler

    val route: ImageRoute get() = behavior.behavior.read.imageRoute

    /** Picks My own relay (Selfhosted), types [address] and [token], and taps Done. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun saveRelay(
        address: String,
        token: String = "",
    ) {
        state.choose(ImageRouteChoice.OwnRelay)
        state.form?.editAddress(address)
        state.form?.editToken(token)
        state.saveForm()
        scheduler.runCurrent()
    }
}

internal fun TestScope.routeScene(
    tokens: RelayTokenStore,
    read: ReadBehavior = ReadBehavior(),
    health: RelayHealth = RelayHealth { RelayHealthResult.Reachable },
) = RouteScene(this, tokens, read, health)
