package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.saveable.SaverScope
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.feature.read.domain.ConversationPages
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What an open mail keeps: its page across a recreated screen, and only so many bodies. */
class ReadStateTest {
    private fun message(number: Int) =
        MailMessage(
            "ada/$number",
            MailSender("Grace", "grace@example.org"),
            "Plans",
            "",
            ReceivedAt("2026-10-01", "09:00"),
            MailLocation("Inbox", "Ada", "ada"),
            emailId = "$number",
        )

    @Test
    fun aRecreatedScreenReturnsToThePlaceAndTheOpenFiles() {
        val page = message(1)
        val state = ReadState(page)
        state.shownId = page.id
        state.scroll(page).list.requestScrollToItem(3, 40)
        state.openLines.toggle(page.id, PageLine.Files)
        val saver = ReadState.saver(page)
        val saved = with(saver) { SaverScope { true }.save(state) }

        val recreated = saver.restore(checkNotNull(saved))!!
        recreated.resumeScroll(page)

        val list = recreated.scroll(page).list
        assertEquals(3 to 40, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
        assertTrue(recreated.openLines.isOpen(page.id, PageLine.Files))
    }

    @Test
    fun onlyTheLastBodiesStayAndAnOlderOneLoadsAgain() =
        runTest {
            val state = ReadState(message(0))
            val pages = (1..20).map(::message)
            state.showPages(ConversationPages(pages, complete = true))
            var loads = 0
            val load: suspend (MailMessage) -> Unit = { page ->
                state.bodies.load(page) {
                    loads++
                    flowOf(MessageContent("Page ${it.emailId}", truncated = false, html = null))
                }
            }
            pages.forEach { load(it) }
            assertEquals(8, pages.count { state.bodies.body(it) is PageBody.Loaded })

            load(pages.last())
            load(pages.first())

            assertEquals(21, loads)
            assertTrue(state.bodies.body(pages.first()) is PageBody.Loaded)
        }
}
