package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.domain.AnsweredMessage
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalEmail
import com.otusfoss.mail.core.messages.domain.SendException
import com.otusfoss.mail.core.messages.domain.SendFailure
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.callsIn
import com.otusfoss.mail.testing.path
import com.otusfoss.mail.testing.receivedAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JmapDraftSenderTest {
    private val server = SenderServer()
    private val calls = server.calls

    private val reply =
        Draft(
            accountId = "ada",
            from = MailSender("Ada Lovelace", "ada@example.org"),
            to = listOf(MailSender("Grace", "grace@example.org")),
            bcc = listOf(MailSender("", "babbage@example.org")),
            subject = "Re: Compiler draft",
            body = "Looks good.",
            emailId = "old",
        )

    @Test
    fun sendingStoresTheDraftThenSubmitsThatCopyByIdAndFilesItInSent() =
        runTest {
            assertTrue(server.sender().send(reply, AnsweredMessage("m1", forwarded = false), SendTime.Now).isSuccess)
            val (route, store, submit, tidy, destroy) = calls.map(::callsIn)
            val mark = callsIn(calls[5])
            assertEquals(listOf("Email/get"), tidy.map { it.name }, "The old copy is checked before it goes")
            assertEquals(listOf("Mailbox/get", "Identity/get"), route.map { it.name })
            assertEquals(listOf("Email/set"), store.map { it.name })
            assertEquals(listOf("EmailSubmission/set"), submit.map { it.name })

            val email = store[0].arguments.path("create", "draft")
            assertEquals(Json.parseToJsonElement("""{"dr": true}"""), email["mailboxIds"])
            assertEquals(
                "babbage@example.org",
                email
                    .getValue("bcc")
                    .jsonArray[0]
                    .jsonObject
                    .text("email"),
            )
            val submission = submit[0].arguments
            val expected = """{"send": {"emailId": "e9", "identityId": "i1"}}"""
            assertEquals(Json.parseToJsonElement(expected), submission["create"])
            val filed = """{"#send": {"mailboxIds/dr": null, "mailboxIds/se": true, "keywords/${'$'}draft": null}}"""
            assertEquals(Json.parseToJsonElement(filed), submission["onSuccessUpdateEmail"])
            assertTrue("envelope" !in submission.path("create", "send"), "The server builds the envelope")

            assertEquals(Json.parseToJsonElement("""["old"]"""), destroy.single().arguments["destroy"])
            assertEquals(
                Json.parseToJsonElement("""{"m1": {"keywords/${'$'}answered": true}}"""),
                mark.single().arguments["update"],
            )
        }

    @Test
    fun aForwardMarksTheOriginalForwardedAndANewMessageNeedsNoTidying() =
        runTest {
            server.sender().send(reply, AnsweredMessage("m1", forwarded = true), SendTime.Now).getOrThrow()
            val update = callsIn(calls.last()).single().arguments.path("update", "m1")
            assertEquals(setOf("keywords/${'$'}forwarded"), update.keys)

            calls.clear()
            server.sender().send(reply.copy(emailId = null), answered = null, SendTime.Now).getOrThrow()
            assertEquals(3, calls.size, "Without a saved copy or an original, nothing is left to tidy")
        }

    @Test
    fun theStoredCopyIsReportedBeforeItIsSubmitted() =
        runTest {
            val reported = mutableListOf<Pair<String, Int>>()
            server.sender().send(reply, answered = null, SendTime.Now) { reported += it to calls.size }.getOrThrow()
            assertEquals(listOf("e9" to 2), reported, "After the copy is stored, before the submission request")
        }

    @Test
    fun aWildcardIdentitySendsForAnyAddressInItsDomain() =
        runTest {
            val wildcard = """{"id": "w1", "email": "*@EXAMPLE.org"}, {"id": "o1", "email": "ada@other.example"}"""
            server.sender(identities = wildcard).send(reply, answered = null, SendTime.Now).getOrThrow()
            assertEquals("w1", callsIn(calls[2])[0].arguments.path("create", "send").text("identityId"))
        }

    @Test
    fun withoutAMatchingIdentityOrSubmissionNothingIsSent() =
        runTest {
            val other = server.sender(identities = """{"id": "o1", "email": "ada@other.example"}""")
            assertEquals(SendFailure.NoIdentity, other.send(reply, answered = null, SendTime.Now).failure())
            assertEquals(1, calls.size)

            calls.clear()
            assertEquals(
                SendFailure.NoIdentity,
                server.sender(STALWART_SESSION).send(reply, null, SendTime.Now).failure(),
            )
            assertEquals(
                SendFailure.NoIdentity,
                server.sender().send(reply.copy(from = null), null, SendTime.Now).failure(),
            )
            assertTrue(calls.isEmpty())
        }

    @Test
    fun withoutASentFolderTheSentCopyOnlyLosesDraft() =
        runTest {
            server.sender(sent = false).send(reply, answered = null, SendTime.Now).getOrThrow()
            val patch = callsIn(calls[2])[0].arguments.path("onSuccessUpdateEmail", "#send")
            assertEquals(setOf("keywords/${'$'}draft"), patch.keys)
        }

    @Test
    fun aRefusedSubmissionDestroysOnlyTheNewCopyAndReportsWhy() =
        runTest {
            val refused = """"notCreated": {"send": {"type": "invalidRecipients", "invalidRecipients": ["x"]}}"""
            val failure =
                server
                    .sender(
                        submitted = refused,
                        tidied = """"destroyed": ["e9"]""",
                    ).send(reply, null, SendTime.Now)
                    .failure()
            assertEquals(SendFailure.Recipients, failure)
            val cleanup = callsIn(calls.last()).single().arguments
            assertEquals(Json.parseToJsonElement("""["e9"]"""), cleanup["destroy"])
            assertTrue("update" !in cleanup, "An unsent reply does not mark the original")

            val reasons =
                mapOf(
                    "tooManyRecipients" to SendFailure.TooManyRecipients,
                    "tooLarge" to SendFailure.TooLarge,
                    "forbiddenFrom" to SendFailure.Mail(MailFailure.NotPermitted),
                    "forbiddenToSend" to SendFailure.Mail(MailFailure.NotPermitted),
                    "serverFail" to SendFailure.Mail(MailFailure.ServerProblem),
                    "invalidProperties" to SendFailure.Refused,
                )
            reasons.forEach { (type, expected) ->
                val error = """"notCreated": {"send": {"type": "$type"}}"""
                assertEquals(
                    expected,
                    server
                        .sender(
                            submitted = error,
                            tidied = """"destroyed": ["e9"]""",
                        ).send(reply, null, SendTime.Now)
                        .failure(),
                )
            }
        }

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

    private fun Result<*>.failure(): SendFailure? = (exceptionOrNull() as? SendException)?.failure

    @Test
    fun aScheduledSendMakesTheScheduledFolderAndHoldsItsCopyThere() =
        runTest {
            val at = kotlin.time.Instant.parse("2026-10-19T06:00:00.500Z")
            val sent = server.sender().send(reply, answered = null, SendTime.Scheduled(at)).getOrThrow()
            assertEquals(SentMessage("ada", "e9", "s1", draftsId = "dr", identityId = "i1", sentId = "se"), sent)
            assertEquals("Mailbox/set", callsIn(calls[1])[0].name)
            val stored = callsIn(calls[2])[0].arguments.path("create", "draft")
            assertEquals(Json.parseToJsonElement("""{"sc": true}"""), stored["mailboxIds"])
            assertEquals("2026-10-19T06:00:00Z", stored.text("receivedAt"))
            val submission = callsIn(calls[3])[0].arguments
            val expected =
                """{"mailFrom": {"email": "ada@example.org", "parameters": {"HOLDUNTIL": "2026-10-19T06:00:00Z"}},
                "rcptTo": [{"email": "grace@example.org"}, {"email": "babbage@example.org"}]}"""
            assertEquals(Json.parseToJsonElement(expected), submission.path("create", "send")["envelope"])
            val held = """{"#send": {"keywords/${'$'}draft": null}}"""
            assertEquals(Json.parseToJsonElement(held), submission["onSuccessUpdateEmail"])
        }

    @Test
    fun aSendHeldForUndoWaitsOnTheServerButFilesItsCopyInSentAtOnce() =
        runTest {
            val at = kotlin.time.Instant.parse("2026-10-19T06:00:17Z")
            server.sender().send(reply, answered = null, SendTime.Held(at)).getOrThrow()
            val submission = callsIn(calls[2])[0].arguments
            val envelope = submission.path("create", "send", "envelope", "mailFrom", "parameters")
            assertEquals("2026-10-19T06:00:17Z", envelope.text("HOLDUNTIL"))
            val filed = """{"#send": {"mailboxIds/dr": null, "mailboxIds/se": true, "keywords/${'$'}draft": null}}"""
            assertEquals(Json.parseToJsonElement(filed), submission["onSuccessUpdateEmail"])
        }

    @Test
    fun aHeldReplyRemembersTheMarkItAddsSoUndoCanTakeItBack() =
        runTest {
            val at = kotlin.time.Instant.parse("2026-10-19T06:00:17Z")
            val answered = AnsweredMessage("m1", forwarded = false)
            val held = server.sender().send(reply, answered, SendTime.Held(at)).getOrThrow()
            assertEquals(answered, held.marked)
            assertTrue("Email/get" in calls[3], "The original is looked at before it is marked")

            val marked = """{"${'$'}answered": true}"""
            val before = server.sender(originalKeywords = marked).send(reply, answered, SendTime.Held(at)).getOrThrow()
            assertNull(before.marked, "A mark the original had before stays")
            assertNull(
                server
                    .sender()
                    .send(reply, answered, SendTime.Now)
                    .getOrThrow()
                    .marked,
            )
        }

    @Test
    fun aHeldSendReturnsBeforeItClearsUpTheOldDraft() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val sender = server.sender(tidying = CoroutineScope(dispatcher), dispatcher = dispatcher)
            val at = kotlin.time.Instant.parse("2026-10-19T06:00:17Z")
            sender.send(reply, answered = null, SendTime.Held(at)).getOrThrow()
            assertEquals(3, calls.size, "Undo can cancel as soon as the submission is in")
            testScheduler.advanceUntilIdle()
            assertTrue(calls.any { "\"destroy\":[\"old\"]" in it }, "The old draft still goes")
        }

    @Test
    fun theSentCopyCarriesTheIdentitysReplyTo() =
        runTest {
            val identity = """{"id": "i1", "email": "ada@example.org", "replyTo": [{"email": "desk@example.org"}]}"""
            server.sender(identities = identity).send(reply, answered = null, SendTime.Now).getOrThrow()
            val email = callsIn(calls[1])[0].arguments.path("create", "draft")
            assertEquals(
                "desk@example.org",
                email
                    .getValue("replyTo")
                    .jsonArray[0]
                    .jsonObject
                    .text("email"),
            )
        }

    @Test
    fun aReplyFromTheOutboxGoesOnlyOnceItHasTheReferencesOfItsOriginal() =
        runTest {
            val waiting =
                reply.copy(
                    inReplyTo = listOf("m1@example.org"),
                    references = listOf("m1@example.org"),
                    unreadReferences = OriginalEmail("ada", "m1"),
                )

            val offline =
                server
                    .sender(originalReferences = { throw IOException("The network is down") })
                    .send(waiting, answered = null, SendTime.Now)
            assertEquals(SendFailure.Mail(MailFailure.Unreachable), offline.failure())
            assertTrue(calls.none { "Email/set" in it }, "Nothing is stored or sent without them")

            calls.clear()
            server
                .sender(originalReferences = { "\"m0@example.org\"" })
                .send(waiting, answered = null, SendTime.Now)
                .getOrThrow()
            val email = callsIn(calls.first { "Email/set" in it })[0].arguments.path("create", "draft")
            assertEquals(Json.parseToJsonElement("""["m0@example.org", "m1@example.org"]"""), email["references"])
            assertEquals(Json.parseToJsonElement("""["m1@example.org"]"""), email["inReplyTo"])
        }
}
