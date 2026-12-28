package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftException
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalEmail
import com.otusfoss.mail.testing.CONTACTS_ONLY_SESSION
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.ids
import com.otusfoss.mail.testing.onlyCall
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JmapDraftRepositoryTest {
    private val calls = mutableListOf<String>()

    private fun repository(
        session: String = STALWART_SESSION,
        api: (String) -> String,
    ): DraftRepository {
        val connections =
            adaConnections(session) { body ->
                calls += body
                api(body)
            }
        val cache = InMemoryMailCache()
        return JmapDraftRepository(
            connections,
            DraftCopies(Mailboxes(cache), OriginalReferences(connections, cache)),
            cache,
        ) { "m${++saves}@otus.mail" }
    }

    private var saves = 0

    /** Answers the `Email/set` that creates a draft with [created], and any other one with [destroyed]. */
    private fun server(
        created: String = """"created": {"draft": {"id": "e9"}}""",
        destroyed: String = emailSet(""""destroyed": ["old"]"""),
    ) = repository { body ->
        when {
            "Mailbox/get" in body -> DRAFTS
            "Email/get" in body -> oldDraft()
            "\"create\"" in body -> emailSet(created)
            "Email/set" in body -> destroyed
            else -> error("Unexpected call: $body")
        }
    }

    private fun oldDraft() =
        """{"methodResponses": [["Email/get", {"state": "e1", "list": [{"id": "old",
            "receivedAt": "2026-10-31T12:00:00Z", "keywords": {"${'$'}draft": true}}]}, "c0"]]}"""

    private fun emailSet(outcome: String) =
        """{"methodResponses": [["Email/set", {"newState": "e2", $outcome}, "c0"]]}"""

    private val reply =
        Draft(
            accountId = "ada",
            from = MailSender("Ada Lovelace", "ada@example.org"),
            to = listOf(MailSender("grace@example.org", "grace@example.org")),
            subject = "Re: Compiler draft",
            body = "Looks good.",
            inReplyTo = listOf("m1@example.org"),
            references = listOf("m0@example.org", "m1@example.org"),
            emailId = "old",
        )

    @Test
    fun aSaveCreatesTheDraftInTheDraftsFolderAndThenDestroysItsOldCopy() =
        runTest {
            val saved = server().save(reply)
            assertEquals("e9", saved.getOrThrow())
            assertTrue("Mailbox/get" in calls.first(), "The Drafts folder comes from the account's mailboxes")
            val (set, _, destroy) = calls.drop(1).map(::onlyCall)
            assertTrue("destroy" !in set, "The old copy stays until the new one is stored")
            assertEquals(setOf("accountId", "destroy", "ifInState"), destroy.keys)
            assertEquals(listOf("old"), destroy.getValue("destroy").jsonArray.map { it.toString().trim('"') })
            val expected =
                """{"mailboxIds": {"dr": true}, "keywords": {"${'$'}draft": true, "${'$'}seen": true},
                "from": [{"name": "Ada Lovelace", "email": "ada@example.org"}],
                "to": [{"email": "grace@example.org"}], "subject": "Re: Compiler draft",
                "messageId": ["m1@otus.mail"], "inReplyTo": ["m1@example.org"], "references": ["m0@example.org", "m1@example.org"],
                "bodyValues": {"text": {"value": "Looks good."}},
                "textBody": [{"partId": "text", "type": "text/plain"}]}"""
            assertEquals(Json.parseToJsonElement(expected), set.getValue("create").jsonObject.getValue("draft"))
        }

    @Test
    fun aSaveStoresNothingUntilItHasTheReferencesOfTheOriginal() =
        runTest {
            var down = true
            val drafts =
                repository { body ->
                    when {
                        "Mailbox/get" in body -> DRAFTS
                        "Email/get" in body && down -> throw IOException("The network is down")
                        "Email/get" in body -> ORIGINAL
                        "\"create\"" in body -> emailSet(""""created": {"draft": {"id": "e9"}}""")
                        else -> error("Unexpected call: $body")
                    }
                }
            val started =
                reply.copy(
                    references = listOf("m1@example.org"),
                    emailId = null,
                    unreadReferences = OriginalEmail("ada", "o1"),
                )
            assertEquals(DraftFailure.Mail(MailFailure.Unreachable), drafts.save(started).failure())
            assertTrue(calls.none { "Email/set" in it })

            down = false
            assertEquals("e9", drafts.save(started).getOrThrow())
            val email = onlyCall(calls.single { "Email/set" in it }).getValue("create").jsonObject.getValue("draft")
            assertEquals(
                Json.parseToJsonElement("""["m0@example.org", "m1@example.org"]"""),
                email.jsonObject["references"],
            )
        }

    @Test
    fun aFirstSaveDestroysNothingAndLeavesEmptyHeadersOut() =
        runTest {
            val saved = server(""""created": {"draft": {"id": "e1"}}""").save(Draft(accountId = "ada"))
            assertEquals("e1", saved.getOrThrow())
            val set = onlyCall(calls.single { "Email/set" in it })
            assertTrue("destroy" !in set)
            val email =
                set
                    .getValue("create")
                    .jsonObject
                    .getValue("draft")
                    .jsonObject
            assertEquals(setOf("mailboxIds", "keywords", "subject", "messageId", "bodyValues", "textBody"), email.keys)
        }

    @Test
    fun aSaveWithoutADraftsFolderFailsBeforeCreatingAnything() =
        runTest {
            val saved =
                repository { """{"methodResponses": [["Mailbox/get", {"state": "m", "list": []}, "c0"]]}""" }.save(
                    reply,
                )
            assertEquals(DraftFailure.NoDraftsFolder, saved.failure())
            assertTrue(calls.none { "Email/set" in it })
        }

    @Test
    fun aRejectedSaveReportsWhyAndKeepsTheOldCopy() =
        runTest {
            val refused = server(""""notCreated": {"draft": {"type": "forbidden"}}""").save(reply)
            assertEquals(DraftFailure.Mail(MailFailure.NotPermitted), refused.failure())
            val overQuota = server(""""notCreated": {"draft": {"type": "overQuota"}}""").save(reply)
            assertEquals(DraftFailure.Mail(MailFailure.ServerProblem), overQuota.failure())
            assertTrue(calls.none { "destroy" in it }, "Without a new copy, the old one is not destroyed")
        }

    @Test
    fun aStoredSaveSucceedsWhenItsOldCopyCannotBeDestroyed() =
        runTest {
            val kept = server(destroyed = emailSet(""""notDestroyed": {"old": {"type": "forbidden"}}"""))
            assertEquals("e9", kept.save(reply).getOrThrow())
            val failing = server(destroyed = """{"methodResponses": [["error", {"type": "serverFail"}, "c0"]]}""")
            assertEquals("e9", failing.save(reply).getOrThrow())
            assertEquals(2, calls.count { "destroy" in it })
        }

    @Test
    fun discardDestroysTheCopyAndAcceptsOneAlreadyGone() =
        runTest {
            val gone =
                server(
                    destroyed = emailSet(""""notDestroyed": {"old": {"type": "notFound"}}"""),
                ).discard("ada", "old")
            assertTrue(gone.isSuccess)
            assertEquals(
                listOf("old"),
                onlyCall(calls.last()).getValue("destroy").jsonArray.map { it.toString().trim('"') },
            )
            val refused =
                server(
                    destroyed = emailSet(""""notDestroyed": {"old": {"type": "forbidden"}}"""),
                ).discard("ada", "old")
            assertEquals(DraftFailure.Mail(MailFailure.NotPermitted), refused.failure())
        }

    @Test
    fun aCopyWhoseSaveLostItsAnswerIsFoundAndDestroyedByTheNextSave() =
        runTest {
            var lost = true
            val drafts =
                repository { body ->
                    when {
                        "Mailbox/get" in body -> DRAFTS
                        lost && "\"create\"" in body -> throw IOException("The answer was lost")
                        "\"create\"" in body -> emailSet(""""created": {"draft": {"id": "e2"}}""")
                        "Email/query" in body -> """{"methodResponses": [["Email/query", $FOUND, "c0"]]}"""
                        else -> emailSet(""""destroyed": ["e1"]""")
                    }
                }
            assertEquals(DraftFailure.Mail(MailFailure.Unreachable), drafts.save(reply.copy(emailId = null)).failure())
            lost = false
            assertEquals("e2", drafts.save(reply.copy(emailId = null)).getOrThrow())
            val query = onlyCall(calls.single { "Email/query" in it }).getValue("filter").toString()
            assertTrue("m1@otus.mail" in query && "\"inMailbox\":\"dr\"" in query, query)
            assertEquals(
                listOf("e1"),
                onlyCall(calls.last()).getValue("destroy").jsonArray.map { it.jsonPrimitive.content },
            )

            calls.clear()
            drafts.save(reply.copy(emailId = null)).getOrThrow()
            assertTrue(calls.none { "Email/query" in it }, "A copy found once is not looked for again")
        }

    @Test
    fun aLostCopyNoHeaderSearchFindsIsFoundAmongTheNewestDrafts() =
        runTest {
            var lost = true
            val drafts =
                repository { body ->
                    when {
                        "Mailbox/get" in body -> DRAFTS
                        lost && "\"create\"" in body -> throw IOException("The answer was lost")
                        "\"create\"" in body -> emailSet(""""created": {"draft": {"id": "e2"}}""")
                        "Email/get" in body -> NEWEST
                        "Email/query" in body -> """{"methodResponses": [["Email/query", $NOTHING, "c0"]]}"""
                        else -> emailSet(""""destroyed": ["e1"]""")
                    }
                }
            drafts.save(reply.copy(emailId = null))
            lost = false
            drafts.save(reply.copy(emailId = null)).getOrThrow()
            assertEquals(
                listOf("e1"),
                onlyCall(calls.last()).getValue("destroy").jsonArray.map { it.jsonPrimitive.content },
            )
        }

    @Test
    fun aLoginWithoutMailHasNoIdentitiesAndKeepsNoDrafts() =
        runTest {
            val contactsOnly = repository(CONTACTS_ONLY_SESSION) { error("No call without mail") }
            assertEquals(emptyList(), contactsOnly.identities("ada"))
            assertEquals(DraftFailure.Mail(MailFailure.NoMail), contactsOnly.save(reply).failure())
            assertEquals(DraftFailure.Mail(MailFailure.NoMail), contactsOnly.discard("ada", "old").failure())
        }

    private fun Result<*>.failure(): DraftFailure? = (exceptionOrNull() as? DraftException)?.failure

    private companion object {
        /** The lost copy `e1` and the new copy `e2`, which share nothing but the Drafts folder. */
        const val DRAFTS = """{"methodResponses": [["Mailbox/get", {"state": "m", "list": [
            {"id": "dr", "role": "drafts"}]}, "c0"]]}"""
        const val ORIGINAL = """{"methodResponses": [["Email/get", {"state": "e", "list": [
            {"id": "o1", "receivedAt": "2026-10-31T12:00:00Z", "messageId": ["m1@example.org"],
            "references": ["m0@example.org"]}]}, "c0"]]}"""
        const val FOUND = """{"queryState": "q", "ids": ["e1", "e2"], "position": 0}"""
        const val NOTHING = """{"queryState": "q", "ids": [], "position": 0}"""

        /** The newest drafts: the lost copy `e1`, and one someone else wrote. */
        const val NEWEST = """{"methodResponses": [["Email/query", $NOTHING, "c0"], ["Email/get", {"state": "e",
            "list": [{"id": "e1", "messageId": ["m1@otus.mail"], "keywords": {"${'$'}draft": true},
            "receivedAt": "2026-10-31T12:00:00Z"}, {"id": "x", "messageId": ["other@example.org"],
            "keywords": {"${'$'}draft": true}, "receivedAt": "2026-10-31T12:00:00Z"}]}, "c1"]]}"""
    }
}
