package com.otusfoss.mail.app

import com.otusfoss.mail.core.relay.data.RelayHttp
import com.otusfoss.mail.core.relay.data.RelayRequest
import com.otusfoss.mail.core.relay.data.RelayResponse
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.RelayToken
import com.otusfoss.mail.core.relay.domain.RelayTokenStore
import com.otusfoss.mail.core.remoteimages.data.FakeRelayTransport
import com.otusfoss.mail.core.remoteimages.domain.FetchFailure
import com.otusfoss.mail.core.remoteimages.domain.FetchProgress
import com.otusfoss.mail.core.remoteimages.domain.ImageFetch
import com.otusfoss.mail.core.remoteimages.domain.MAX_MESSAGE_IMAGE_BYTES
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What `ImageRelay` builds and reads for each image route, before anything reaches a relay. */
class ImageRelayTest {
    private val token = CountingTokens()
    private var route: ImageRoute = ImageRoute.Direct
    private var httpBuilt = 0
    private var transportsBuilt = 0
    private val transport = FakeRelayTransport { respond("", HttpStatusCode.NotFound) }

    private fun TestScope.relay() =
        ImageRelay(
            settings = { ReadBehavior(imageRoute = route) },
            ownRelayToken = token,
            tokenRecords = null,
            scope = backgroundScope,
            io = coroutineContext,
            http = {
                httpBuilt++
                NoIssuance
            },
            transport = { _ ->
                transportsBuilt++
                transport
            },
        )

    private suspend fun ImageRelay.fetch(): Map<String, ImageFetch> =
        fetchAll("ada", listOf(URL), MAX_MESSAGE_IMAGE_BYTES, FetchProgress.None)

    @Test
    fun theDirectRouteReadsAndBuildsNothing() =
        runTest {
            val relay = relay()

            val results = relay.fetch()
            relay.refillTokens()

            assertEquals(mapOf(URL to ImageFetch.Failed(FetchFailure.RelayUnavailable)), results)
            assertEquals(listOf(0, 0, 0), listOf(token.reads, httpBuilt, transportsBuilt))
            assertEquals(emptyList(), transport.logins)
        }

    @Test
    fun theOtusRelayNeverReadsTheOwnRelaysToken() =
        runTest {
            route = ImageRoute.OtusRelay
            val relay = relay()

            relay.fetch()
            relay.fetch()

            assertEquals(listOf(0, 1), listOf(token.reads, transportsBuilt))
            assertEquals(listOf("ada", "ada"), transport.logins)
        }

    @Test
    fun anOwnRelayReadsItsTokenOncePerFetchAndBuildsNoTokenPool() =
        runTest {
            route = ImageRoute.OwnRelay("https://relay.example.org")
            val relay = relay()

            relay.fetch()
            relay.refillTokens()

            assertEquals(listOf(1, 0, 1), listOf(token.reads, httpBuilt, transportsBuilt))
        }

    /** A relay HTTP client this test must never use. */
    private object NoIssuance : RelayHttp {
        override suspend fun exchange(
            endpoint: RelayEndpoint,
            request: RelayRequest,
            maxResponseBytes: Int,
        ): RelayResponse = error("no issuance in this test")
    }

    /** Counts each read of the own relay's token. */
    private class CountingTokens : RelayTokenStore {
        var reads = 0

        override fun read(origin: String): RelayToken {
            reads++
            return RelayToken("own-relay-token", origin)
        }

        override fun write(token: RelayToken): Boolean = true

        override fun clear(): Boolean = true
    }

    private companion object {
        const val URL = "https://img.example.com/a.png"
    }
}
