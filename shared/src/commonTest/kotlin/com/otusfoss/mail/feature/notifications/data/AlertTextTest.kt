package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.testing.withinTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Alert text drops the hidden characters and line breaks a sender could use to fake another sender. */
class AlertTextTest {
    @Test
    fun hiddenCharactersAndLineBreaksAreRemoved() =
        runTest {
            val shown =
                checkMail(States(mapOf("ada" to "e1"))) { body ->
                    if ("Email/changes" in body) {
                        """{"methodResponses": [["Email/changes", {"oldState": "e1", "newState": "e2",
                           "hasMoreChanges": false, "created": ["m1"]}, "c0"]]}"""
                    } else {
                        val email =
                            emailJson("m1", "i", "{}", name = "Grace\\u202E Hopper")
                                .replace("Hello m1", "Hello\\r\\nFrom: Bank")
                                .replace("\"Preview\"", "\"Pre\\u2066view\"")
                        """{"methodResponses": [
                           ["Mailbox/get", {"state": "b1", "list": [{"id": "i", "role": "inbox"}]}, "c0"],
                           ["Email/get", {"state": "e2", "list": [$email]}, "c1"]]}"""
                    }
                }
            val mail = shown.single()
            assertEquals("Grace Hopper", mail.sender)
            assertEquals("Hello From: Bank", mail.subject)
            assertEquals("Preview", mail.preview)
        }

    @Test
    fun aSendersEndlessWordsAreCutBeforeAnythingReadsThem() {
        val endless = "Your code is 482913. " + "482 913 ".repeat(32_000)
        val arrived = Instant.parse("2026-10-14T08:00:00Z")
        val sent =
            NewMail(
                "ada",
                "m1",
                "G".repeat(250_000),
                endless,
                "x".repeat(999) + "\uD83D\uDE00".repeat(125_000),
                arrived,
            )

        val alert = withinTime(2.seconds, "250,000 characters") { sent.readForAlert(false, findDates = true, arrived) }

        assertEquals(listOf(1_000, 1_000, 999), listOf(alert.sender, alert.subject, alert.preview).map { it.length })
        assertEquals("482913", alert.code)
    }

    @Test
    fun aMailToThousandsCarriesItsLastAddressesWhichNameTheUser() {
        val crowd = List(10_000) { "person$it@example.org" }
        val tooLong = "a".repeat(300) + "@example.org"
        val arrived = Instant.parse("2026-10-14T08:00:00Z")
        val sent =
            NewMail("ada", "m1", "Grace", "Hi", "Hi", arrived, recipients = crowd + tooLong + "ada@example.org")

        val carried = sent.readForAlert(fromList = false, findDates = true, arrived).recipients

        assertEquals(500, carried.size)
        assertEquals(listOf("person9999@example.org", "ada@example.org"), carried.takeLast(2))
    }
}
