package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.relay.domain.TunnelFailure
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TunnelOpenerTest {
    private val endpoint = RelayEndpoint("relay.example", auth = RelayAuth.PrivacyPass)
    private val target = ConnectTarget("images.example", 443)

    private suspend fun open(
        connector: RelayConnector,
        credentials: CountingCredentials = CountingCredentials(),
        relay: RelayEndpoint = endpoint,
    ) = TunnelOpener(connector, credentials, answerTimeoutMillis = 1_000, openTimeoutMillis = 5_000).open(relay, target)

    private fun answer(status: Int) = "HTTP/1.1 $status Status\r\nContent-Length: 0\r\n\r\n"

    @Test
    fun sendsOnlyHostAndProxyAuthorization() =
        runTest {
            val connector = ScriptedConnector(answer(200))
            val attempt = open(connector)

            assertIs<TunnelAttempt.Opened>(attempt)
            val connection = connector.opened.single()
            assertEquals(
                "CONNECT images.example:443 HTTP/1.1\r\nHost: images.example:443\r\n" +
                    "Proxy-Authorization: PrivateToken token=\"t1\"\r\n\r\n",
                connection.written,
            )
            assertEquals(false, connection.closed)
        }

    @Test
    fun retriesOnceWithANewCredentialAfter407() =
        runTest {
            val credentials = CountingCredentials()
            val connector = ScriptedConnector(answer(407), answer(200))
            val attempt = open(connector, credentials)

            assertIs<TunnelAttempt.Opened>(attempt)
            assertEquals(listOf("PrivateToken token=\"t1\""), credentials.rejected)
            assertTrue("token=\"t2\"" in connector.opened[1].written)
            assertTrue(connector.opened[0].closed)
        }

    @Test
    fun twoRejectionsAreUnauthorized() =
        runTest {
            val credentials = CountingCredentials()
            val connector = ScriptedConnector(answer(407), answer(407), answer(200))
            val attempt = open(connector, credentials)

            assertEquals(TunnelFailure.Unauthorized, assertIs<TunnelAttempt.Failed>(attempt).failure)
            assertEquals(2, credentials.rejected.size)
            assertEquals(2, connector.opened.size)
            assertTrue(connector.opened.all { it.closed })
        }

    @Test
    fun noCredentialIsUnauthorizedAndAnUnreachableRelaySpendsNone() =
        runTest {
            val empty = open(ScriptedConnector(answer(200)), CountingCredentials(available = 0))
            assertEquals(TunnelFailure.Unauthorized, assertIs<TunnelAttempt.Failed>(empty).failure)

            val credentials = CountingCredentials()
            val unreachable = open(ScriptedConnector(), credentials)
            assertEquals(TunnelFailure.Unreachable, assertIs<TunnelAttempt.Failed>(unreachable).failure)
            assertEquals(0, credentials.handedOut)
        }

    @Test
    fun aRelayWithoutAuthenticationGetsNoHeaderAndNoRetry() =
        runTest {
            val open = RelayEndpoint("relay.example", auth = RelayAuth.None)
            val connector = ScriptedConnector(answer(407), answer(200))
            val credentials = CountingCredentials()
            val attempt = open(connector, credentials, relay = open)

            assertEquals(TunnelFailure.Unauthorized, assertIs<TunnelAttempt.Failed>(attempt).failure)
            assertEquals(
                "CONNECT images.example:443 HTTP/1.1\r\nHost: images.example:443\r\n\r\n",
                connector.opened.single().written,
            )
            assertEquals(0, credentials.handedOut)
        }

    @Test
    fun aRelayWithoutAuthenticationOpensWithoutAskingForACredential() =
        runTest {
            val open = RelayEndpoint("relay.example", auth = RelayAuth.None)
            val connector = ScriptedConnector(answer(200))
            val credentials = CountingCredentials(available = 0)
            val attempt = open(connector, credentials, relay = open)

            assertIs<TunnelAttempt.Opened>(attempt)
            assertEquals(
                "CONNECT images.example:443 HTTP/1.1\r\nHost: images.example:443\r\n\r\n",
                connector.opened.single().written,
            )
            assertEquals(0, credentials.handedOut)
        }

    @Test
    fun aRejectedStaticTokenIsNotTriedAgain() =
        runTest {
            val static = RelayEndpoint("relay.example", auth = RelayAuth.Static("secret"))
            val connector = ScriptedConnector(answer(407), answer(200))
            val credentials = CountingCredentials()
            val attempt = open(connector, credentials, relay = static)

            assertEquals(TunnelFailure.Unauthorized, assertIs<TunnelAttempt.Failed>(attempt).failure)
            assertEquals(1, connector.opened.size)
            assertEquals(1, credentials.rejected.size)
        }

    @Test
    fun anEmptyCredentialIsStillSent() =
        runTest {
            val connector = ScriptedConnector(answer(200))
            val credentials = FixedCredentials("")
            val attempt =
                TunnelOpener(
                    connector,
                    credentials,
                    answerTimeoutMillis = 1_000,
                    openTimeoutMillis = 5_000,
                ).open(endpoint, target)

            assertIs<TunnelAttempt.Opened>(attempt)
            assertTrue("Proxy-Authorization: \r\n" in connector.opened.single().written)
        }

    @Test
    fun aRelayThatNeverAnswersIsUnreachableWithinTheDeadline() =
        runTest {
            val connector = RelayConnector { SilentConnection() }
            val attempt =
                TunnelOpener(
                    connector,
                    CountingCredentials(),
                    answerTimeoutMillis = 60_000,
                    openTimeoutMillis = 1_000,
                ).open(endpoint, target)

            assertEquals(TunnelFailure.Unreachable, assertIs<TunnelAttempt.Failed>(attempt).failure)
        }

    @Test
    fun refusalsMapToTunnelFailures() =
        runTest {
            mapOf(
                403 to TunnelFailure.Forbidden,
                429 to TunnelFailure.Busy,
                503 to TunnelFailure.Busy,
                502 to TunnelFailure.Upstream,
                504 to TunnelFailure.Upstream,
                400 to TunnelFailure.Unreachable,
                301 to TunnelFailure.Unreachable,
            ).forEach { (status, failure) ->
                val connector = ScriptedConnector(answer(status))
                val attempt = open(connector)
                assertEquals(failure, assertIs<TunnelAttempt.Failed>(attempt).failure, "status $status")
                assertTrue(connector.opened.single().closed)
            }
        }

    @Test
    fun aBrokenAnswerIsUnreachable() =
        runTest {
            listOf("", "HTTP/1.1 200 OK\r\n", "SSH-2.0-OpenSSH\r\n\r\n").forEach { broken ->
                val attempt = open(ScriptedConnector(broken))
                assertEquals(TunnelFailure.Unreachable, assertIs<TunnelAttempt.Failed>(attempt).failure)
            }
        }

    @Test
    fun parsesConnectTargets() {
        assertEquals(ConnectTarget("images.example", 443), connectTarget("CONNECT Images.Example:443 HTTP/1.1"))
        assertEquals("[2001:db8::1]:443", connectTarget("CONNECT [2001:db8::1]:443 HTTP/1.1")?.authority)
        assertEquals(ConnectTarget("192.0.2.1", 8443), connectTarget("CONNECT 192.0.2.1:8443 HTTP/1.1"))
        listOf(
            "GET / HTTP/1.1",
            "CONNECT images.example HTTP/1.1",
            "CONNECT images.example:443 HTTP/1.0",
            "CONNECT images.example:443  HTTP/1.1",
            "CONNECT images.example:0 HTTP/1.1",
            "CONNECT images.example:70000 HTTP/1.1",
            "CONNECT images.example:44x HTTP/1.1",
            "CONNECT -bad.example:443 HTTP/1.1",
            "CONNECT bad..example:443 HTTP/1.1",
            "CONNECT bad/example:443 HTTP/1.1",
            "CONNECT bäd.example:443 HTTP/1.1",
            "CONNECT [zz::1]:443 HTTP/1.1",
            "CONNECT :443 HTTP/1.1",
        ).forEach { assertNull(connectTarget(it), it) }
    }

    @Test
    fun comparesSecretsWhole() {
        assertTrue(sameSecret(listOf("Basic abc"), "Basic abc"))
        assertEquals(false, sameSecret(listOf("Basic abd"), "Basic abc"))
        assertEquals(false, sameSecret(listOf("Basic ab"), "Basic abc"))
        assertEquals(false, sameSecret(emptyList(), "Basic abc"))
        assertEquals(false, sameSecret(listOf("Basic abc", "Basic abc"), "Basic abc"))
    }

    @Test
    fun anySuccessfulStatusOpensTheTunnel() =
        runTest {
            assertIs<TunnelAttempt.Opened>(open(ScriptedConnector("HTTP/1.1 204 No Content\r\n\r\n")))
        }

    @Test
    fun anInterimAnswerIsSkipped() =
        runTest {
            val connector = ScriptedConnector("HTTP/1.1 103 Early Hints\r\n\r\n" + answer(200))
            assertIs<TunnelAttempt.Opened>(open(connector))
        }

    @Test
    fun endlessInterimAnswersAreUnreachable() =
        runTest {
            val attempt = open(ScriptedConnector("HTTP/1.1 100 Continue\r\n\r\n".repeat(1_000) + answer(200)))
            assertEquals(TunnelFailure.Unreachable, assertIs<TunnelAttempt.Failed>(attempt).failure)
        }
}
