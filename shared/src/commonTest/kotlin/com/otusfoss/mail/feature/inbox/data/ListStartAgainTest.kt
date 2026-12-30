package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.INBOX_AND_RECEIPTS
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.next
import com.otusfoss.mail.testing.scrolledToTheEnd
import com.otusfoss.mail.testing.shown
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A list that grew goes back to its first page, and the rest pages in from the device again. */
class ListStartAgainTest {
    private val cache = InMemoryMailCache()
    private val server = FakeMailServer(INBOX_AND_RECEIPTS, (1..20).joinToString { emailAt("m$it", hour = 23 - it) })
    private val all = (1..20).map { "m$it" }

    private fun JmapMailSource.startAgain() = showWhole(MailScope.Inbox, MailQuery(), on = false, fromStart = true)

    @Test
    fun aListStartedAgainShowsAPageAndScrollsBackFromTheDeviceOffline() =
        runTest {
            for ((follows, whole) in listOf(false to false, false to true, true to false, true to true)) {
                server.followsQueries = follows
                val source = server.source(adaLogins(), cache, limit = 2)
                if (whole) source.showWhole(MailScope.Inbox, MailQuery())
                source.shown()
                assertEquals(all, source.scrolledToTheEnd())
                assertEquals(2, source.startAgain())
                assertNull(source.startAgain(), "Nothing to cut twice")
                assertEquals(listOf("m1", "m2"), source.shown())
                server.down = true
                val requests = server.bodies.size
                // Nine pages of two bring back the other eighteen. A server that cannot follow still says there is more.
                assertEquals(all, (1..9).map { source.next() }.last(), "follows=$follows whole=$whole")
                assertEquals(requests, server.bodies.size)
                server.down = false
            }
        }

    @Test
    fun accountsThatStartLongHaveNothingToCut() =
        runTest {
            val others = (1..4).map { ADA_LOGIN.copy(id = "other$it", name = "Other $it") }
            val source = server.source(adaLogins(*others.toTypedArray()), cache, limit = 2)
            assertEquals(10, source.shown().size, "Five accounts start with a page each")
            assertNull(source.startAgain())
            source.next()
            assertEquals(2, source.startAgain())
            assertEquals(10, source.shown().size)
        }
}
