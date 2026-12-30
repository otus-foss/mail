package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MailboxScope

data class InboxSearch(
    val query: String = "",
    val senders: Set<String> = emptySet(),
    val dateStart: String? = null,
    val dateEnd: String? = null,
    val mailboxes: Set<MailboxScope> = emptySet(),
    val accounts: Set<String> = emptySet(),
    /** Where the terms must match. */
    val field: SearchField = SearchField.Anywhere,
    /** Only mail with attachments. */
    val withFiles: Boolean = false,
)

/** The part of a message a search looks in. */
enum class SearchField { Anywhere, Subject, Body }

/** Looks only in [only], or anywhere again when it already does. */
fun InboxSearch.toggled(only: SearchField): InboxSearch =
    copy(field = if (field == only) SearchField.Anywhere else only)

/**
 * What the query asks for, all of which must match: its words, and each phrase in double quotes as
 * one term without them. A phrase opens at the start of a word, so the inches in `27"` open none,
 * and one without its closing quote runs to the end, as while it is typed.
 */
val InboxSearch.terms: List<String>
    get() =
        TERM
            .findAll(query)
            .map { (it.groups[1]?.value ?: it.value).trim().replace(WHITESPACE, " ") }
            .filter { term -> term.any { it !in QUOTES } }
            .toList()

/** Whether a term of [terms] was quoted, which only then can hold a space. */
internal val String.isPhrase: Boolean
    get() = ' ' in this

/** The same search written one way, so however it is typed the server gets one question. */
val InboxSearch.spaced: InboxSearch
    get() = copy(query = terms.joinToString(" ") { if (it.isPhrase) "\"$it\"" else it })

/** The double quotes keyboards and languages use, such as those of German and French. */
private const val QUOTES = "\"\u201C\u201D\u201E\u00AB\u00BB"
private val TERM = Regex("[$QUOTES]([^$QUOTES]*)(?:[$QUOTES]|$)|\\S+")
private val WHITESPACE = Regex("\\s+")

/**
 * The mailbox and account scope to load; null while both match [default]'s scope.
 * An empty mailbox choice loads every non-bin mailbox of the selected accounts.
 */
fun InboxSearch.scopeToLoad(default: InboxSearch): MailScope? =
    when {
        mailboxes == default.mailboxes && accounts == default.accounts -> null
        mailboxes.isEmpty() && accounts.isEmpty() -> MailScope.AllMail
        else -> MailScope.Mailboxes(mailboxes, accounts)
    }

/** Senders for the filtered addresses; addresses no longer in [messages] keep a bare address. */
fun selectedSenders(
    messages: List<MailMessage>,
    addresses: Set<String>,
): List<MailSender> {
    if (addresses.isEmpty()) return emptyList()
    val known = messages.map { it.sender }.filter { it.address in addresses }.associateBy { it.address }
    return addresses.map { known[it] ?: MailSender("", it) }
}

/** Accounts for the filtered ids, including saved accounts with no loaded messages. */
fun selectedAccounts(
    messages: List<MailMessage>,
    accountIds: Set<String>,
    accounts: List<MailLocation>? = null,
): List<MailLocation> {
    val loaded = messages.map { it.location }.associateBy { it.accountId }
    val known = (accounts ?: loaded.values.toList()).associateBy { it.accountId }
    return accountIds.map { id ->
        known[id]?.let { it.copy(accountAvatar = loaded[id]?.accountAvatar ?: it.accountAvatar) }
            ?: MailLocation("", id, id)
    }
}

/** Whether [query] is being typed as an email address: one word with an @ in it. */
fun looksLikeAddress(query: String): Boolean = query.trim().let { '@' in it && it.none(Char::isWhitespace) }
