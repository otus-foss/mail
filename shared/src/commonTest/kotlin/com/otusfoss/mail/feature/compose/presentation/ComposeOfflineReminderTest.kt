package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.data.DeviceDrafts
import com.otusfoss.mail.core.messages.data.FakeDraftServer
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.WaitingDraftStore
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Remind me about drafts saved offline or refused, and what the device keeps of a refused one. */
@OptIn(ExperimentalCoroutinesApi::class)
class ComposeOfflineReminderTest {
    private val server = FakeDraftServer().apply { failure = MailFailure.Unreachable }
    private val drafts =
        DeviceDrafts(server, DeviceStore(InMemoryStringMapStore(), WaitingDraftStore), io = Dispatchers.Unconfined)

    private suspend fun ComposeState.reminded(): MessageKey {
        val mails = mutableListOf<MessageKey>()
        withSaved { mails += it }
        return mails.single()
    }

    @Test
    fun theReminderNamesTheCopyTheServerHasNow() =
        runTest {
            val state = state()
            state.edit { it.copy(body = "Hello") }
            assertTrue(isDeviceDraftId(state.reminded().emailId))

            server.failure = null
            drafts.flush()
            val saves = server.saves.size
            assertEquals(MessageKey("ada", "e1"), state.reminded())
            assertEquals(saves, server.saves.size, "Nothing new to save")
        }

    @Test
    fun aRefusedSaveSetsNoReminderOnTheOlderCopy() =
        runTest {
            server.failure = null
            val state = state()
            state.edit { it.copy(body = "Hello") }
            state.reminded()

            server.failure = MailFailure.NotPermitted
            state.edit { it.copy(body = "Hello again") }
            val mails = mutableListOf<MessageKey>()
            state.withSaved { mails += it }
            assertEquals(emptyList(), mails)
        }

    @Test
    fun leavingWhileTheServerRefusesTheSaveKeepsTheTextOnTheDevice() =
        runTest {
            server.failure = MailFailure.ServerProblem
            val state = state()
            state.edit { it.copy(subject = "Final terms") }
            state.close()
            runCurrent()
            assertEquals(listOf("Final terms"), drafts.list.waiting("ada").map { it.draft.subject })

            // A change that comes after the page closed, as a late upload, replaces the kept draft.
            server.failure = null
            state.edit { it.copy(body = "PS") }
            state.withSaved()
            assertEquals(emptyList(), drafts.list.waiting("ada"))
        }

    private fun TestScope.state() =
        ComposeState(
            ComposeServices(drafts, { _, _ -> emptyList() }),
            backgroundScope,
            ComposeRequest.New(),
            ComposeOrigin("ada", listOf(ComposeAccount("ada", "Ada")), listOf("ada@example.org")),
        )
}
