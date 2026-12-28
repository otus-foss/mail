package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalEmail
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.core.storage.LenientJson
import com.otusfoss.mail.feature.compose.domain.startDraft
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The References of a reply to a mail of a long conversation, whose page was read without them. */
class ReplyReferencesTest {
    private val calls = mutableListOf<String>()
    private val cache = InMemoryMailCache()
    private var down = false
    private var original: String? = """{"id": "m2", $RECEIVED, "messageId": ["2@x"], "references": ["0@x", "1@x"]}"""

    private val references =
        OriginalReferences(
            adaConnections { body ->
                if (down) throw IOException("The network is down")
                calls += body
                """{"methodResponses": [["Email/get", {"state": "e", "list": [${original.orEmpty()}]}, "c0"]]}"""
            },
            cache,
        )

    private val reply = original(references = null).draft()

    private fun original(references: List<String>?): OriginalMessage {
        val ruby = MailSender("Ruby Stein", "ruby@example.org")
        return OriginalMessage(
            accountId = "ada",
            emailId = "m2",
            subject = "Plans",
            from = ruby,
            to = emptyList(),
            cc = emptyList(),
            sentLabel = "",
            body = "",
            messageIds = listOf("2@x"),
            references = references,
        )
    }

    private fun OriginalMessage.draft(): Draft =
        ComposeRequest.Reply(this, all = false).startDraft("ada", ownAddresses = emptyList())

    private suspend fun keepBody(json: String) = cache.write("ada") { put(CacheKind.Body, "m2", json) }

    @Test
    fun aReplyGetsTheReferencesTheServerHasForItsOriginal() =
        runTest {
            val complete = references.complete(reply)

            assertEquals(original(references = listOf("0@x", "1@x")).draft(), complete)
            assertEquals(listOf("0@x", "1@x", "2@x") to listOf("2@x"), complete.references to complete.inReplyTo)
        }

    @Test
    fun theKeptBodyAnswersWithoutTheServerAlsoForADeletedMail() =
        runTest {
            keepBody("""{"id": "m2", $RECEIVED, "messageId": ["2@x"], "references": ["0@x", "1@x"]}""")
            down = true

            assertEquals(listOf("0@x", "1@x", "2@x"), references.complete(reply).references)
        }

    @Test
    fun aBodyKeptByAnOlderReleaseAsksTheServerOnce() =
        runTest {
            keepBody("""{"id": "m2", $RECEIVED}""")
            repeat(2) { assertEquals(listOf("0@x", "1@x", "2@x"), references.complete(reply).references) }

            assertEquals(1, calls.size)
        }

    @Test
    fun withoutAnAnswerNothingIsStoredWithShortReferences() =
        runTest {
            down = true
            assertFailsWith<Exception> { references.complete(reply) }

            down = false
            assertEquals(listOf("0@x", "1@x", "2@x"), references.complete(reply).references)
        }

    @Test
    fun anOriginalThatIsGoneOrAnotherMailLeavesTheReplyItsOwnReference() =
        runTest {
            keepBody("""{"id": "m2", $RECEIVED, "messageId": ["9@x"], "references": ["8@x"]}""")
            original = """{"id": "m2", $RECEIVED, "messageId": ["9@x"], "references": ["8@x"]}"""
            assertEquals(listOf("2@x"), references.complete(reply).references)

            original = null
            assertEquals(listOf("2@x"), references.complete(reply).references)
        }

    @Test
    fun aDraftThatKnowsItsReferencesAsksNothing() =
        runTest {
            val known = original(references = emptyList()).draft()

            assertEquals(known, references.complete(known))
            assertNull(known.unreadReferences)
            assertEquals(emptyList(), calls)
        }

    @Test
    fun aWaitingDraftKeepsWhatItStillHasToRead() {
        val kept = LenientJson.decodeFromString<Draft>(LenientJson.encodeToString(reply))

        assertEquals(OriginalEmail("ada", "m2"), kept.unreadReferences)
        assertNull(LenientJson.decodeFromString<Draft>("""{"accountId": "ada"}""").unreadReferences)
    }

    private companion object {
        const val RECEIVED = """"receivedAt": "2026-10-01T09:00:00Z""""
    }
}
