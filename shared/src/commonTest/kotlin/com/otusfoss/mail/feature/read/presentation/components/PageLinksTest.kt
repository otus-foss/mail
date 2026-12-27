package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.avatar.WebSite
import com.otusfoss.core.designsystem.mail.read.html.HtmlLink
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.feature.read.domain.LinkCheck
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which taps in a mail open at once, and which show the address first. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageLinksTest {
    private val check = LinkCheck { WebSite(it, known = true) }
    private val sender = MailSender("Studio", "hi@studio.example")

    @Test
    fun anAddressThatNoLinkWasTappedForShowsFirst() =
        runTest {
            val opened = mutableListOf<String>()
            val links = PageLinks(sender, check, this) { opened += it }
            listOf("tel:+41441234567", "mailto:a@b.example?subject=Hi", "https://e.example/").forEach { url ->
                links.tap(HtmlLink(url, text = null))
                advanceUntilIdle()
                assertEquals(url, links.held?.first?.url)
            }
            assertEquals(emptyList(), opened)
        }

    @Test
    fun aTappedNumberAddressOrButtonOpensAtOnce() =
        runTest {
            val opened = mutableListOf<String>()
            val links = PageLinks(sender, check, this) { opened += it }
            val tapped =
                listOf(
                    HtmlLink("tel:+41441234567", "044 123 45 67"),
                    HtmlLink("mailto:a@b.example", "Write to us"),
                    HtmlLink("https://e.example/", "Read more"),
                )
            tapped.forEach(links::tap)
            advanceUntilIdle()
            assertEquals(tapped.map { it.url }, opened)
            assertEquals(null, links.held)
        }
}
