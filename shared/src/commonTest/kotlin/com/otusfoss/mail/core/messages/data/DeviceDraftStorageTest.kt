package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.WaitingDraftStore
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceDraftStorageTest {
    private val server = FakeDraftServer().apply { failure = MailFailure.Unreachable }
    private val full =
        object : InMemoryStringMapStore() {
            override fun commit(values: Map<String, String>) = false
        }
    private val drafts = DeviceDrafts(server, DeviceStore(full, WaitingDraftStore), io = Dispatchers.Unconfined)
    private val hello = Draft("ada", subject = "Hello")

    @Test
    fun anOfflineSaveTheDeviceCannotStoreFails() =
        runTest {
            assertTrue(drafts.save(hello).isFailure)
            assertEquals(emptyList(), drafts.list.waiting("ada"))
        }

    @Test
    fun whatAClosingPageHandsOverStillWaitsWhileTheProcessLives() =
        runTest {
            val id = drafts.keep(hello)

            assertEquals(listOf(id), drafts.list.waiting("ada").map { it.id })
        }
}
