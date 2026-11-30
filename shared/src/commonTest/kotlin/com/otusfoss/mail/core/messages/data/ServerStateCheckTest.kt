package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ServerStateCheckTest {
    private var emailState = "e1"
    private var mailboxState = "b1"
    private var fails = false

    private val check =
        ServerStateCheck(
            JmapConnections(
                JmapClient(stalwartLike(api = { reply() })),
                InMemoryLoginStore().apply { save(ADA_LOGIN, "secret") },
            ),
        )

    @Test
    fun reportsAChangeOnlyWhenAStateMovedSinceTheLastCheck() =
        runTest {
            assertEquals(false, check.changed(), "The first check only records the states")
            assertEquals(false, check.changed())
            emailState = "e2"
            assertEquals(true, check.changed())
            assertEquals(false, check.changed())
            mailboxState = "b2"
            assertEquals(true, check.changed())
        }

    @Test
    fun aFailedCheckKeepsTheLastStates() =
        runTest {
            check.changed()
            fails = true
            emailState = "e2"
            assertEquals(false, check.changed())
            fails = false
            assertEquals(true, check.changed(), "The next check still sees the change")
        }

    private fun reply(): String =
        if (fails) {
            """{"methodResponses": [["error", {"type": "serverUnavailable"}, "c0"],
               ["error", {"type": "serverUnavailable"}, "c1"]]}"""
        } else {
            """{"methodResponses": [["Email/get", {"state": "$emailState", "list": []}, "c0"],
               ["Mailbox/get", {"state": "$mailboxState", "list": []}, "c1"]]}"""
        }
}
