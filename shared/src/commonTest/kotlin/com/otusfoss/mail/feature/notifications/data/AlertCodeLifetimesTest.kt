package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val PLAIN = "text/plain"
private const val NAMES_NO_TIME = "Your code is 482913."
private const val TEN_MINUTES = "Your code is 482913.\\n\\nIt is valid for 10 minutes."
private const val NEW_MAIL =
    """{"methodResponses": [["Email/changes", {"oldState": "e0", "newState": "e1", "hasMoreChanges": false,
        "created": ["m1"]}, "c0"]]}"""

/** The end of a code in new mail's alert, from the preview or else from the mail's text. */
class AlertCodeLifetimesTest {
    private val server = FakeMailServer("""{"id": "i", "name": "Inbox", "role": "inbox"}""")

    /** A mail that arrived at 08:00:30, with [preview] and one [type] part saying [text]. */
    private fun arrives(
        preview: String = NAMES_NO_TIME,
        text: String? = TEN_MINUTES,
        type: String = PLAIN,
    ) = server.add(
        """{"id": "m1", "threadId": "t1", "mailboxIds": {"i": true}, "keywords": {},
            "from": [{"email": "bank@example.org"}], "subject": "Sign in", "preview": "$preview",
            "receivedAt": "2026-10-14T08:00:30Z",
            "textBody": [{"partId": "1", "type": "$type"}], "htmlBody": [{"partId": "1", "type": "$type"}],
            "bodyValues": {${text?.let { "\"1\": {\"value\": \"$it\"}" }.orEmpty()}}}""",
    )

    /** The one alert of a check that finds m1, against a server that answers its requests as [answers] does. */
    private suspend fun TestScope.alert(
        findDates: Boolean = true,
        now: Instant = Instant.parse("2026-10-14T08:01:00Z"),
        answers: suspend (String) -> String = { server.answer(it) },
    ): NewMail {
        val connections =
            adaConnections(dispatcher = StandardTestDispatcher(testScheduler)) {
                // The fake server reports no new mail as such, so this answer stands in for it.
                if ("Email/changes" in it) NEW_MAIL else answers(it)
            }
        val alerts = Alerts()
        newMailChecker(connections, States(mapOf("ada" to "e0")), findDates, now).check(alerts)
        return alerts.shown.single()
    }

    /** The requests that asked for the text of mail. */
    private fun textRequests() = server.calls("Email/get").filter { "fetchTextBodyValues" in it }

    private fun asksForText(body: String) = "fetchTextBodyValues" in body

    @Test
    fun theTextSaysHowLongTheCodeWorksWhenThePreviewDoesNot() =
        runTest {
            arrives()

            val alert = alert()

            // Valid through 08:10, the minute ten after its arrival at 08:00, and over once that ends.
            assertEquals(Instant.parse("2026-10-14T08:11:00Z"), alert.codeExpiresAt)
            assertEquals("482913", alert.code)
            val request = textRequests().single().toString()
            assertTrue("\"ids\":[\"m1\"]" in request, request)
            assertTrue("\"maxBodyValueBytes\":65536" in request, request)
        }

    @Test
    fun anHtmlOnlyMailIsReadFromItsHtml() =
        runTest {
            arrives(text = "<p>Your code is <b>482913</b>.</p><p>It expires in 10 minutes.</p>", type = "text/html")

            assertEquals(Instant.parse("2026-10-14T08:11:00Z"), alert().codeExpiresAt)
        }

    @Test
    fun anHtmlPartIsReadPastItsStyling() =
        runTest {
            val styling = "<style>${".a{color:red}".repeat(2_000)}</style>"
            arrives(text = "$styling<p>Your code is 482913. It expires in 10 minutes.</p>", type = "text/html")

            assertEquals(Instant.parse("2026-10-14T08:11:00Z"), alert().codeExpiresAt)
        }

    @Test
    fun aPlainPartIsReadNoFurtherThanItsFirst16Kilobytes() =
        runTest {
            val filler = "Hello. ".repeat(2_500)
            arrives(text = "Your code is 482913.\\n\\n$filler\\n\\nIt is valid for 10 minutes.")

            assertNull(alert().codeExpiresAt)
            assertEquals(1, textRequests().size)
        }

    @Test
    fun aCodeThatNamesNoEndIsOverForMailThatArrivedTwoDaysAgo() =
        runTest {
            arrives(text = NAMES_NO_TIME)

            val alert = alert(now = Instant.parse("2026-10-16T09:00:00Z"))

            assertEquals("482913", alert.code)
            assertEquals(Instant.parse("2026-10-15T08:00:30Z"), alert.codeExpiresAt)
        }

    @Test
    fun aLongerLifetimeInTheTextStandsForMailOverADayOld() =
        runTest {
            arrives(text = "Your code is 482913. It is valid for 48 hours.")

            val alert = alert(now = Instant.parse("2026-10-15T12:00:00Z"))

            assertEquals(Instant.parse("2026-10-16T08:01:00Z"), alert.codeExpiresAt)
        }

    @Test
    fun aPreviewThatSaysTheLifetimeNeedsNoText() =
        runTest {
            arrives(preview = "Your code is 482913. It is valid for 5 minutes.")

            assertEquals(Instant.parse("2026-10-14T08:06:00Z"), alert().codeExpiresAt)
            assertEquals(0, textRequests().size)
        }

    @Test
    fun mailWithoutACodeIsNotReadAgain() =
        runTest {
            arrives(preview = "See you at ten.", text = "See you at ten.")

            assertNull(alert().codeExpiresAt)
            assertEquals(0, textRequests().size)
        }

    @Test
    fun aTextThatSaysNoLifetimeOrNamesAnotherCodeGivesNoEnd() =
        runTest {
            arrives(text = "Your code is 111222. It is valid for 10 minutes.")

            assertNull(alert().codeExpiresAt)
        }

    @Test
    fun anEmptyTextAnswerGivesNoEnd() =
        runTest {
            arrives(text = null)

            assertNull(alert().codeExpiresAt)
            assertEquals(1, textRequests().size)
        }

    @Test
    fun aRefusedTextRequestPostsTheAlertWithoutAnEnd() =
        runTest {
            arrives()

            val alert =
                alert {
                    if (asksForText(it)) {
                        """{"methodResponses": [["error", {"type": "serverFail"}, "c0"]]}"""
                    } else {
                        server.answer(it)
                    }
                }

            assertEquals("482913", alert.code)
            assertNull(alert.codeExpiresAt)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aTextThatTakesLongerThanTwoSecondsDoesNotHoldTheAlertBack() =
        runTest {
            arrives()

            val alert =
                alert {
                    if (asksForText(it)) delay(3.seconds)
                    server.answer(it)
                }

            assertEquals("482913", alert.code)
            assertNull(alert.codeExpiresAt)
            assertEquals(2.seconds.inWholeMilliseconds, testScheduler.currentTime)
        }

    @Test
    fun whileFindDatesInMailIsOffNoCodeEndsAndNoTextIsRead() =
        runTest {
            arrives(preview = "Your code is 482913. It is valid for 5 minutes.")

            assertNull(alert(findDates = false).codeExpiresAt)
            assertEquals(0, textRequests().size)
        }
}
