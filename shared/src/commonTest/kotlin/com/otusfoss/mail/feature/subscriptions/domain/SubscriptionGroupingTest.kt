package com.otusfoss.mail.feature.subscriptions.domain

import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class SubscriptionGroupingTest {
    private fun mail(
        id: String,
        day: Int,
        address: String = "news@shop.example.org",
        name: String = "Shop",
        listId: String? = null,
        listName: String? = null,
        account: String = "ada",
        leave: String? = "https://shop.example.org/u",
        to: String = "$account@example.org",
        cc: String? = null,
        deliveredTo: String? = null,
        site: String? = null,
    ) = NewsletterMail(
        MailMessage(
            "$account/$id",
            MailSender(name, address, account),
            "News",
            "",
            ReceivedAt("2026-12-$day", "08:00"),
            MailLocation("", account, account, "$account@example.org"),
            emailId = id,
            to = listOfNotNull(to, cc).map { MailSender("", it, account) },
        ),
        Instant.parse("2026-12-${day.toString().padStart(2, '0')}T08:00:00Z"),
        listId,
        listName,
        leave?.let { Unsubscribe(web = it) },
        listOfNotNull(deliveredTo),
        site,
    )

    @Test
    fun oneRowPerNewsletterTheOneThatSentLastFirst() {
        val rows =
            listOf(
                mail("1", day = 2),
                mail("2", day = 9, address = "weekly@club.example.org", name = "Club"),
                mail("3", day = 12, address = "News@Shop.example.org"),
            ).subscriptions()
        assertEquals(listOf("Shop", "Club"), rows.map { it.name })
        assertEquals(
            "3",
            rows
                .first()
                .newest.message.emailId,
        )
    }

    @Test
    fun aListSeveralPeopleWriteToGoesByItsOwnName() {
        val row =
            listOf(
                mail("1", day = 3, address = "cy@example.org", name = "Cy", listId = "dev.example.org"),
                mail(
                    "2",
                    day = 4,
                    address = "bo@example.org",
                    name = "Bo",
                    listId = "DEV.example.org",
                    listName = "Dev",
                ),
            ).subscriptions().single()
        assertEquals("Dev", row.name)
        assertEquals(listOf("bo@example.org", "cy@example.org"), row.addresses)
    }

    @Test
    fun aListWithOneSenderGoesByTheSendersName() {
        val row = listOf(mail("1", day = 3, listId = "n.shop.example.org", listName = "shop-news")).subscriptions()
        assertEquals("Shop", row.single().name)
    }

    @Test
    fun theSameNewsletterInTwoAccountsIsTwoRows() {
        val rows = listOf(mail("1", day = 3), mail("1", day = 4, account = "bob")).subscriptions()
        assertEquals(listOf("bob", "ada"), rows.map { it.key.accountId })
    }

    /** The way out in mail to the work address leaves the list for that address only. */
    @Test
    fun aPageForOneAddressNeverOffersAnothersWayOut() {
        val rows =
            listOf(
                mail("1", day = 3, listId = "news.example.org", to = "work@example.org", leave = "https://n.org/work"),
                mail("2", day = 8, listId = "news.example.org", to = "home@example.org", leave = null),
                mail("3", day = 5, address = "weekly@club.example.org", name = "Club", to = "work@example.org"),
            ).subscriptions()

        fun shownFor(address: String) = rows.within(MailScopeChoice.Address("ada", address))
        assertNull(shownFor("home@example.org").single().leavable)
        assertEquals(listOf("Club", "Shop"), shownFor("work@example.org").map { it.name })
        assertEquals(
            "https://n.org/work",
            shownFor("work@example.org")
                .last()
                .leavable
                ?.unsubscribe
                ?.web,
        )
        assertEquals(rows, rows.within(MailScopeChoice.All))
    }

    /** Both copies name both addresses; only the delivery headers say which one each reached. */
    @Test
    fun aChosenAddressCountsOnlyTheMailDeliveredToIt() {
        fun copy(
            id: String,
            day: Int,
            reached: String,
        ) = mail(id, day, to = "work@example.org", cc = "home@example.org", deliveredTo = reached)
        val rows = listOf(copy("1", 3, "work@example.org"), copy("2", 8, "home@example.org")).subscriptions()
        val work = rows.within(MailScopeChoice.Address("ada", "Work@example.org")).single()
        assertEquals(listOf("1"), work.mails.map { it.message.emailId })
    }

    @Test
    fun theDeliveryHeadersOfAnAliasOrABccStillCountItsAddress() {
        val alias = mail("1", day = 3, to = "work@example.org", deliveredTo = "ada@example.org")
        val bcc = mail("2", day = 3, to = "list@example.org", deliveredTo = "work@example.org")
        val scope = MailScopeChoice.Address("ada", "work@example.org")
        assertEquals(listOf(true, true), listOf(alias, bcc).map { scope.counts(it) })
    }

    @Test
    fun whatTheAddressSentDoesNotCount() {
        val sent = mail("1", day = 3, address = "work@example.org", to = "list@example.org")
        assertEquals(false, MailScopeChoice.Address("ada", "work@example.org").counts(sent))
    }

    @Test
    fun theWayOutComesFromTheDomainThatSentMostOfTheRow() {
        val stranger =
            mail("3", day = 9, address = "x@stranger.test", listId = "news.example.org", leave = "https://s.test/u")
        val issues = (1..2).map { mail("$it", day = it + 1, listId = "news.example.org") }
        assertEquals(
            "2",
            (issues + stranger)
                .subscriptions()
                .single()
                .leavable
                ?.message
                ?.emailId,
        )
    }

    @Test
    fun unsubscribeUsesTheNewestMailThatNamesAWayOut() {
        val row = listOf(mail("1", day = 3), mail("2", day = 8, leave = null)).subscriptions().single()
        assertEquals("1", row.leavable?.message?.emailId)
        assertEquals("2", row.newest.message.emailId)
        assertNull(listOf(mail("1", day = 3, leave = null)).subscriptions().single().leavable)
    }

    @Test
    fun aCopiedListIdWithItsOwnWayOutIsAnotherRow() {
        val id = "weekly.example.org"
        val rows =
            listOf(
                mail("1", day = 2, listId = id, site = "shop.example.org"),
                mail("2", day = 9, listId = id, site = "shop.example.org"),
                mail("3", day = 12, address = "a@other.example", listId = id, site = "other.example"),
            ).subscriptions()
        assertEquals(listOf("list:$id\nother.example", "list:$id\nshop.example.org"), rows.map { it.key.newsletter })
        assertEquals(listOf("2", "1"), rows.last().mails.map { it.message.emailId })
        assertEquals(id, rows.first().key.label)
    }

    @Test
    fun aSenderCannotGrowARowWithoutEnd() {
        val many =
            (1..40).map {
                mail("$it", day = 3, address = "n$it@example.org", name = "n".repeat(5_000), listId = "x".repeat(5_000))
            }
        val row = many.subscriptions().single()
        assertEquals(120, row.name.length)
        assertEquals(20, row.addresses.size)
        assertEquals(300, row.key.newsletter.length)
    }

    @Test
    fun mailThatNamesNeitherListNorSenderIsLeftOut() {
        assertEquals(emptyList(), listOf(mail("1", day = 3, address = " ")).subscriptions())
        val listed = listOf(mail("1", day = 3, address = "", name = "", listId = "a.example.org")).subscriptions()
        assertEquals("a.example.org", listed.single().name)
        assertEquals(SubscriptionKey("ada", "list:a.example.org"), listed.single().key)
    }
}
