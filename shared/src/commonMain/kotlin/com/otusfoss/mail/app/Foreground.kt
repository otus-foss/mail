package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.PeopleSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.read.data.AttachmentStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlin.time.Duration

/** What the user waits for now, so that work in the background can stay out of its way. */
internal class Foreground {
    data class Activity(
        val running: Int = 0,
        val listsLoaded: Int = 0,
        /** How many lists had loaded when the user last opened a mail; null before the first one. */
        val openedAt: Int? = null,
    ) {
        /** Whether no list has loaded since the user opened a mail, which can still be on screen. */
        val mayBeReading: Boolean get() = openedAt == listsLoaded
    }

    private val state = MutableStateFlow(Activity())

    val activity: StateFlow<Activity> = state.asStateFlow()

    /** Runs [work] that the user waits for. */
    suspend fun <T> during(work: suspend () -> T): T {
        state.update { it.copy(running = it.running + 1) }
        try {
            return work()
        } finally {
            state.update { it.copy(running = it.running - 1) }
        }
    }

    /** Like [during], for a list load: once it succeeds, background work has something new to follow. */
    suspend fun <T> list(load: suspend () -> T): T =
        during { load().also { state.update { it.copy(listsLoaded = it.listsLoaded + 1) } } }

    /** The [content] of a mail the user opens, which they wait for while it is collected. */
    fun <T> opened(content: Flow<T>): Flow<T> =
        flow {
            state.update { it.copy(openedAt = it.listsLoaded) }
            during { emitAll(content) }
        }

    /**
     * Runs [pass] after each list load, once the app is [shown] and nothing the user waits for has
     * run for [settle]. A load, an opened mail, or leaving the screen cancels a pass under way,
     * which runs again at the next quiet moment.
     */
    suspend fun whenQuiet(
        shown: Flow<Boolean>,
        settle: Duration,
        pass: suspend () -> Unit,
    ) {
        var covered = 0
        combine(shown, activity) { visible, now -> now.listsLoaded.takeIf { visible && now.running == 0 } }
            .distinctUntilChanged()
            .collectLatest { loads ->
                if (loads == null || loads == covered) return@collectLatest
                delay(settle)
                pass()
                covered = loads
            }
    }
}

/** This source, with every request to the server counted as something the user waits for. */
internal fun MailSource.watched(foreground: Foreground): MailSource {
    val source = this
    return object : MailSource by source {
        override suspend fun messages(scope: MailScope): InboxSnapshot = foreground.list { source.messages(scope) }

        override suspend fun messages(
            scope: MailScope,
            query: MailQuery,
        ): InboxSnapshot = foreground.list { source.messages(scope, query) }

        override suspend fun more(
            scope: MailScope,
            query: MailQuery,
        ): InboxSnapshot = foreground.during { source.more(scope, query) }

        override suspend fun search(
            scope: MailScope,
            query: MailQuery,
            search: InboxSearch,
            limit: Int,
        ): InboxSnapshot = foreground.during { source.search(scope, query, search, limit) }

        override suspend fun count(
            scope: MailScope,
            query: MailQuery,
        ): Long? = foreground.during { source.count(scope, query) }
    }
}

/** This search, counted as something the user waits for. */
internal fun PeopleSearch.watched(foreground: Foreground): PeopleSearch =
    PeopleSearch { field, text, logins -> foreground.during { find(field, text, logins) } }

/** These downloads, counted as something the user waits for. */
internal fun AttachmentStream.watched(foreground: Foreground): AttachmentStream =
    AttachmentStream { message, file, receive -> foreground.during { stream(message, file, receive) } }
