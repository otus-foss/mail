package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.core.messages.domain.isDated
import com.otusfoss.mail.core.messages.domain.threadKey
import com.otusfoss.mail.core.text.folded

/**
 * Loaded [messages] ready to search as the user types. They are sorted, and their text folded,
 * once for the list instead of on every keystroke, and the last answer is kept, because the list,
 * its bar, and the search room all ask for the same one.
 */
class SearchableMail(
    messages: List<MailMessage>,
) {
    private val searchable by lazy { messages.sortedWith(newestFirst).map(::SearchableMessage) }
    private var last: Pair<Triple<InboxSearch, InboxFilters, FoundMail?>, List<MailMessage>>? = null

    /**
     * The messages that match [search], in the order [filters] set, after the upcoming rows, which
     * come first and the soonest first; see [RowPlacement]. A search or a filter shows tickets as
     * they arrived, since only the list's own mail has them on top. All of its terms must match, and
     * each can match a different field. A conversation the server [found] for this search matches
     * too, even where the text the device holds does not show why. The [filters] the loaded data can
     * tell, such as Unread or Flagged, apply here too, so mail changed since it loaded and mail
     * from sources without a server follow them.
     */
    fun matching(
        search: InboxSearch,
        filters: InboxFilters = InboxFilters(),
        found: FoundMail? = null,
    ): List<MailMessage> {
        val asked = Triple(search, filters, found)
        last?.let { (key, matches) -> if (key == asked) return matches }
        val terms = search.terms.map { it.folded() }
        val onServer = found?.takeIf { it.appliesTo(search) }?.threads.orEmpty()
        val narrowed = search != InboxSearch() || filters.activeCount > 0
        val order = if (filters.sort == FilterSort.NewestFirst) newestFirst else newestFirst.reversed()
        return searchable
            .filter {
                it.message.meets(search) &&
                    it.message.passes(filters) &&
                    (it.holds(terms, search.field) || (onServer.isNotEmpty() && it.message.threadKey in onServer))
            }.map { it.message }
            .map { if (narrowed && it.isDated) it.copy(placedBy = null) else it }
            .upcomingFirst(order)
            .also { last = asked to it }
    }
}

/** A message with its searched text in lower case without accents, made the first time a term looks in it. */
private class SearchableMessage(
    val message: MailMessage,
) {
    private val subject by lazy(LazyThreadSafetyMode.NONE) { message.subject.folded() }
    private val body by lazy(LazyThreadSafetyMode.NONE) { message.body.folded() }
    private val people by lazy(LazyThreadSafetyMode.NONE) {
        (
            listOf(message.sender) +
                message.conversation
                    ?.last
                    ?.to
                    .orEmpty()
        ).flatMap { listOf(it.name, it.address) }
            .map(String::folded)
    }
    private val files by lazy(LazyThreadSafetyMode.NONE) { message.attributes.attachments.map(String::folded) }

    fun holds(
        terms: List<String>,
        field: SearchField,
    ): Boolean =
        terms.all { term ->
            when (field) {
                SearchField.Anywhere -> term in subject || term in body || (people + files).any { term in it }
                SearchField.Subject -> term in subject
                SearchField.Body -> term in body
            }
        }
}

/** Whether the message meets everything [search] asks but its terms. */
internal fun MailMessage.meets(search: InboxSearch): Boolean =
    (search.senders.isEmpty() || sender.address in search.senders) &&
        (!search.withFiles || attributes.attachments.isNotEmpty()) &&
        (search.dateStart == null || received.date >= search.dateStart) &&
        (search.dateEnd == null || received.date <= search.dateEnd) &&
        (search.mailboxes.isEmpty() || search.mailboxes.any { it.matches(location) }) &&
        (search.accounts.isEmpty() || location.accountId in search.accounts)

/** Whether the message meets [filters] as far as its loaded marks tell; the server checks the rest. */
private fun MailMessage.passes(filters: InboxFilters): Boolean =
    when (filters.status) {
        ReadStatus.All -> true
        ReadStatus.Unread -> attributes.unread
        ReadStatus.Read -> !attributes.unread
    } &&
        (!filters.has(QuickFacet.Flagged) || attributes.flagged) &&
        (!filters.has(QuickFacet.Attachments) || attributes.attachments.isNotEmpty()) &&
        (!filters.has(QuickFacet.Conversations) || conversation?.exchanged == true) &&
        (!filters.has(TypeFacet.CalendarInvites) || attributes.invite)
