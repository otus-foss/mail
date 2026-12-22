package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.feature.notifications.domain.AlertFacts
import com.otusfoss.mail.feature.notifications.domain.AlertLevel
import com.otusfoss.mail.feature.notifications.domain.AlertRules
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A mail to many people still names every one of them to what decides about its alert. */
class AlertRecipientsTest {
    @Test
    fun anAddressNamedBeforeACrowdStillHidesTheAlertAndReachesThePhoneRules() =
        runTest {
            val named = listOf("ada@example.org") + List(500) { "person$it@example.org" }
            val to = named.joinToString { """{"email": "$it"}""" }
            val ruled = mutableListOf<AlertFacts>()
            val rules =
                AlertRules { facts ->
                    ruled += facts
                    AlertLevel.Normal
                }
            val connections =
                adaConnections { body ->
                    if ("Email/changes" in body) {
                        """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                           "hasMoreChanges": false, "created": ["m1"]}, "c0"]]}"""
                    } else {
                        val email = emailJson("m1", "i", "{}").replace("{\"id\"", """{"to": [$to], "id"""")
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                           ["Email/get", {"state": "e2", "list": [$email]}, "c1"]]}"""
                    }
                }
            val alerts = Alerts()
            val states = States(mapOf("ada" to "e1"))

            JmapNewMailChecker(connections, Mailboxes(InMemoryMailCache()), states.typed, rules).check(alerts)

            val mail = alerts.shown.single()
            val hiding =
                PreviewChoices().withAddress(mail.loginId, "ada@example.org", NotificationPreviews.Hidden)
            assertEquals(
                NotificationPreviews.Hidden,
                hiding.forMail(mail.loginId, mail.recipients, mail.recipientsPartial),
            )
            assertEquals(named, mail.recipients)
            assertEquals(named, ruled.single().to)
        }
}
