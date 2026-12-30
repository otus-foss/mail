package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.mail.EmailAddressKey

/**
 * How mail reached the user, besides what its To and Cc say. [mailbox] is the user's address their
 * server delivered it to (`Delivered-To`), and [originalTo] the one the sender wrote before the
 * server expanded it (`X-Original-To`), which can be a list. [alias] is the one a forwarding
 * service took it in on. Each is empty when the mail does not say.
 */
data class Delivery(
    val mailbox: String = "",
    val originalTo: String = "",
    val alias: String = "",
) {
    /** The addresses the server delivered to that may send the answer, the likeliest first. */
    val delivered: List<String> get() = listOf(originalTo, mailbox).filter { it.isNotEmpty() }

    /** Whether [address] is the user's own by how the mail arrived. A list in [originalTo] is not. */
    fun isOwn(address: String): Boolean =
        address.isNotBlank() && listOf(mailbox, alias).any { EmailAddressKey(it) == EmailAddressKey(address) }
}
