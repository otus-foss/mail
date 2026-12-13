package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** An account removed while a new-mail check runs gets no alert, and its state stays forgotten. */
class NewMailAccountRemovalTest {
    @Test
    fun anAccountRemovedDuringTheCheckGetsNoAlert() =
        runTest {
            val store = adaLogins()
            val states = States(mapOf("ada" to "e1"))
            val alerts = Alerts()
            val connections =
                adaConnections(store = store) { body ->
                    if ("Email/changes" in body) {
                        """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                           "hasMoreChanges": false, "created": ["m1"]}, "c0"]]}"""
                    } else {
                        // The user removes the account while the server answers the last request.
                        store.remove(ADA_LOGIN.id)
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                           ["Email/get", {"state": "e2", "list": [{"id": "m1", "mailboxIds": {"i": true},
                             "keywords": {}, "from": [{"email": "grace@example.org"}], "subject": "Hello",
                             "preview": "Preview", "receivedAt": "2026-10-14T08:00:00Z"}]}, "c1"]]}"""
                    }
                }
            newMailChecker(connections, states).check(alerts)
            assertEquals(emptyList(), alerts.shown)
            assertEquals(emptyMap(), states.saved)
        }
}
