package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.STALWART_SESSION
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Senders on no contact card cost one request for all of them, and every contact shows as soon as before. */
class SyncedContactAvatarsTest {
    private val senders = List(50) { "sender$it@example.org" }

    @Test
    fun openingAgainAsksOnceForAllSendersWhoAreNoContacts() =
        runTest {
            val device = AvatarDevice(this, FakeCardSearch().apply { put("c1", "friend@example.org", PHOTO) })
            device.syncContacts()
            for (later in listOf(0.minutes, 6.minutes, 60.minutes)) {
                device.openAgain(after = later)
                assertEquals(1, device.requestsFor { senders.forEach { assertNull(photo(it)) } }, "After $later")
            }
            assertEquals(0, device.server.searches)
        }

    @Test
    fun beforeTheFirstContactSyncEachSenderIsSearchedFor() =
        runTest {
            val device = AvatarDevice(this, FakeCardSearch().apply { put("c1", senders[1], PHOTO) })
            assertEquals(listOf(null, PHOTO), device.photos(senders.take(2)))
            assertEquals(2, device.server.searches)
        }

    @Test
    fun aContactChangedOnAnotherDeviceShowsAtTheNextLookup() =
        runTest {
            val device = AvatarDevice(this, FakeCardSearch())
            device.syncContacts()
            val sender = senders.first()
            assertNull(device.photo(sender))

            device.server.put("c1", sender)
            device.pass(5.minutes)
            assertNull(device.photo(sender), "The new contact has no photo")

            device.server.put("c1", sender, PHOTO)
            device.pass(5.minutes)
            assertEquals(PHOTO, device.photo(sender), "The contact got a photo")

            device.server.put("c2", "Someone@Example.org", PHOTO)
            assertEquals(PHOTO, device.also { it.pass(10.seconds) }.photo("someone@example.org"), "A new sender")
        }

    @Test
    fun aContactChangedOnThisDeviceNeedsNoWait() =
        runTest {
            val device = AvatarDevice(this, FakeCardSearch())
            device.syncContacts()
            assertNull(device.photo(senders[0]))
            device.server.put("c1", senders[1], PHOTO)
            device.contacts.contactsChanged()
            assertEquals(PHOTO, device.photo(senders[1]))
        }

    @Test
    fun aDeletedContactIsNotSearchedForAgain() =
        runTest {
            val device = AvatarDevice(this, FakeCardSearch().apply { put("c1", senders[0]) })
            device.syncContacts()
            assertNull(device.photo(senders[0]))
            val searches = device.server.searches
            device.server.destroy("c1")
            device.pass(5.minutes)
            // Another sender's lookup learns of the deletion.
            device.photo(senders[1])
            assertNull(device.photo(senders[0]))
            assertEquals(searches, device.server.searches)
        }

    @Test
    fun aCopyThatMissesACardIsNotTrusted() =
        runTest {
            val server = FakeCardSearch().apply { put("c1", senders[0]) }
            server.put("c2", senders[1], PHOTO)
            server.skipped = setOf("c2")
            val device = AvatarDevice(this, server)
            device.syncContacts()
            assertEquals(listOf(null, PHOTO), device.photos(senders.take(2)))
        }

    @Test
    fun aServerThatCannotTellChangesOrCountsIsSearchedAndAskedOnceInFiveMinutes() =
        runTest {
            val refusals = listOf<FakeCardSearch.() -> Unit>({ forgotStates = true }, { countsCards = false })
            for (refuse in refusals) {
                val device = AvatarDevice(this, FakeCardSearch().apply { put("c1", senders[1], PHOTO) })
                device.syncContacts()
                device.server.refuse()
                assertEquals(null, device.photo(senders[0]))
                assertEquals(PHOTO, device.photo(senders[1]))
                device.pass(1.minutes)
                assertEquals(1, device.requestsFor { photo(senders[2]) }, "Only the search")
            }
        }

    @Test
    fun offlineNothingIsAnsweredFromTheOldCopy() =
        runTest {
            val device = AvatarDevice(this, FakeCardSearch())
            device.syncContacts()
            device.server.put("c1", senders[0], PHOTO)
            device.server.down = true
            assertNull(device.photo(senders[0]))
            device.server.down = false
            device.pass(10.seconds)
            assertEquals(PHOTO, device.photo(senders[0]), "A lookup without an answer is no miss")
        }

    @Test
    fun aConnectionThatDropsHalfwayLeavesNoFalseMisses() =
        runTest {
            val device = AvatarDevice(this, FakeCardSearch())
            device.syncContacts()
            senders.forEachIndexed { index, sender -> device.server.put("c$index", sender, PHOTO) }
            device.server.answersLeft = 20
            device.photos(senders)
            device.server.answersLeft = Int.MAX_VALUE
            device.pass(10.seconds)
            assertEquals(List(senders.size) { PHOTO }, device.photos(senders))
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aHangingConnectionHoldsUpOneCheckNotEverySender() =
        runTest {
            val took =
                listOf(false, true).map { searchesAll ->
                    val device = AvatarDevice(this, FakeCardSearch(), searchesAll = searchesAll)
                    device.syncContacts()
                    device.server.hangs = true
                    val started = testScheduler.currentTime
                    device.photos(senders.take(4))
                    testScheduler.currentTime - started
                }
            assertEquals(5_000, took[0] - took[1])
        }

    @Test
    fun aServerWithoutContactsIsNotAsked() =
        runTest {
            val device = AvatarDevice(this, FakeCardSearch(STALWART_SESSION))
            device.syncContacts()
            assertEquals(0, device.requestsFor { senders.forEach { assertNull(photo(it)) } })
        }

    @Test
    fun eachAccountUsesItsOwnContacts() =
        runTest {
            val bob = ADA_LOGIN.copy(id = "bob")
            val device = AvatarDevice(this, FakeCardSearch(), listOf(ADA_LOGIN, bob))
            device.syncContacts()
            assertEquals(1, device.requestsFor { photos(senders) })
            assertEquals(1, device.requestsFor { photos(senders, "bob") })
        }

    /** The same random changes, waits, restarts, and lookups on a device as it was before, which must show the same. */
    @Test
    fun showsWhatASearchForEachSenderShows() =
        runTest {
            repeat(40) { seed ->
                val random = Random(seed)
                val server = FakeCardSearch()
                val device = AvatarDevice(this, server)
                val before = AvatarDevice(this, server, searchesAll = true)
                val people = senders.take(6)
                repeat(40) { step ->
                    val person = random.nextInt(people.size)
                    when (random.nextInt(7)) {
                        0 -> server.put("c$person", people[person])
                        1 -> server.put("c$person", people[person], PHOTOS.random(random))
                        2 -> server.destroy("c$person")
                        3 -> server.put("d$person", people[person].uppercase(), PHOTOS.random(random))
                        4 -> device.syncContacts()
                        5 -> listOf(device, before).forEach { it.openAgain(0.minutes) }
                        else -> server.forgotStates = random.nextInt(4) == 0
                    }
                    val wait = listOf(10.seconds, 2.minutes, 6.minutes).random(random)
                    val asked = people.shuffled(random).take(random.nextInt(people.size + 1))
                    val shown = listOf(device, before).map { it.pass(wait).run { it.photos(asked) } }
                    assertEquals(shown[1], shown[0], "Seed $seed, step $step")
                }
            }
        }

    private companion object {
        const val PHOTO = "cGhvdG8="
        val PHOTOS = listOf(PHOTO, "b3RoZXI=")
    }
}
