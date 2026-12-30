package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.Judgement
import com.otusfoss.mail.core.dates.domain.UNJUDGED
import com.otusfoss.mail.core.dates.domain.WordJudge
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which mails a judge is asked about, and what the records keep of its answers. */
@OptIn(ExperimentalCoroutinesApi::class)
class JudgedRecordsTest {
    private val cache = InMemoryMailCache()
    private val records = dateRecords(cache)
    private val judge = WordJudge()

    private fun friend(
        id: String = "m1",
        text: String = PARTY,
    ) = shopMail(id, text, subject = "Hello")

    private suspend fun read(
        email: EmailObject,
        judge: DateJudge? = this.judge,
    ): DateRecord = records.read(cache, "ada", listOf(email), judge).getValue(email.id)

    private fun DateRecord.days() = found.dates.map { "${it.kind} ${it.day}" }

    @Test
    fun aJudgeIsAskedOnlyWhereTheFinderReadsNoDate() =
        runTest {
            assertEquals(listOf("Event 2027-01-29"), read(friend()).days())
            assertEquals(1, judge.asked.size)

            assertEquals(listOf("Due 2027-01-29"), read(shopMail(text = "$BILL. $PARTY")).days())
            assertNull(read(shopMail(text = "$BILL. $PARTY")).judge)
            assertEquals(1, judge.asked.size)
        }

    @Test
    fun mailThatIsNobodysInParticularOrAlreadyClearIsNotJudged() =
        runTest {
            val invite = EmailBodyPart("2", "party.ics", "text/calendar", "b1", 900)
            val mails =
                mapOf(
                    "a sender nobody verified" to shopMail(text = PARTY, verified = false),
                    "a mailing list" to friend().copy(listId = "<news.example.ch>"),
                    "an invitation" to friend().copy(attachments = listOf(invite)),
                    "a sign-in code" to friend(text = "$CODE $PARTY"),
                    "a forward" to friend().copy(subject = "Fwd: Hello"),
                    "no day" to friend(text = "See you soon"),
                    "a day that is over" to friend(text = "Our party 3 January 2027 was lovely"),
                )

            mails.forEach { (name, email) -> assertNull(read(email).judge, name) }

            assertEquals(emptyList(), judge.asked)
        }

    @Test
    fun theDaysOfOldMailAreOverSoItIsNotJudged() =
        runTest {
            val old = friend(text = "Our party 20 December 2026").copy(receivedAt = "2026-12-01T12:00:00Z")

            assertNull(read(old).judge)
            assertEquals(emptyList(), judge.asked)
        }

    @Test
    fun daysLeftOpenAreJudgedLaterAndOnlyOnce() =
        runTest {
            cache.saveBodies(friend("party"), friend("none", "We left on 29 January 2027"), shopMail("bill"))
            records.readMissing("ada") {}
            assertEquals(
                mapOf("party" to UNJUDGED, "none" to UNJUDGED, "bill" to null),
                cache.records().mapValues { it.value.judge },
            )

            records.readMissing("ada", judge) {}
            records.readMissing("ada", judge) {}

            assertEquals(2, judge.asked.size)
            assertEquals(mapOf("party" to 1, "none" to 1, "bill" to null), cache.records().mapValues { it.value.judge })
            assertEquals(listOf("Event 2027-01-29"), cache.records().getValue("party").days())
        }

    @Test
    fun anotherJudgeReadsTheMailAgain() =
        runTest {
            cache.saveBodies(friend(), shopMail("bill"))
            records.readMissing("ada", judge) {}
            val next = WordJudge(version = 2)

            records.readMissing("ada", next) {}

            assertEquals(1, next.asked.size)
            assertEquals(2, cache.records().getValue("m1").judge)
        }

    @Test
    fun openingAJudgedMailKeepsWhatTheJudgeFound() =
        runTest {
            val judged = read(friend())

            assertEquals(judged, read(friend(), judge = null))
        }

    @Test
    fun withoutItsJudgeARecordIsWhatTheFinderLeft() =
        runTest {
            val left = read(friend(), judge = null)

            assertEquals(left, read(friend()).withoutJudge())
            assertEquals(left, left.withoutJudge())
            assertEquals(read(shopMail()), read(shopMail()).withoutJudge())
        }

    @Test
    fun aJudgeThatFailsLosesOnlyItsOwnDates() =
        runTest {
            val broken =
                object : DateJudge {
                    override val version = 1

                    override fun judge(text: String): List<Judgement?> = error("broken")
                }

            assertEquals(emptyList(), read(friend(), broken).days())
            assertEquals(1, read(friend(), broken).judge, "it would fail again")
        }

    @Test
    fun whatIsJudgedStaysWhenTheWorkIsCutAfterIt() =
        runTest {
            cache.saveBodies(friend("m1"), friend("m2"), friend("m3"))
            val first = CompletableDeferred<Unit>()
            val work =
                launch {
                    records.readMissing("ada", judge) {
                        first.complete(Unit)
                        CompletableDeferred<Unit>().await()
                    }
                }
            first.await()

            work.cancel()
            runCurrent()

            assertEquals(1, cache.records().size, "each mail is a step of its own")
        }

    private companion object {
        const val PARTY = "Come to our party 29 January 2027"
    }
}
