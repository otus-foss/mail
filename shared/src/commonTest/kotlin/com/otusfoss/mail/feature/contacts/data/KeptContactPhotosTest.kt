package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.Media
import com.otusfoss.core.jscontact.MediaKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.photo
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.InMemoryAvatarStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The device keeps the photos the server holds as blobs, so a later start does not download them. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeptContactPhotosTest {
    private val logins = InMemoryLoginStore().apply { save(ADA_LOGIN, "secret") }
    private val cache = InMemoryMailCache()
    private val files = InMemoryAvatarStore()
    private val server =
        FakeContactServer().apply {
            photos["b1"] = byteArrayOf(1, 2, 3, 4)
            photos["b2"] = byteArrayOf(5, 6, 7, 8)
            put("c1", "Ada", photoBlob = "b1")
        }

    /** The repository of a new process, which has only what the device keeps. */
    private fun start() = JmapContactRepository(server.connections(logins), cache, ContactPhotoStore(files))

    private suspend fun JmapContactRepository.photos(): List<ByteArray?> = load().cards.map { photoOf(it) }

    private suspend fun JmapContactRepository.photoOf(card: ContactCard) = card.card.photo?.let { photo(card.key, it) }

    private fun keptBlobs() =
        files.entries
            .filterValues { it.image != null }
            .keys
            .map { it.value.substringAfter(' ') }

    @Test
    fun aPhotoIsDownloadedOnceAcrossStarts() =
        runTest {
            repeat(3) { assertContentEquals(server.photos["b1"], start().photos().single()) }
            assertEquals(listOf("b1"), server.downloads)
        }

    @Test
    fun aKeptPhotoShowsOffline() =
        runTest {
            start().photos()
            server.down = true
            assertContentEquals(server.photos["b1"], start().photos().single())
        }

    @Test
    fun aChangedPhotoReplacesTheKeptOne() =
        runTest {
            start().photos()
            server.put("c1", "Ada", photoBlob = "b2")
            repeat(2) { assertContentEquals(server.photos["b2"], start().photos().single()) }
            assertEquals(listOf("b1", "b2"), server.downloads)
            assertEquals(listOf("b2"), keptBlobs())
        }

    @Test
    fun aRenamedContactKeepsItsPhoto() =
        runTest {
            start().photos()
            server.put("c1", "Ada Lovelace", photoBlob = "b1")
            start().photos()
            assertEquals(listOf("b1"), server.downloads)
        }

    @Test
    fun aDeletedContactTakesItsPhotoAlong() =
        runTest {
            server.put("c2", "Grace", photoBlob = "b2")
            start().photos()
            server.destroy("c1")
            start().photos()
            assertEquals(listOf("b2"), keptBlobs())
        }

    @Test
    fun aPhotoAnotherContactStillShowsStays() =
        runTest {
            server.put("c2", "Ada at work", photoBlob = "b1")
            start().photos()
            server.destroy("c1")
            start().photos()
            assertEquals(listOf("b1"), server.downloads)
        }

    @Test
    fun aDownloadThatDropsHalfwayKeepsNothingAndIsTriedAgain() =
        runTest {
            server.dropsDownloads = true
            assertNull(start().photos().single())
            assertEquals(emptyList(), keptBlobs())
            server.dropsDownloads = false
            assertContentEquals(server.photos["b1"], start().photos().single())
            assertEquals(listOf("b1", "b1"), server.downloads)
        }

    @Test
    fun aDownloadThatEndsAfterItsContactWasDeletedIsNotKept() =
        runTest {
            val photos = ContactPhotoStore(files)
            val key = contactPhotoKey("ada", "c1", "b1")
            val before = listOf(contactsWith(photoBlob = "b1"))
            val now = listOf(contactsWith(photoBlob = null))
            val answer = CompletableDeferred<ByteArray>()
            val shown = async { photos.photo(key) { answer.await() } }
            runCurrent()
            photos.dropUnused("ada", before, now)
            answer.complete(byteArrayOf(1))
            shown.await()
            assertEquals(emptyList(), keptBlobs())

            photos.dropUnused("ada", now, before)
            photos.photo(key) { byteArrayOf(1) }
            assertEquals(listOf("b1"), keptBlobs(), "A photo that is back on a card is kept again")
        }

    private fun contactsWith(photoBlob: String?): AccountContacts {
        val media = photoBlob?.let { mapOf("p" to Media(MediaKind.Photo, blobId = it, mediaType = "image/png")) }
        val account = ContactAccount("c1", "Ada", isShared = false, isReadOnly = false)
        return AccountContacts(account, books = emptyList(), cards = listOf(Card(id = "c1", media = media)))
    }

    @Test
    fun aDownloadThatEndsAfterTheAccountWasRemovedIsNotKept() =
        runTest {
            val photos = ContactPhotoStore(files)
            val answer = CompletableDeferred<ByteArray>()
            val shown = async { photos.photo(contactPhotoKey("ada", "c1", "b1")) { answer.await() } }
            runCurrent()
            photos.removing("ada")
            photos.removed("ada")
            answer.complete(byteArrayOf(1))
            assertContentEquals(byteArrayOf(1), shown.await())
            assertEquals(emptyList(), keptBlobs())
        }
}
