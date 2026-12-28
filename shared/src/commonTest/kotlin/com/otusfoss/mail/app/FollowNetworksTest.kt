package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.testing.adaLogins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each new network reaches the client, which replaces the connections that may be dead. */
@OptIn(ExperimentalCoroutinesApi::class)
class FollowNetworksTest {
    @Test
    fun anotherNetworkReachesTheClient() =
        runTest {
            val networks = MutableStateFlow(1)
            var asked = 0
            val services =
                MailServices(
                    adaLogins(),
                    host = MailPlatform(networkReturns = networks),
                    main = Dispatchers.Unconfined,
                    createClient = {
                        asked++
                        JmapClient()
                    },
                )
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { services.followNetworks() }
            assertEquals(0, asked, "The network at launch is not another one")

            networks.value = 2

            assertEquals(1, asked)
        }
}
