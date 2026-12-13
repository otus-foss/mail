package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SenderNamesStateTest {
    private val lena = MailSender("lena", "lena@otus.test", "a1")
    private val toasts = ToastState()
    private val saved = mutableListOf<Pair<String, String>>()
    private var failing = false

    private fun TestScope.state() =
        SenderNamesState(
            FakeDrafts(listOf(lena)),
            { identity, name ->
                if (failing) {
                    Result.failure(IllegalStateException("forbidden"))
                } else {
                    Result.success(Unit).also { saved += identity.id to name }
                }
            },
            toasts,
            backgroundScope,
        ) { listOf("a1") }
            .apply { load() }
            .also { runCurrent() }

    @Test
    fun savingSendsTheTrimmedNameAndShowsIt() =
        runTest {
            val state = state()
            state.save(state.identities.single(), "  Lena Weber ")
            runCurrent()
            assertEquals(listOf("lena@otus.test" to "Lena Weber"), saved)
            assertEquals(
                "Lena Weber",
                state
                    .identities("a1")
                    .single()
                    .sender.name,
            )
            assertTrue(toasts.messages.isEmpty())
        }

    @Test
    fun aRefusedSavePutsTheOldNameBackAndSaysSo() =
        runTest {
            val state = state()
            failing = true
            state.save(state.identities.single(), "Lena Weber")
            runCurrent()
            assertEquals("lena", state.identities.single().name)
            assertEquals(listOf("Couldn't save the name"), toasts.messages.map { it.text })
        }

    @Test
    fun aClearedNameSendsAnEmptyOne() =
        runTest {
            val state = state()
            state.save(state.identities.single(), " ")
            runCurrent()
            assertEquals(listOf("lena@otus.test" to ""), saved)
            assertEquals("", state.identities.single().name)
        }
}
