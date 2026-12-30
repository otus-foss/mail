package com.otusfoss.mail.core.messages.domain

/** People to suggest while the user types an address, from contacts and earlier mail. */
fun interface AddressBook {
    /**
     * Up to a few people of [accountId] matching [query], names before addresses.
     * Empty when the server cannot be read.
     */
    suspend fun suggestions(
        accountId: String,
        query: String,
    ): List<MailSender>

    /** Loads what [suggestions] for [accountId] needs, so the first letter typed does not wait for it. */
    suspend fun prepare(accountId: String) = Unit

    /**
     * [people] with the avatars that need the network, such as contact photos and website
     * icons, for a list that showed them first with what the device had.
     */
    suspend fun withAvatars(people: List<MailSender>): List<MailSender> = people
}
