package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.avatar.AvatarImage
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.avatarOptions
import com.otusfoss.core.avatar.generatedAvatar
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.avatar
import com.otusfoss.mail.testing.photoSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Avatars that arrive together change the feed's list once. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedAvatarBatchTest {
    @Test
    fun avatarsThatArriveTogetherChangeTheListOnce() =
        runTest {
            val image = AvatarImage(byteArrayOf(3))
            val avatars = AvatarService(photoSource { _, _ -> image })
            var messages = listOf(message("ada"), message("grace"))
            var updates = 0
            FeedAvatars(avatars).resolve(messages, avatarOptions(websiteIcons = false), { true }) { edit ->
                updates++
                messages = messages.map(edit)
            }
            assertEquals(1, updates, "Both senders' images change the list in one go")
            assertTrue(messages.all { it.sender.avatar?.image === image })
        }

    @Test
    fun avatarsFromTheNetworkWithinTheWindowChangeTheListOnceAndLaterOnesAgain() =
        runTest {
            val image = AvatarImage(byteArrayOf(5))
            val arrivals = mapOf("ada" to 0L, "grace" to 50L, "hedy" to 150L, "joan" to 500L)
            val avatars =
                AvatarService(
                    photoSource {
                        request,
                        _,
                        ->
                        image.also { delay(arrivals.getValue(request.name) - testScheduler.currentTime) }
                    },
                )
            var messages = arrivals.keys.map(::message)
            val updates = mutableListOf<Long>()
            FeedAvatars(avatars).resolve(messages, avatarOptions(websiteIcons = false), { true }) { edit ->
                updates += testScheduler.currentTime
                messages = messages.map(edit)
            }
            assertEquals(
                listOf(200L, 500L),
                updates,
                "The first three join one change; the last applies once all are done",
            )
            assertTrue(messages.all { it.sender.avatar?.image === image })
        }

    @Test
    fun avatarsForALoadThatIsNoLongerShownChangeNothing() =
        runTest {
            val avatars = AvatarService(photoSource { _, _ -> AvatarImage(byteArrayOf(4)) })
            var updates = 0
            FeedAvatars(avatars).resolve(listOf(message("ada")), avatarOptions(websiteIcons = false), { false }) {
                updates++
            }
            assertEquals(0, updates)
        }

    @Test
    fun anAccountsOwnAddressAsSenderGetsBothAvatarsInOneChange() =
        runTest {
            val own = AvatarImage(byteArrayOf(6))
            val other = AvatarImage(byteArrayOf(7))
            val location = MailLocation("Inbox", "Work", accountAddress = "me@example.org")
            val avatars =
                AvatarService(
                    photoSource {
                        request,
                        _,
                        ->
                        if (request.email.startsWith("me")) own else other
                    },
                )
            var messages = listOf(message("me"), message("ada")).map { it.copy(location = location) }
            var updates = 0
            FeedAvatars(avatars).resolve(messages, avatarOptions(websiteIcons = false), { true }) { edit ->
                updates++
                messages = messages.map(edit)
            }
            assertEquals(1, updates)
            assertEquals(listOf(own, other), messages.map { it.sender.avatar?.image })
            assertEquals(listOf(own, own), messages.map { it.location.accountAvatar?.image })
        }

    @Test
    fun theNewestResultForASenderAndAnAccountStays() =
        runTest {
            val location = MailLocation("Inbox", "Work", accountAddress = "me@example.org")
            var messages = listOf(message("ada").copy(location = location))
            val asked = messages
            val older = AvatarImage(byteArrayOf(1))
            val newer = AvatarImage(byteArrayOf(2))
            listOf(older to 100L, newer to 400L).forEach { (image, arrival) ->
                val avatars = AvatarService(photoSource { _, _ -> image.also { delay(arrival) } })
                launch {
                    FeedAvatars(avatars).resolve(asked, avatarOptions(websiteIcons = false), { true }) { edit ->
                        messages = messages.map(edit)
                    }
                }
            }
            testScheduler.advanceTimeBy(350)
            assertSame(
                older,
                messages
                    .single()
                    .sender.avatar
                    ?.image,
            )
            testScheduler.advanceUntilIdle()
            assertSame(
                newer,
                messages
                    .single()
                    .sender.avatar
                    ?.image,
            )
            assertSame(
                newer,
                messages
                    .single()
                    .location.accountAvatar
                    ?.image,
            )
        }

    @Test
    fun rowsWithoutANewAvatarStayTheSameObjects() =
        runTest {
            val avatars = AvatarService(photoSource { _, _ -> AvatarImage(byteArrayOf(8)) })
            val asked = message("ada")
            // Another login's mail and mail that passed DMARC look up apart, also from the same address.
            val others =
                listOf(
                    message("grace"),
                    asked.copy(sender = asked.sender.copy(accountKey = "home")),
                    asked.copy(sender = asked.sender.copy(brandDomain = "example.org")),
                )
            var messages = others + asked
            FeedAvatars(avatars).resolve(listOf(asked), avatarOptions(websiteIcons = false), { true }) { edit ->
                messages = messages.map(edit)
            }
            others.zip(messages).forEach { (before, after) -> assertSame(before, after) }
            assertNotNull(
                messages
                    .last()
                    .sender.avatar
                    ?.image,
            )
        }

    @Test
    fun aLoadCancelledInTheMiddleKeepsWhatItShowedAndChangesNothingMore() =
        runTest {
            val image = AvatarImage(byteArrayOf(9))
            val arrivals = mapOf("ada" to 0L, "grace" to 250L, "hedy" to 900L)
            val avatars =
                AvatarService(photoSource { request, _ -> image.also { delay(arrivals.getValue(request.name)) } })
            var messages = arrivals.keys.map(::message)
            val load =
                launch {
                    FeedAvatars(avatars).resolve(messages, avatarOptions(websiteIcons = false), { true }) { edit ->
                        messages = messages.map(edit)
                    }
                }
            // Ada's window closed at 200 ms; Grace's avatar waits in a window that never closes.
            testScheduler.advanceTimeBy(300)
            load.cancel()
            testScheduler.advanceUntilIdle()
            assertEquals(listOf(image, null, null), messages.map { it.sender.avatar?.image })
        }

    @Test
    fun aRowStaysTheSameObjectUntilItsPhotoOrItsAccountsPhotoChanges() =
        runTest {
            val location = MailLocation("Inbox", "Work", accountAddress = "me@example.org")
            var messages = listOf(message("ada").copy(location = location))
            var photo: ByteArray? = null

            suspend fun lookUp() {
                val avatars = AvatarService(photoSource { _, _ -> photo?.let { AvatarImage(it.copyOf()) } })
                FeedAvatars(avatars).resolve(messages, avatarOptions(websiteIcons = false), { true }) { edit ->
                    messages = messages.map(edit)
                }
            }

            // No photo yet, one that arrives late, another one, and none again.
            listOf(null, byteArrayOf(1), byteArrayOf(2), null).forEach { bytes ->
                photo = bytes
                lookUp()
                val row = messages.single()
                listOf(row.sender.avatar, row.location.accountAvatar)
                    .forEach { assertContentEquals(bytes, it?.image?.bytes) }
                lookUp()
                assertSame(row, messages.single(), "The same photos again change nothing")
            }
        }

    @Test
    fun onePersonUnderOtherNamesAndSpellingsKeepsEachRowsInitials() =
        runTest {
            val image = AvatarImage(byteArrayOf(10))
            val avatars = AvatarService(photoSource { _, _ -> image })
            val rows =
                listOf("Ada Lovelace" to "ada", "Countess Byron" to "ADA", "Ada Lovelace" to "Ada", "" to "ada")
                    .map { (name, local) ->
                        message("ada").copy(sender = MailSender(name, "$local@example.org", "work"))
                    }
            val expected = rows.map { generatedAvatar(it.sender.name, it.sender.address) }
            assertEquals(listOf("AL", "CB", "AL", "A"), expected.map { it.initials })

            var resolved = rows
            FeedAvatars(avatars).resolve(rows, avatarOptions(websiteIcons = false), { true }) { edit ->
                resolved = resolved.map(edit)
            }
            val restored = FeedAvatars(avatars).restored(rows, emptyList(), avatarOptions(websiteIcons = false))

            listOf(resolved, restored).forEach { list ->
                assertEquals(expected, list.map { it.sender.avatar?.fallback })
                assertTrue(list.all { it.sender.avatar?.image === image })
            }
        }

    private fun message(name: String) =
        MailMessage(
            name,
            MailSender(name, "$name@example.org", "work"),
            "Subject",
            "Body",
            ReceivedAt("2026-10-05", "09:00"),
            MailLocation("Inbox", "Work", mailboxRole = MailboxRole.Inbox),
        )
}
