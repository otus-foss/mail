package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.avatar.AvatarCacheConfig
import com.otusfoss.core.avatar.AvatarCacheKey
import com.otusfoss.core.avatar.AvatarImage
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.StoredAvatar
import com.otusfoss.core.avatar.avatarOptions
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.presentation.avatar
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The saved avatars of a list's rows, read before the rows show. */
@OptIn(ExperimentalCoroutinesApi::class)
class RestoredAvatarsTest {
    @Test
    fun aLongListWaitsForTheUiThreadOnce() =
        runTest {
            val files = StandardTestDispatcher(testScheduler, "files")
            val ui = CountingDispatcher(StandardTestDispatcher(testScheduler, "ui"))
            val service = AvatarService(cacheConfig = AvatarCacheConfig(store = SavedPhotos(files)))
            val rows =
                (1..ROWS).map { n ->
                    feedMessage("m$n").copy(sender = MailSender("P$n", "p$n@example.org", "ada"))
                }

            val restored =
                async(ui) {
                    FeedAvatars(service, files).restored(rows, emptyList(), avatarOptions(websiteIcons = false))
                }.await()

            assertEquals(2, ui.dispatches, "One to start and one to come back")
            assertEquals(rows.map { it.id }, restored.map { it.id })
            assertEquals(
                rows.map { it.sender.address },
                restored.map {
                    it.sender.avatar
                        ?.image
                        ?.bytes
                        ?.decodeToString()
                },
            )
        }

    @Test
    fun aSenderWithoutASavedAvatarKeepsNone() =
        runTest {
            val row = feedMessage("m1")
            val restored =
                FeedAvatars(
                    AvatarService(),
                ).restored(listOf(row), emptyList(), avatarOptions(websiteIcons = false))
            assertNull(restored.single().sender.avatar)
        }

    private class CountingDispatcher(
        private val target: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        var dispatches = 0

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            dispatches++
            target.dispatch(context, block)
        }
    }

    /** A photo of every person, which holds their address, read on [files] as the file store does. */
    private class SavedPhotos(
        private val files: CoroutineContext,
    ) : AvatarStore {
        override suspend fun read(key: AvatarCacheKey): StoredAvatar =
            withContext(files) { StoredAvatar(AvatarImage(key.value.substringAfterLast(':').encodeToByteArray()), 1) }

        override suspend fun write(
            key: AvatarCacheKey,
            entry: StoredAvatar,
        ) = Unit

        override suspend fun clear() = Unit

        override suspend fun removeAccount(account: String) = Unit
    }

    private companion object {
        const val ROWS = 200
    }
}
