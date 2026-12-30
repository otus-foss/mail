package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** A source whose only answer is what [load] gives for the scope asked for. */
internal fun mailSourceOf(load: suspend (MailScope) -> InboxSnapshot): MailSource =
    object : MailSource {
        override suspend fun messages(scope: MailScope) = load(scope)
    }

/** The avatar of the one row the feed shows. */
internal val InboxFeedState.senderAvatar: ResolvedAvatar?
    get() = messages.single().sender.avatar

internal fun feedMessage(id: String) =
    MailMessage(
        id,
        MailSender("Ada", "ada@example.org"),
        "Subject $id",
        "Body",
        ReceivedAt("2026-10-01", "12:00"),
        MailLocation("Inbox", "Ada", mailboxRole = MailboxRole.Inbox),
    )

/**
 * A source whose server loads, device reads, next pages, and searches each wait for the test to answer them,
 * so a test decides which finishes first. Like a request already sent, each one finishes even when
 * its load is replaced, so tests answer every one.
 */
internal class GatedSource : MailSource {
    val loads = mutableListOf<CompletableDeferred<InboxSnapshot>>()
    val cachedReads = mutableListOf<CompletableDeferred<InboxSnapshot>>()
    val pages = mutableListOf<CompletableDeferred<InboxSnapshot>>()

    var accounts = 2

    val searches = mutableListOf<CompletableDeferred<InboxSnapshot>>()

    /** What each search asked for, and how many rows of it. */
    val searched = mutableListOf<Pair<InboxSearch, Int>>()

    override val accountCount: suspend (MailScope) -> Int = { accounts }

    override suspend fun messages(scope: MailScope): InboxSnapshot = answer(loads)

    override suspend fun search(
        scope: MailScope,
        query: MailQuery,
        search: InboxSearch,
        limit: Int,
    ): InboxSnapshot {
        searched += search to limit
        return answer(searches)
    }

    /** Which shown messages a filter keeps at once; null, as for a source that cannot tell. */
    var narrowing: (List<MailMessage>) -> List<MailMessage>? = { null }

    override fun narrowed(
        shown: List<MailMessage>,
        query: MailQuery,
    ): List<MailMessage>? = narrowing(shown)

    override suspend fun cached(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = answer(cachedReads)

    override suspend fun more(
        scope: MailScope,
        query: MailQuery,
    ): InboxSnapshot = answer(pages)

    private var done = false

    /** Answers every request still waiting, and later ones at once, so a test about something else can end. */
    fun answerRest() {
        done = true
        (loads + cachedReads + pages + searches).forEach { it.complete(InboxSnapshot(emptyList())) }
    }

    private suspend fun answer(into: MutableList<CompletableDeferred<InboxSnapshot>>): InboxSnapshot {
        val answer = CompletableDeferred<InboxSnapshot>()
        into += answer
        if (done) answer.complete(InboxSnapshot(emptyList()))
        return withContext(NonCancellable) { answer.await() }
    }
}

internal fun snapshot(
    vararg ids: String,
    hasMore: Boolean = false,
) = InboxSnapshot(ids.map(::feedMessage), hasMore = hasMore)
