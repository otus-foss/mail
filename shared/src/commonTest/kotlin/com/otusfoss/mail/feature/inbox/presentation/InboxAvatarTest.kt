package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.avatar.AvatarCacheConfig
import com.otusfoss.core.avatar.AvatarCacheKey
import com.otusfoss.core.avatar.AvatarImage
import com.otusfoss.core.avatar.AvatarImageLoader
import com.otusfoss.core.avatar.AvatarOrigin
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.StoredAvatar
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.pictured
import com.otusfoss.mail.core.messages.presentation.avatar
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.testing.RUBY
import com.otusfoss.mail.testing.photoSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class InboxAvatarTest {
    @Test
    fun missingContactAutomaticallyUsesTheDomainIconInMail() =
        runTest {
            val image = AvatarImage(byteArrayOf(1))
            val urls = mutableListOf<String>()
            val asked = mutableListOf<Boolean>()
            val avatars =
                AvatarService(
                    photoSource { _, external ->
                        asked += external
                        null
                    },
                    AvatarImageLoader {
                        urls += it
                        image
                    },
                )
            val source = mailSourceOf { InboxSnapshot(listOf(message("one"))) }
            val feed = InboxFeedState(source, this, avatars)
            feed.refresh()
            testScheduler.advanceUntilIdle()
            assertEquals(listOf(true), asked, "contact photos may load from the web")
            assertEquals(listOf("https://example.org/apple-touch-icon.png"), urls)
            assertSame(image, feed.senderAvatar?.image)
            assertEquals(AvatarOrigin.Domain, feed.senderAvatar?.origin)
        }

    @Test
    fun inboxAppearsBeforePhotosAndRepeatedSendersShareTheResolvedImage() =
        runTest {
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val image = AvatarImage(byteArrayOf(1))
            var calls = 0
            val avatars =
                AvatarService(
                    photoSource { _, _ ->
                        calls++
                        entered.complete(Unit)
                        release.await()
                        image
                    },
                )
            val messages = listOf(message("one"), message("two"))
            val source = mailSourceOf { InboxSnapshot(messages) }
            val feed = InboxFeedState(source, this, avatars)
            feed.refresh()
            entered.await()
            assertEquals(messages, feed.messages)
            assertFalse(feed.loading)
            assertNull(
                feed.messages
                    .first()
                    .sender.avatar,
            )
            release.complete(Unit)
            testScheduler.advanceUntilIdle()
            assertEquals(1, calls)
            feed.messages.forEach { assertSame(image, it.sender.avatar?.image) }
        }

    @Test
    fun refreshKeepsImagesAndNewSendersAtAKnownDomainAppearWithItsCachedIcon() =
        runTest {
            val image = AvatarImage(byteArrayOf(1))
            val release = CompletableDeferred<Unit>()
            var contactCalls = 0
            var iconCalls = 0
            val avatars =
                AvatarService(
                    photoSource { sender, _ ->
                        contactCalls++
                        if (sender.email.startsWith("new")) release.await()
                        null
                    },
                    AvatarImageLoader {
                        iconCalls++
                        image
                    },
                )
            var incoming = listOf(message("one"))
            val source = mailSourceOf { InboxSnapshot(incoming) }
            val feed = InboxFeedState(source, this, avatars)
            feed.refresh()
            testScheduler.advanceUntilIdle()
            incoming =
                listOf(
                    message("one").copy(sender = MailSender("Augusta Ada", "ADA@example.org", "work")),
                    message("two").copy(sender = MailSender("New Person", "new@example.org", "work")),
                )
            feed.refresh()
            testScheduler.advanceUntilIdle()
            // The new sender's contact lookup is pending; both rows already have the cached domain image.
            assertFalse(feed.loading)
            feed.messages.forEach { assertSame(image, it.sender.avatar?.image) }
            assertEquals(
                "AA",
                feed.messages
                    .first()
                    .sender.avatar
                    ?.fallback
                    ?.initials,
            )
            assertEquals(2, contactCalls)
            assertEquals(1, iconCalls)
            release.complete(Unit)
            testScheduler.advanceUntilIdle()
            feed.refresh()
            testScheduler.advanceUntilIdle()
            assertEquals(2, contactCalls)
            assertEquals(1, iconCalls)
            feed.messages.forEach { assertSame(image, it.sender.avatar?.image) }
        }

    @Test
    fun restoringEvictedBytesRetainsTheDisplayedImageAndAvoidsAnotherDecode() =
        runTest {
            val entries = mutableMapOf<AvatarCacheKey, StoredAvatar>()
            val store =
                object : AvatarStore {
                    override suspend fun read(key: AvatarCacheKey): StoredAvatar? =
                        entries[key]?.let {
                            it.copy(
                                image =
                                    it.image
                                        ?.bytes
                                        ?.copyOf()
                                        ?.let(::AvatarImage),
                            )
                        }

                    override suspend fun write(
                        key: AvatarCacheKey,
                        entry: StoredAvatar,
                    ) {
                        entries[key] = entry
                    }

                    override suspend fun clear() {
                        entries.clear()
                    }

                    override suspend fun removeAccount(account: String) {
                        entries.keys.removeAll { it.account == account }
                    }
                }
            var iconCalls = 0
            val avatars =
                AvatarService(
                    images =
                        AvatarImageLoader {
                            iconCalls++
                            AvatarImage(byteArrayOf(1, 2, 3))
                        },
                    cacheConfig = AvatarCacheConfig(maxEntries = 1, store = store),
                )
            val source = mailSourceOf { InboxSnapshot(listOf(message("one"))) }
            val feed = InboxFeedState(source, this, avatars)
            feed.refresh()
            testScheduler.advanceUntilIdle()
            val original = feed.senderAvatar?.image
            feed.refresh()
            testScheduler.advanceUntilIdle()
            assertSame(original, feed.senderAvatar?.image)
            assertEquals(1, iconCalls)
        }

    @Test
    fun accountAddressResolvesItsOwnAvatarForEveryMessageInTheAccount() =
        runTest {
            val image = AvatarImage(byteArrayOf(2))
            val avatars =
                AvatarService(
                    photoSource { request, _ -> image.takeIf { request.email == "me@work.example" } },
                )
            val location =
                MailLocation("Inbox", "Work", accountAddress = "me@work.example", mailboxRole = MailboxRole.Inbox)
            val source =
                mailSourceOf {
                    InboxSnapshot(listOf(message("one"), message("two")).map { it.copy(location = location) })
                }
            val feed = InboxFeedState(source, this, avatars)
            feed.refresh()
            testScheduler.advanceUntilIdle()
            assertTrue(feed.messages.all { it.location.accountAvatar?.image === image })
        }

    @Test
    fun mailWithoutAReplyShowsThePictureOfWhoDidNotReply() =
        runTest {
            val image = AvatarImage(byteArrayOf(1))
            val avatars = AvatarService(photoSource { request, _ -> image.takeIf { request.email == RUBY.address } })
            val returned = message("one").copy(awaited = RUBY)
            val feed = InboxFeedState(mailSourceOf { InboxSnapshot(listOf(returned)) }, this, avatars)
            feed.refresh()
            testScheduler.advanceUntilIdle()
            val row = feed.messages.single()
            assertSame(image, row.pictured.avatar?.image)
            assertNull(row.sender.avatar)
        }

    @Test
    fun mailThatFailedTheSenderCheckShowsNoPhotoAndTheSendersOtherMailKeepsIt() =
        runTest {
            val image = AvatarImage(byteArrayOf(1))
            val avatars = AvatarService(photoSource { _, _ -> image })
            val failed = message("failed").run { copy(sender = sender.copy(failedCheck = true)) }
            val source = mailSourceOf { InboxSnapshot(listOf(failed, message("good"))) }
            val feed = InboxFeedState(source, this, avatars)
            feed.refresh()
            testScheduler.advanceUntilIdle()
            val (spoofed, good) = feed.messages
            assertNull(spoofed.sender.avatar)
            assertSame(image, good.sender.avatar?.image)
        }

    private fun message(id: String) =
        MailMessage(
            id,
            MailSender("Ada Lovelace", "ada@example.org", "work"),
            "Subject",
            "Body",
            ReceivedAt("2026-10-05", "09:00"),
            MailLocation("Inbox", "Work", mailboxRole = MailboxRole.Inbox),
        )
}
