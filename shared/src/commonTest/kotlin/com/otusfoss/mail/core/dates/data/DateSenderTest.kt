package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.datesThatCount
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which sender a record names, and so whose later mail takes a date back. */
class DateSenderTest {
    private val cache = InMemoryMailCache()
    private val suffixes = PublicSuffixDomainResolver { "ch\ncom\norg\nplatform.example.com" }
    private val records = dateRecords(cache, ServerSites(suffixes))

    /** The mails that still have a date once [domain]'s ticket is called off by [other]. */
    private suspend fun dated(
        domain: String,
        other: String,
    ): Set<String> {
        val number = ""","reservationNumber":"X1""""
        val cancelled = """$number,"reservationStatus":"https://schema.org/ReservationCancelled""""
        val start = "2027-03-12T20:00:00+01:00"
        val mails =
            listOf(
                bookingMail("ticket", concert(start, number), domain),
                bookingMail("off", concert(start, cancelled), other).copy(receivedAt = "2027-01-05T12:00:00Z"),
            )
        val read = records.read(cache, "ada", mails)
        return datesThatCount(read.mapKeys { MessageKey("ada", it.key) }, emptyMap()).keys.map { it.emailId }.toSet()
    }

    @Test
    fun aCancellationFromAnotherSubdomainTakesTheDateBack() =
        runTest {
            assertEquals(emptySet(), dated("airline.ch", "info.airline.ch"))
        }

    @Test
    fun twoShopsOnOnePlatformStayApart() =
        runTest {
            assertEquals(setOf("ticket"), dated("shop-a.platform.example.com", "shop-b.platform.example.com"))
        }
}
