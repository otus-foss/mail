package com.otusfoss.mail.live

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.mail.core.messages.domain.AnsweredMessage
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SendTime
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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

            mail.services.scheduled
                .sendNow(held.message)
                .getOrThrow()
            OtherClient(server, server.other).arrival(subject)
        }

    @Test
    fun aScheduledSendGoesOutOnTimeAndMovesToSent() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            requireScheduling(mail)
            val subject = unique("In a moment")
            val at = Clock.System.now() + 20.seconds

            val sent = mail.send(mail.draft(server.address(server.other), subject), SendTime.Scheduled(at))
            OtherClient(server, server.other).arrival(subject, within = 90.seconds)
            assertTrue(Clock.System.now() >= at - 2.seconds, "The server sent before the chosen time")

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

    private suspend fun requireScheduling(mail: LiveMail) {
        val session = OtherClient(mail.server, mail.username).connection.session()
        val maximum = mail.services.scheduled.maxDelaySeconds(mail.loginId)
        val advertised = JmapCapability.SUBMISSION in session.capabilities
        assumeTrue("${mail.server.name} does not offer delayed sending", advertised && maximum > 0)
    }
}
