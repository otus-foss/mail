package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.AccountMailCache
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.feature.read.data.JmapMessageBodies
import com.otusfoss.mail.feature.read.data.OPENED_MESSAGE
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A mail gives the same dates whether it was read ahead or opened. */
class AheadReadsAlikeTest {
    private val harness = AheadHarness()

    private fun mail(
        id: String,
        plain: String? = null,
        html: String? = null,
    ): EmailObject {
        val written = dateMail(plain = plain, html = html)
        return aheadMail(id).copy(
            textBody = written.textBody.orEmpty().map { it.copy(size = 500) },
            htmlBody = written.htmlBody.orEmpty().map { it.copy(size = 500) },
            bodyValues = written.bodyValues,
        )
    }

    private val mails =
        listOf(
            mail("plain", plain = BILL),
            mail("html", html = "<p>Payable by <b>29 January 2027</b></p>"),
            mail("both", plain = BILL, html = "<p>$BILL</p>"),
            mail("booking", html = concert("2027-02-12T20:00:00+01:00")),
        )

    private suspend fun opened(): Map<String, DateRecord> {
        val stored = InMemoryMailCache()
        val cache = AccountMailCache(stored)
        val records = dateRecords(cache)
        val saved = Channel<Unit>(Channel.UNLIMITED)
        val bodies =
            JmapMessageBodies(harness.connections, cache, bodiesSaved = { account, loginId, emails ->
                records.read(account, loginId, emails)
                saved.send(Unit)
            })
        mails.forEach {
            bodies.content(OPENED_MESSAGE.copy(emailId = it.id)).toList()
            saved.receive()
        }
        return stored.records()
    }

    @Test
    fun plainHtmlBothAndBookingDataReadAlike() =
        runTest {
            mails.forEach { harness.server.add(it) }

            harness.ahead().pass()
            val ahead = harness.stored.records()

            assertEquals(mails.map { it.id }.toSet(), ahead.keys)
            assertEquals(emptySet(), ahead.filterValues { it.found.dates.isEmpty() }.keys, "Each mail holds a date")
            assertEquals(opened(), ahead)
        }
}
