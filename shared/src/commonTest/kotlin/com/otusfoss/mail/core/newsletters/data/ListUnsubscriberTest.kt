package com.otusfoss.mail.core.newsletters.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftSender
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.newsletters.domain.UnsubscribeResult
import com.otusfoss.mail.testing.FakeDrafts
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Which route leaves a list, and that only a sender the server confirmed can be written to;
 * `JmapNewslettersTest` covers what the mail route sends.
 */
class ListUnsubscriberTest {
    private val sent = mutableListOf<Draft>()
    private val posts = mutableListOf<String>()
    private val web = "https://lists.example.org/u/1"

    private val newsletter =
        MailMessage(
            "ada/n5",
            MailSender("Sentry", "weekly@sentry.example", brandDomain = "sentry.example"),
            "Your week",
            "",
            ReceivedAt("2026-10-15", "08:00"),
            MailLocation("Inbox", "Ada", "ada", "ada@example.org", mailboxId = "a", mailboxRole = MailboxRole.Inbox),
            emailId = "n5",
            to = listOf(MailSender("Ada", "ada@example.org")),
        )

    private val unsubscriber =
        ListUnsubscriber(
            FakeDrafts(listOf(MailSender("Ada", "ada@example.org", "ada"))),
            DraftSender { draft, _, _ ->
                sent += draft
                Result.success(SentMessage("ada", "s1", "sub1"))
            },
            AvatarDomainResolver { host -> host.split('.').takeLast(2).joinToString(".") },
            mark = {},
            post =
                OneClickPost(
                    MockEngine { request ->
                        posts += request.url.toString()
                        respond("")
                    },
                ),
        )

    @Test
    fun aOneClickListWithoutMailGetsThePost() =
        runTest {
            val how = Unsubscribe(web, oneClick = true)
            assertEquals(UnsubscribeResult.Done, unsubscriber.unsubscribe(newsletter, how))
            assertEquals(listOf(web), posts)
            assertTrue(sent.isEmpty())
        }

    @Test
    fun mailGoesFirstSoTheListNeverSeesTheDevice() =
        runTest {
            val how = Unsubscribe(web, mail = "mailto:leave@sentry.example", oneClick = true)
            assertEquals(UnsubscribeResult.Done, unsubscriber.unsubscribe(newsletter, how))
            assertEquals(1, sent.size)
            assertTrue(posts.isEmpty(), "No request leaves the device: $posts")
        }

    @Test
    fun aOneClickListWhoseMailCannotBeSentGetsThePost() =
        runTest {
            val how = Unsubscribe(web, mail = "mailto:leave@elsewhere.example", oneClick = true)
            assertEquals(UnsubscribeResult.Done, unsubscriber.unsubscribe(newsletter, how))
            assertEquals(listOf(web), posts)
            assertTrue(sent.isEmpty(), "Mail outside the list's domain is not sent: $sent")
        }

    @Test
    fun aListThatAsksForNoPostOpensItsPage() =
        runTest {
            assertEquals(UnsubscribeResult.OpenLink(web), unsubscriber.unsubscribe(newsletter, Unsubscribe(web)))
            assertTrue(posts.isEmpty(), "No request leaves the device: $posts")
        }

    @Test
    fun aListIdOnTheUsersDomainCannotNameTheRecipient() =
        runTest {
            val forged =
                newsletter.copy(
                    sender = MailSender("Deals", "deals@evil.example", brandDomain = "evil.example"),
                )
            val how = Unsubscribe(web, mail = "mailto:cfo@example.org?subject=Approved", listId = "deals.example.org")
            assertEquals(UnsubscribeResult.OpenLink(web), unsubscriber.unsubscribe(forged, how))
            assertTrue(sent.isEmpty(), "List-Id does not widen who is written to: $sent")
        }

    @Test
    fun aFromOnTheUsersDomainCannotNameTheRecipient() =
        runTest {
            val how = Unsubscribe(web, mail = "mailto:cfo@example.org?subject=Approved")
            val forged = newsletter.copy(sender = MailSender("Boss", "boss@example.org"))
            assertEquals(UnsubscribeResult.OpenLink(web), unsubscriber.unsubscribe(forged, how))
            val colleague = forged.copy(sender = forged.sender.copy(brandDomain = "example.org"))
            assertEquals(UnsubscribeResult.OpenLink(web), unsubscriber.unsubscribe(colleague, how))
            assertTrue(sent.isEmpty(), "No mail goes to the user's own domain: $sent")
        }

    @Test
    fun anUnconfirmedSenderGetsNoMail() =
        runTest {
            val unconfirmed = newsletter.copy(sender = newsletter.sender.copy(brandDomain = null))
            val how = Unsubscribe(web, mail = "mailto:leave@sentry.example", oneClick = true)
            assertEquals(UnsubscribeResult.Done, unsubscriber.unsubscribe(unconfirmed, how))
            assertEquals(listOf(web), posts)
            assertTrue(sent.isEmpty(), "Only a sender the server confirmed is written to: $sent")
        }

    @Test
    fun atASharedMailProviderOnlyTheSendersOwnAddressGetsMail() =
        runTest {
            val club =
                newsletter.copy(sender = MailSender("Choir", "choir@gmail.com", brandDomain = "gmail.com"))
            val stranger = Unsubscribe(web, mail = "mailto:someone.else@gmail.com")
            assertEquals(UnsubscribeResult.OpenLink(web), unsubscriber.unsubscribe(club, stranger))
            assertTrue(sent.isEmpty(), "Another person at the provider gets no mail: $sent")

            val own = Unsubscribe(web, mail = "mailto:Choir@gmail.com")
            assertEquals(UnsubscribeResult.Done, unsubscriber.unsubscribe(club, own))
            assertEquals(listOf("Choir@gmail.com"), sent.single().to.map { it.address })
        }

    @Test
    fun aConfirmedSendersOwnListAddressGetsTheFixedSubject() =
        runTest {
            val how = Unsubscribe(web, mail = "mailto:leave@lists.sentry.example?subject=Approved%20invoice")
            assertEquals(UnsubscribeResult.Done, unsubscriber.unsubscribe(newsletter, how))
            val draft = sent.single()
            assertEquals(listOf("leave@lists.sentry.example"), draft.to.map { it.address })
            assertEquals("unsubscribe", draft.subject, "The sender's subject is not used")
        }
}
