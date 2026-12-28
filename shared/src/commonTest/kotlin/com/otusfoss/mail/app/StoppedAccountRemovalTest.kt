package com.otusfoss.mail.app

import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.EmailChangeStore
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.messages.domain.WaitingDraftStore
import com.otusfoss.mail.core.reminders.domain.ReminderStore
import com.otusfoss.mail.core.remoteimages.data.InMemoryRemoteImageCache
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.compose.domain.OutboxStore
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactStore
import com.otusfoss.mail.feature.folders.domain.FolderChangeStore
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** Only a removal that went through loses what never reached the server. */
class StoppedAccountRemovalTest {
    private val ada = ADA_LOGIN.id
    private val logins = InMemoryLoginStore().apply { save(ADA_LOGIN, "secret") }
    private var removal: Job? = null

    /** The screen that removes the account goes while its cached mail is erased. */
    private val cache =
        object : MailCache by InMemoryMailCache() {
            override suspend fun forget(loginId: String) {
                removal?.cancel()
            }
        }
    private val outbox = InMemoryStringMapStore()
    private val changes = DeviceStore(InMemoryStringMapStore(), EmailChangeStore)
    private val drafts = DeviceStore(InMemoryStringMapStore(), WaitingDraftStore)
    private val folders = DeviceStore(InMemoryStringMapStore(), FolderChangeStore)
    private val contacts = InMemoryStringMapStore()
    private val reminders = DeviceStore(InMemoryStringMapStore(), ReminderStore)
    private val images = InMemoryRemoteImageCache { true }
    private val patch = JsonObject(mapOf("name" to JsonPrimitive("Bills")))
    private val services =
        MailServices(
            logins,
            stores =
                MailDeviceStores(
                    folders = FolderStores(waiting = folders),
                    cache = cache,
                    contacts = DeviceStore(contacts, ContactStore),
                    waiting = WaitingStores(DeviceStore(outbox, OutboxStore), changes, drafts),
                    reminders = reminders,
                    images = ImageStores(cache = images),
                ),
        )

    private suspend fun TestScope.stopHalfway() {
        removal = launch(start = CoroutineStart.LAZY) { services.accounts.remove(ada) }
        removal?.join()
        assertTrue(logins.logins().any { it.id == ada }, "the account is still signed in")
    }

    @Test
    fun aMessageThatWaitsToGoStays() =
        runTest {
            services.outbox.add(Draft(ada, subject = "Lunch"), null, Clock.System.now() + 1.days)
            stopHalfway()
            assertEquals(listOf("Lunch"), OutboxStore.ENTRIES.of(outbox.saved)?.map { it.draft.subject })
        }

    @Test
    fun aMarkMadeOfflineStays() =
        runTest {
            val mark = mapOf(ada to mapOf("m1" to patch))
            changes.write(mark)
            stopHalfway()
            assertEquals(mark, changes.read())
        }

    @Test
    fun aDraftThatWaitsStays() =
        runTest {
            val waiting = mapOf("device-draft:1" to WaitingDraft("device-draft:1", Draft(ada, subject = "Lunch"), 1))
            drafts.write(waiting)
            stopHalfway()
            assertEquals(waiting, drafts.read())
        }

    @Test
    fun aFolderRenamedOfflineStays() =
        runTest {
            folders.write(mapOf(ada to listOf(patch)))
            stopHalfway()
            assertEquals(mapOf(ada to listOf(patch)), folders.read())
        }

    @Test
    fun aContactChangedOfflineStays() =
        runTest {
            val edits = listOf(ContactEdit.Delete("1", CardKey(ada, "a", "c1")))
            contacts.write(mapOf(ContactStore.EDITS.entry(edits)))
            stopHalfway()
            assertEquals(edits, ContactStore.EDITS.of(contacts.saved))
        }

    @Test
    fun aReminderStays() =
        runTest {
            val lunch = reminder("m1", Clock.System.now() + 1.days, loginId = ada)
            reminders.write(mapOf(lunch.mail to lunch))
            stopHalfway()
            assertEquals(mapOf(lunch.mail to lunch), reminders.read())
        }

    @Test
    fun relayImagesAreKeptAgain() =
        runTest {
            stopHalfway()
            assertTrue(images.write(ada, "https://images.example/a.png", CachedImage(byteArrayOf(1), ImageType.Png)))
        }

    @Test
    fun aFinishedRemovalDropsWhatWaits() =
        runTest {
            services.outbox.add(Draft(ada, subject = "Lunch"), null, Clock.System.now() + 1.days)
            changes.write(mapOf(ada to mapOf("m1" to patch)))
            drafts.write(mapOf("device-draft:1" to WaitingDraft("device-draft:1", Draft(ada), 1)))
            folders.write(mapOf(ada to listOf(patch)))
            contacts.write(mapOf(ContactStore.EDITS.entry(listOf(ContactEdit.Delete("1", CardKey(ada, "a", "c1"))))))

            services.accounts.remove(ada)

            assertEquals(0, services.outbox.unsentCount(ada))
            assertEquals(
                listOf(emptyMap(), emptyMap(), emptyMap()),
                listOf(changes.read(), drafts.read(), folders.read()),
            )
            assertEquals(emptyList(), ContactStore.EDITS.of(contacts.saved).orEmpty())
        }
}
