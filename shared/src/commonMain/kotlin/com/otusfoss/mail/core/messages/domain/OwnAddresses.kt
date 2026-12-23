package com.otusfoss.mail.core.messages.domain

import com.otusfoss.mail.core.mail.EmailAddressKey

/**
 * The user's own addresses per login: its JMAP identities plus the sign-in address. Addresses
 * compare without case, because mail servers treat them that way. Equal addresses are equal, so an
 * open page keeps what it loaded when the accounts are read again without a change.
 */
class OwnAddresses(
    byLogin: Map<String, Collection<String>>,
) {
    private val addresses = byLogin.mapValues { (_, list) -> list.map { EmailAddressKey(it) }.toSet() }

    fun isMine(
        loginId: String,
        address: String,
    ): Boolean = EmailAddressKey(address) in addresses[loginId].orEmpty()

    /** Whether [address] is the user's own on any login, such as mail they sent themselves. */
    fun isMineAnywhere(address: String): Boolean = addresses.values.any { EmailAddressKey(address) in it }

    override fun equals(other: Any?): Boolean = other is OwnAddresses && addresses == other.addresses

    override fun hashCode(): Int = addresses.hashCode()
}
