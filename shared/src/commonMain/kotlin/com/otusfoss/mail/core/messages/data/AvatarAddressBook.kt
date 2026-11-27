package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.AvatarRequest
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.isUsableAddress
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The people [book] suggests, each with the avatar the inbox would show them: a contact photo or
 * website icon from [avatars] with the user's [options], or their initials. A device copy comes at
 * once; a network one gets [WAIT_MILLIS] before the initials stand in, so typing never waits long.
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
        coroutineScope {
            book
                .suggestions(accountId, query)
                .map { person -> async { person.copy(avatar = avatarOf(accountId, person)) } }
                .awaitAll()
        }

    private suspend fun avatarOf(
        accountId: String,
        person: MailSender,
    ): ResolvedAvatar? {
        if (!person.address.isUsableAddress()) return null
        val request =
            AvatarRequest(person.accountKey.ifEmpty { accountId }, person.address, person.name, person.brandDomain)
        return avatars.cached(request, options())?.takeIf { it.image != null }
            ?: withTimeoutOrNull(WAIT_MILLIS) { avatars.resolve(request, options()) }
    }

    private companion object {
        const val WAIT_MILLIS = 800L
    }
}
