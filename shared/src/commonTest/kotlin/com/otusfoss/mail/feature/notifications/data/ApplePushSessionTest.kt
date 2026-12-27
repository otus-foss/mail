package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.feature.notifications.domain.PushDeliveryStatus
import com.otusfoss.mail.testing.adaLogins
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApplePushSessionTest {
    private fun savedRoute() =
        Json.encodeToString(
            mapOf(
                "ada" to AppleRegistration(ApplePushRoute("r".repeat(43), "secret"), "key-id", "{}", "old-token"),
            ),
        )

    @Test
    fun lockedLoginStorageDoesNotRevokeAnyRoute() =
        runTest {
            val host = TestApplePlatform()
            val original = savedRoute()
            host.saved["routes"] = original
            host.saved["enabled"] = "true"
            val http = HttpClient(MockEngine { error("No bridge request while account storage is locked") })
            val session = ApplePushSession(host, "https://push.example", http) { MailServices(lockedLogins()) }
            assertFalse(session.syncSafely())
            assertEquals(original, host.saved["routes"])
            assertFalse(host.removed)
            http.close()
        }

    @Test
    fun failedRevocationKeepsTheCapabilityForRetry() =
        runTest {
            val host = TestApplePlatform()
            val original = savedRoute()
            host.saved["routes"] = original
            host.saved["enabled"] = "false"
            val http = HttpClient(MockEngine { respond("", HttpStatusCode.ServiceUnavailable) })
            val session = ApplePushSession(host, "https://push.example", http) { MailServices() }
            assertFalse(session.syncSafely())
            assertEquals(original, host.saved["routes"])
            assertFalse(host.removed)
            http.close()
        }

    @Test
    fun aSettledDeviceSendsTheBridgeNothingUntilTheLoginsChange() =
        runTest {
            val host = TestApplePlatform()
            host.saved["enabled"] = "true"
            val paths = mutableListOf<String>()
            val http = fakeBridge(paths)
            val logins = adaLogins()
            val jmap = fakePushServer()
            val session =
                ApplePushSession(host, "https://push.example", http) { MailServices(logins, createClient = { jmap }) }
            assertTrue(session.syncSafely())
            assertEquals(PushDeliveryStatus.Connecting, session.results["ada"], "The bridge's push is not back yet")
            assertTrue(session.confirm(FAKE_ROUTE, "pushed-secret"))
            assertEquals(PushDeliveryStatus.Active, session.results["ada"])
            val settled = paths.size
            // An hour in the foreground, checked every 15 seconds.
            repeat(FOREGROUND_CHECKS) { assertTrue(session.checkSafely()) }
            assertEquals(emptyList<String>(), paths.drop(settled))
            logins.remove("ada")
            session.checkSafely()
            assertTrue("DELETE /v1/routes/$FAKE_ROUTE" in paths.drop(settled), "A removed login is revoked")
            http.close()
        }

    @Test
    fun anUnreadablePushIsAcknowledgedAndTheRouteStillRenewed() =
        runTest {
            val host = TestApplePlatform()
            host.saved["enabled"] = "true"
            host.decrypted = "x"
            val paths = mutableListOf<String>()
            val http = fakeBridge(paths, verifies = false)
            val jmap = fakePushServer()
            val session =
                ApplePushSession(host, "https://push.example", http) {
                    MailServices(adaLogins(), createClient = { jmap })
                }
            assertTrue(session.syncSafely())
            assertTrue(paths.any { it.startsWith("DELETE ") && "/messages/" in it }, "The push is acknowledged")
            assertTrue("PATCH /v1/routes/$FAKE_ROUTE" in paths, "The route is renewed")
            http.close()
        }

    @Test
    fun oneLoginsBridgeFailureStillRenewsTheOtherLogins() =
        runTest {
            val host = TestApplePlatform()
            host.saved["enabled"] = "true"
            val paths = mutableListOf<String>()
            val http = busyFirstBridge(paths)
            val jmap = fakePushServer()
            val session =
                ApplePushSession(host, "https://push.example", http) {
                    MailServices(adaAndBobLogins(), createClient = { jmap })
                }
            assertTrue(session.syncSafely())
            assertEquals(PushDeliveryStatus.Unavailable, session.results["ada"])
            assertTrue("PATCH /v1/routes/$SECOND_ROUTE" in paths, "Bob's route is renewed")
            http.close()
        }

    @Test
    fun onlyARouteThisDeviceRegisteredIsConfirmed() =
        runTest {
            val host = TestApplePlatform()
            host.saved["routes"] = savedRoute()
            val http = HttpClient(MockEngine { error("A stranger's route must not be answered") })
            val session = ApplePushSession(host, "https://push.example", http) { MailServices() }
            assertTrue(session.confirm("s".repeat(43), "pushed-secret"))
            http.close()
        }

    @Test
    fun aRouteWhosePushNeverCameIsRegisteredAgainOnScreenOnly() =
        runTest {
            val host = TestApplePlatform()
            host.saved["enabled"] = "true"
            val paths = mutableListOf<String>()
            val http = fakeBridge(paths)
            val jmap = fakePushServer()
            val session =
                ApplePushSession(host, "https://push.example", http) {
                    MailServices(adaLogins(), createClient = { jmap })
                }
            val registration = "POST /v1/routes"
            assertTrue(session.syncSafely())
            assertTrue(session.checkSafely())
            assertEquals(1, paths.count { it == registration }, "Waiting polls without registering again")
            assertTrue(session.syncSafely(replaceUnconfirmed = true))
            assertEquals(2, paths.count { it == registration })
            assertTrue("DELETE /v1/routes/$FAKE_ROUTE" in paths, "The old pending route is given up")
            session.confirm(FAKE_ROUTE, "pushed-secret")
            session.syncSafely(replaceUnconfirmed = true)
            assertEquals(2, paths.count { it == registration }, "A confirmed route stays")
            http.close()
        }

    private companion object {
        const val FOREGROUND_CHECKS = 240
    }
}
