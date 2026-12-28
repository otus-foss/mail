package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.mail.EmailAddressKey

/**
 * The person a row names and how many other people take part: everyone who wrote in the thread,
 * and the recipients of the user's own newest email. [others] never counts the user. When
 * the user wrote the newest email, the row names its first To recipient who is someone else, then
 * any other participant, and [SELF_NAME] for a note to self. A message without a conversation uses
 * its own sender and recipients.
 */
fun MailMessage.senderLine(own: OwnAddresses): SenderLine {
    val last = conversation?.last ?: ThreadEmail(sender, to, received)
    val fromUser = isOwn(own, last.sender)
    val wrote = conversation?.senders ?: listOf(sender)
    val addressed = if (fromUser) conversation?.let { last.to } ?: (to + cc) else emptyList()
    val others = (wrote + addressed).distinctBy { it.key }.filterNot { isOwn(own, it) }
    return if (fromUser) {
        val named = last.to.firstOrNull { !isOwn(own, it) } ?: others.firstOrNull()
        SenderLine.YouTo(named?.shownName ?: SELF_NAME, others.count { it.key != named?.key })
    } else {
        SenderLine.From(last.sender.shownName, others.count { it.key != last.sender.key })
    }
}

/**
 * The user's address this message reached: the first of its To and Cc recipients that is the
 * user's own, else the account's sign-in address; null when neither is known.
 */
fun MailMessage.receivedOn(own: OwnAddresses): String? =
    (to + cc).firstOrNull { own.isMine(location.accountId, it.address) }?.address
        ?: location.accountAddress.ifBlank { null }

/**
 * [subject] without the reply and forward prefixes mail apps add, in English and German, also
 * repeated or counted ("Re: Re:", "Re[2]:"), so every email of a thread shows one subject.
 */
fun threadSubject(subject: String): String {
    val prefixes = REPLY_PREFIX.repeatedAtStart(subject).lastOrNull()
    return subject.substring(prefixes?.let { it.range.last + 1 } ?: 0).trim()
}

/** The sign-in address counts as the user's own even before the identities load. */
internal fun MailMessage.isOwn(
    own: OwnAddresses,
    person: MailSender,
): Boolean =
    own.isMine(location.accountId, person.address) ||
        (person.address.isNotBlank() && EmailAddressKey(person.address) == EmailAddressKey(location.accountAddress))

private val MailSender.key: String
    get() = EmailAddressKey(address).value.ifBlank { name }

/** Names the recipient of a note the user wrote only to themselves. */
const val SELF_NAME = "yourself"

/** Whether a subject says its mail was forwarded, also behind a reply prefix, as in "Re: Fwd:". */
internal val String.isForward: Boolean
    get() = trim().noticePrefixes().any { it.groups[1] != null }

/** Whether the mail is itself a forward, and not a reply to one. */
internal val String.startsAsForward: Boolean
    get() =
        trim()
            .noticePrefixes()
            .firstOrNull()
            ?.groups
            ?.get(1) != null

/** The reply and forward prefixes at the start of a subject, in many languages. */
private fun String.noticePrefixes(): Sequence<MatchResult> = NOTICE_PREFIX.repeatedAtStart(this)

/**
 * This pattern's matches one after another from the start of [text]. A `(?:…)+` group would need a
 * stack frame per repeat, and a subject repeats prefixes as often as its sender likes.
 */
private fun Regex.repeatedAtStart(text: String): Sequence<MatchResult> =
    generateSequence(matchAt(text, 0)) { matchAt(text, it.range.last + 1) }

/** A delivery service can link notices in a thread. Only the subject marks a reply or a forward here. */
internal fun String.notificationSubject(allowForwards: Boolean): String? {
    val subject = trim()
    val prefixes = subject.noticePrefixes().toList()
    if (prefixes.any { !allowForwards || it.groups[1] == null }) return null
    return subject.substring(prefixes.lastOrNull()?.let { it.range.last + 1 } ?: 0)
}

private const val FORWARD = "fwd?|wg"
private const val REPLY = "re|aw|antw"
private const val COUNT = """\s*(?:(?:\[\d+]|\(\d+\))\s*)?"""
private val REPLY_PREFIX = Regex("""(?i)\s*(?:$REPLY|$FORWARD)$COUNT:\s*""")
private const val LOCAL_FORWARD = "$FORWARD|tr|rv|i|pd|doorst|enc|vb|vl|转发|轉發|轉寄|転送|전달"
private const val LOCAL_REPLY = "$REPLY|ré|rép|r|rif|odp|res|sv|vs|回复|答复|回覆|返信|답장"
private val NOTICE_PREFIX = Regex("""(?i)(?:($LOCAL_FORWARD)|$LOCAL_REPLY)$COUNT[:：]\s*""")
