package com.otusfoss.mail.feature.notifications.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.mail.feature.notifications.domain.InstantPush
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviewStore
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import com.otusfoss.mail.feature.notifications.domain.PushDeliveryStatus
import com.otusfoss.mail.feature.notifications.domain.PushDistributor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationSettingsStateTest {
    private val ntfy = PushDistributor("io.heckel.ntfy", "ntfy")
    private val google = PushDistributor("google", "Google Play services", isGoogle = true)
    private val push = Push(listOf(ntfy, google))

    private fun TestScope.suggesting(distributor: PushDistributor): NotificationSettingsState =
        NotificationSettingsState(push, this).apply { suggest(distributor) }

    @Test
    fun aSuggestionShowsAsChosenWithoutUsingIt() =
        runTest {
            val state = suggesting(ntfy)
            advanceUntilIdle()
            assertEquals(ntfy, state.shown)
            assertNull(state.current)
            assertEquals(emptyList(), push.used)
        }

    @Test
    fun usingTheSuggestionUsesItOnce() =
        runTest {
            val state = suggesting(ntfy)
            state.useSuggestion()
            state.useSuggestion()
            advanceUntilIdle()
            assertEquals(listOf<PushDistributor?>(ntfy), push.used)
            assertEquals(ntfy, state.current)
        }

    @Test
    fun tappingAnotherChoiceUsesThatOne() =
        runTest {
            val state = suggesting(ntfy)
            state.choose(google)
            state.useSuggestion()
            advanceUntilIdle()
            assertEquals(listOf<PushDistributor?>(google), push.used)
            assertEquals(google, state.shown)
        }

    @Test
    fun tappingOffKeepsTheSuggestionUnused() =
        runTest {
            val state = suggesting(ntfy)
            state.choose(null)
            state.suggest(ntfy)
            state.useSuggestion()
            advanceUntilIdle()
            assertEquals(listOf<PushDistributor?>(null), push.used)
            assertNull(state.shown)
        }

    @Test
    fun aSavedServiceIsNotReplacedByTheSuggestion() =
        runTest {
            push.saved = google
            val state = suggesting(ntfy)
            advanceUntilIdle()
            state.useSuggestion()
            advanceUntilIdle()
            assertEquals(emptyList(), push.used)
            assertEquals(google, state.shown)
        }

    @Test
    fun oldAddressChoicesWaitUntilEveryAccountsAddressesAreKnown() =
        runTest {
            var saved = PreviewChoices(unclaimed = mapOf("sales@example.org" to NotificationPreviews.Hidden))
            val store =
                object : NotificationPreviewStore {
                    override fun read() = saved

                    override fun write(choices: PreviewChoices) {
                        saved = choices
                    }
                }
            val asking = ConnectedAccount("work", "Work", "ada", "example.org", addressesMissing = true)
            var accounts by mutableStateOf(listOf(asking))
            NotificationSettingsState(push, backgroundScope, store) { accounts }
            runCurrent()
            assertEquals(setOf("sales@example.org"), saved.unclaimed.keys, "Its login may still list it")
            accounts = listOf(asking.copy(emailAddresses = listOf("sales@example.org"), addressesMissing = false))
            Snapshot.sendApplyNotifications()
            runCurrent()
            assertEquals(NotificationPreviews.Hidden, saved.forAddress("work", "sales@example.org"))
        }

    @Test
    fun aRemovedAccountsChoicesDoNotComeBackWithTheNextOne() =
        runTest {
            var saved = PreviewChoices(logins = mapOf("work" to NotificationPreviews.Device))
            val store =
                object : NotificationPreviewStore {
                    override fun read() = saved

                    override fun write(choices: PreviewChoices) {
                        saved = choices
                    }
                }
            val state = NotificationSettingsState(push, backgroundScope, store)
            // Removing the account drops its choice from the store.
            saved = PreviewChoices()
            state.choosePreviews { it.copy(all = NotificationPreviews.Hidden) }
            assertEquals(PreviewChoices(all = NotificationPreviews.Hidden), saved)
        }

    @Test
    fun theSheetNamesTheWildcardAnAddressFollows() {
        val accounts =
            listOf(
                ConnectedAccount("work", "Work", "ada", "example.org", listOf("*@Example.org", "ruby@example.org")),
            )
        val ruby = PreviewTarget.Address("ruby@example.org", "work")
        val wildcard = PreviewTarget.Address("*@Example.org", "work")
        val followed = PreviewChoices().withAddress("work", "*@Example.org", NotificationPreviews.Hidden)

        assertEquals("Same as account", PreviewChoices().sameLabel(ruby, accounts))
        assertEquals("Same as *@Example.org", followed.sameLabel(ruby, accounts))
        assertEquals("Same as account", followed.sameLabel(wildcard, accounts), "It cannot follow itself")
        assertEquals("Same as account", followed.sameLabel(PreviewTarget.Address("ruby@other.test", "work"), accounts))
    }

    /** Records each service [use] receives. */
    private class Push(
        private val installed: List<PushDistributor>,
    ) : InstantPush {
        val used = mutableListOf<PushDistributor?>()
        var saved: PushDistributor? = null

        override suspend fun distributors() = installed

        override suspend fun current() = saved

        override suspend fun use(distributor: PushDistributor?) {
            used += distributor
            saved = distributor
        }

        override suspend fun statuses() = emptyMap<String, PushDeliveryStatus>()

        override suspend fun forget(loginId: String) = Unit
    }
}
