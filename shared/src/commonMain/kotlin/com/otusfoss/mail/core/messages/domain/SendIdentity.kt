package com.otusfoss.mail.core.messages.domain
import com.otusfoss.mail.core.mail.EmailAddressKey
import kotlinx.serialization.Serializable

/**
 * An address an account may send from: a JMAP Identity (RFC 8621, section 6). [sender] carries the
 * account in its `accountKey`. Each identity has one signature, as plain text and as HTML, and the
 * [bcc] a new message from it starts with.
 */
@Serializable
data class SendIdentity(
    val id: String,
    val sender: MailSender,
    val textSignature: String = "",
    val htmlSignature: String = "",
    val bcc: List<MailSender> = emptyList(),
) {
    val accountId: String get() = sender.accountKey
    val key: SendIdentityKey get() = SendIdentityKey(accountId, id)
}

/** Identity IDs are unique only within their account. */
data class SendIdentityKey(
    val accountId: String,
    val identityId: String,
)

/**
 * The identity for [address], whose own address [addressOf] gives: one with that exact address,
 * else a wildcard such as `*@example.org`.
 */
internal fun <T> List<T>.sendingAs(
    address: String,
    addressOf: (T) -> String,
): T? {
    val wanted = EmailAddressKey(address)
    val domain = wanted.value.substringAfterLast('@', missingDelimiterValue = "")
    return firstOrNull { EmailAddressKey(addressOf(it)) == wanted }
        ?: firstOrNull { domain.isNotEmpty() && EmailAddressKey(addressOf(it)) == EmailAddressKey("*@$domain") }
}

/**
 * These identities as addresses to send from. A wildcard is none itself: it becomes each of the
 * [wanted] addresses under it that no identity lists, after the listed ones, so those win.
 */
internal fun List<SendIdentity>.sendableAs(wanted: List<String>): List<SendIdentity> {
    val (wildcards, listed) = partition { it.sender.address.startsWith("*@") }
    val taken = listed.map { EmailAddressKey(it.sender.address) }.toSet()
    val resolved =
        wanted
            .distinctBy { EmailAddressKey(it) }
            .filterNot { EmailAddressKey(it) in taken }
            .flatMap { address ->
                wildcards
                    .groupBy { it.accountId }
                    .values
                    .mapNotNull { own -> own.sendingAs(address) { it.sender.address } }
                    .map { it.copy(sender = it.sender.copy(address = address.lowercase())) }
            }
    return listed + resolved
}
