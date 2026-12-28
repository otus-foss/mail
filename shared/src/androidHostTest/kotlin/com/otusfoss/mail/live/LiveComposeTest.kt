package com.otusfoss.mail.live

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.mail.core.messages.domain.AnsweredMessage
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SendTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class LiveComposeTest {
    @Test
    fun savesADraftReplacesItAndDiscardsIt() =
        live { server ->
            val other = OtherClient(server, server.user)
            val mail = LiveMail.signedIn(server)
            val draft = mail.draft(server.address(server.other), unique("Draft"))

            val first =
                mail.services.drafts
                    .save(draft)
                    .getOrThrow()
            val drafts = other.mailbox("drafts")
            assertEquals(setOf(drafts), other.mailboxIds(first))
            assertTrue("\$draft" in mail.keywords(other, first))

            val second =
                mail.services.drafts
                    .save(draft.copy(emailId = first, body = "Changed."))
                    .getOrThrow()
            assertNull(other.email(first), "Saving again must replace the earlier copy")

            mail.services.drafts
                .discard(mail.loginId, second)
                .getOrThrow()
            assertNull(other.email(second))
        }

    @Test
    fun sendsToAnotherAccountAndFilesTheCopyInSent() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            val recipient = OtherClient(server, server.other)
            val subject = unique("Sent now")

            val sent = mail.send(mail.draft(server.address(server.other), subject, "Zürich at noon."))

            assertEquals(listOf(server.address(server.other)), recipient.arrival(subject).addresses("to"))
            val own = OtherClient(server, server.user)
            val sentFolder = own.mailbox("sent")
            assertNotNull(
                eventually { own.email(sent.emailId)?.names("mailboxIds")?.takeIf { it == setOf(sentFolder) } },
                "The copy did not end up in Sent",
            )
        }

    @Test
    fun aReplyMarksTheOriginalAnswered() =
        live { server ->
            val own = OtherClient(server, server.user)
            val folder = own.newFolder()
            val original = own.create(folder, SeedMail("Question"))
            val mail = LiveMail.signedIn(server)
            val reply = mail.draft(server.address(server.other), "Re: Question")

            val answered = AnsweredMessage(original, forwarded = false)
            mail.services.sender
                .send(reply, answered, SendTime.Now)
                .getOrThrow()

            assertNotNull(eventually { "\$answered".takeIf { it in mail.keywords(own, original) } })
        }

    @Test
    fun undoCancelsAHeldSendAndMakesItADraftAgain() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            requireScheduling(mail)
            val subject = unique("Held")
            val draft = mail.draft(server.address(server.other), subject)

            val sent = mail.send(draft, SendTime.Held(Clock.System.now() + 1.minutes))
            assertEquals(SendCancel.Stopped, mail.services.scheduled.cancel(sent))
            assertEquals(0, delivered(mail, subject), "A copy went out before Undo")

            val own = OtherClient(server, server.user)
            assertEquals(setOf(own.mailbox("drafts")), own.mailboxIds(sent.emailId))
            assertTrue("\$draft" in mail.keywords(own, sent.emailId))
        }

    @Test
    fun aScheduledSendWaitsAndCanGoAtOnce() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            requireScheduling(mail)
            val subject = unique("Tomorrow")
            val at = Clock.System.now() + 60.minutes

            val sent = mail.send(mail.draft(server.address(server.other), subject), SendTime.Scheduled(at))
            val held = assertNotNull(mail.services.scheduled.held(mail.loginId, sent.emailId))
            assertTrue((held.at - at).absoluteValue < 5.seconds, "Held until ${held.at}, not $at")

            assertEquals(0, delivered(mail, subject), "A copy went out before its time")
            mail.services.scheduled
                .sendNow(held.message)
                .getOrThrow()
            OtherClient(server, server.other).arrival(subject)
            assertEquals(1, delivered(mail, subject))
        }

    @Test
    fun aScheduledSendGoesOutOnTimeAndMovesToSent() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            requireScheduling(mail)
            val subject = unique("In a moment")
            val at = Clock.System.now() + 20.seconds

            val sent = mail.send(mail.draft(server.address(server.other), subject), SendTime.Scheduled(at))
            val recipient = OtherClient(server, server.other)
            val arrived = recipient.arrival(subject, within = 90.seconds)
            val ids = listOfNotNull(arrived.text("id"))
            val received = recipient.emails(ids, listOf("id", "receivedAt")).single().text("receivedAt")
            assertTrue(Instant.parse(received.orEmpty()) >= at - 2.seconds, "Delivered at $received, before $at")
            assertEquals(1, delivered(mail, subject))

            val own = OtherClient(server, server.user)
            val sentFolder = own.mailbox("sent")
            assertNotNull(
                eventually(60.seconds) {
                    mail.services.scheduled.fileSent(mail.loginId)
                    own.mailboxIds(sent.emailId).takeIf { it == setOf(sentFolder) }
                },
                "The sent copy stayed in ${own.mailboxIds(sent.emailId)}",
            )
        }

    /** How many mails with [subject] reached the other account, once a mail sent after them has. */
    private suspend fun delivered(
        mail: LiveMail,
        subject: String,
    ): Int {
        val later = unique("After")
        mail.send(mail.draft(mail.server.address(mail.server.other), later))
        val recipient = OtherClient(mail.server, mail.server.other)
        recipient.arrival(later)
        return recipient.emailsIn(recipient.mailbox("inbox")).count { it.text("subject") == subject }
    }

    /** Asks the server itself, so a Mail that misreads a server that holds mail fails, not skips. */
    private suspend fun requireScheduling(mail: LiveMail) {
        val submission = OtherClient(mail.server, mail.username).capability(JmapCapability.SUBMISSION)
        val maximum = (submission?.get("maxDelayedSend") as? JsonPrimitive)?.longOrNull ?: 0
        val extensions = (submission?.get("submissionExtensions") as? JsonObject)?.keys.orEmpty()
        val holds = extensions.any { it.equals("FUTURERELEASE", ignoreCase = true) }
        assumeTrue("${mail.server.name} does not offer delayed sending", holds && maximum > 0)
        assertTrue((mail.services.scheduled.maxDelaySeconds(mail.loginId) ?: 0) > 0, "Mail reads no delayed sending")
    }
}
