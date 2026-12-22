package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class DatesThatCountScaleTest {
    private fun timed(records: Map<MessageKey, DateRecord>) = measureTime { datesThatCount(records, emptyMap()) }

    private fun tenThousand(record: (Int) -> DateRecord) = (1..10_000).associate { mailOf("m$it") to record(it) }

    @Test
    fun tenThousandMailsOfOneBookingTakeUnderASecond() {
        val same = tenThousand { record(it.toLong(), leg(12)) }
        val moving = tenThousand { record(it.toLong(), leg(1 + it % 28, hour = it % 24)) }
        val oneLegStays = tenThousand { record(it.toLong(), leg(1), leg(2 + it % 27, hour = it % 24)) }
        val calling = tenThousand { record(it.toLong(), leg(1 + it % 28), calls = listOf(off(1 + (it + 1) % 28))) }

        listOf(same, moving, oneLegStays, calling).forEach { records ->
            val taken = timed(records)
            assertTrue(taken < 1.seconds, "took $taken")
        }
    }

    /** The rules of the plan as written: each mail against every later one. */
    private fun plainly(records: Map<MessageKey, DateRecord>): Map<MessageKey, List<MailDate>> =
        records
            .mapValues { (key, record) ->
                record.found.dates.filterNot { date ->
                    val booking = date.booking ?: return@filterNot false
                    val own =
                        record.found.dates
                            .filter { it.booking == booking }
                            .map { it.day to it.time }
                            .toSet()
                    records.any { (other, later) ->
                        other.loginId == key.loginId &&
                            later.sender == record.sender &&
                            later.arrived > record.arrived &&
                            takes(later, booking, own, date)
                    }
                }
            }.filterValues { it.isNotEmpty() }

    private fun takes(
        later: DateRecord,
        booking: String,
        own: Set<Pair<LocalDate, LocalTime?>>,
        date: MailDate,
    ): Boolean {
        val given =
            later.found.dates
                .filter { it.booking == booking }
                .map { it.day to it.time }
        if ((date.day to date.time) in given) return false
        val moved = given.any { it !in own }
        val ownDays = own.map { it.first }
        val calledOff =
            later.found.calledOff
                .filter { it.booking == booking }
                .any { call -> call.day == null || call.day !in ownDays || call.day == date.day }
        return moved || calledOff
    }

    @Test
    fun theSweepAgreesWithTheRulesOnRandomMail() {
        val random = Random(20_270_104)
        repeat(3_000) { round ->
            val records =
                (0..random.nextInt(1, 7)).associate { index ->
                    val dates =
                        List(random.nextInt(0, 4)) {
                            leg(
                                random.nextInt(1, 5),
                                listOf(8, 9, null).random(random),
                                listOf("K1", "K2", null).random(random),
                            )
                        }.distinct()
                    val calls =
                        List(random.nextInt(0, 3)) {
                            off(listOf(1, 2, 3, 9, null).random(random), listOf("K1", "K2").random(random))
                        }
                    mailOf("m$index", listOf("ada", "ada", "bob").random(random)) to
                        record(random.nextLong(0, 5), *dates.toTypedArray(), calls = calls, sender = RAIL)
                }
            assertEquals(plainly(records), datesThatCount(records, emptyMap()), "round $round: $records")
        }
    }
}
