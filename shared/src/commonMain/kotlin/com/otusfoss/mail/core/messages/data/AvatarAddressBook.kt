package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.AvatarRequest
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.isUsableAddress
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * The people [book] suggests, each with the avatar the inbox would show them, from [avatars] with
 * the user's [options]. [suggestions] gives only what the device has, so typing never waits;
 * [withAvatars] then looks up contact photos and website icons.
 */
internal class AvatarAddressBook(
    private val book: AddressBook,
    private val avatars: AvatarService,
    private val options: () -> AvatarOptions,
) : AddressBook {
    override suspend fun suggestions(
        accountId: String,
        query: String,
    ): List<MailSender> =
        book.suggestions(accountId, query).map { person ->
            person.copy(avatar = person.request(accountId)?.let { avatars.cached(it, options()) })
        }

    override suspend fun prepare(accountId: String) = book.prepare(accountId)

    override suspend fun withAvatars(people: List<MailSender>): List<MailSender> =
        coroutineScope {
            people
                .map { person ->
                    async {
                        val request = person.request(person.accountKey) ?: return@async person
                        person.copy(avatar = avatars.resolve(request, options()))
                    }
                }.awaitAll()
        }

    private fun MailSender.request(accountId: String): AvatarRequest? =
        AvatarRequest(accountKey.ifEmpty { accountId }, address, name, brandDomain).takeIf { address.isUsableAddress() }
}
