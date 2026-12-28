package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.avatar.AvatarImage
import com.otusfoss.core.avatar.AvatarMark
import com.otusfoss.core.avatar.AvatarRequest
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.AvatarStyle
import com.otusfoss.core.avatar.ContactAvatar
import com.otusfoss.core.avatar.avatarEmailKey
import com.otusfoss.core.avatar.avatarStyle
import com.otusfoss.core.avatar.isAvatarCard
import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.Media
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.contacts.domain.ContactStore
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import com.otusfoss.mail.feature.contacts.domain.photo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * Gives sender avatars the photos of the contact list the device already has, so mail shows them
 * at once and without asking the server. Mail to a login uses that login's cards first; while
 * [allAccounts] is on, an address with no photo there takes one from another login's card. An
 * address whose photo changed or went is looked up again. Then [refresh] redraws the mail, unless
 * its avatars already showed all this, as at most launches. [store] keeps which addresses have a
 * photo and where a linked one is, so ones changed or removed while Mail was closed go too. Photos
 * are read on [decoding]. [onLookup] runs before addresses are looked up on the server again.
 */
internal class ContactAvatarUpdates(
    private val avatars: AvatarService,
    private val store: DeviceStore<String, String>?,
    private val scope: CoroutineScope,
    private val allAccounts: () -> Boolean,
    private val refresh: () -> Unit,
    private val decoding: CoroutineContext = Dispatchers.Default,
    private val onLookup: () -> Unit = {},
) {
    private val lock = Mutex()
    private var contacts: ContactsSnapshot? = null

    // The photo each address was last given, so only changes reach the avatar cache; null before the first.
    private var given: Map<PhotoAddress, ShownAvatar?>? = null

    /** Makes mail show the photos of [snapshot], the contact list as it is now. */
    fun shown(snapshot: ContactsSnapshot) {
        contacts = snapshot
        apply()
    }

    /** Gives every address the photo the contacts and [allAccounts] call for now. */
    fun apply() {
        scope.launch {
            val changed =
                lock.withLock {
                    val shown = contacts ?: return@launch
                    val everywhere = allAccounts()
                    val wanted = withContext(decoding) { contactPhotos(shown, everywhere) }
                    val changes = given?.let { changed(it, wanted) } ?: changedSince(kept(), wanted)
                    if (changes.any { wanted[it]?.isOnCard != true }) onLookup()
                    val found =
                        withContext(decoding) {
                            changes.map { avatars.saved(AvatarRequest(it.loginId, it.email), wanted[it]?.toAvatar()) }
                        }
                    given = wanted
                    keep(wanted.photos())
                    found.any { it }
                }
            if (changed) refresh()
        }
    }

    private fun changed(
        given: Map<PhotoAddress, ShownAvatar?>,
        wanted: Map<PhotoAddress, ShownAvatar?>,
    ): Set<PhotoAddress> = (given.keys + wanted.keys).filter { it !in given || given[it] != wanted[it] }.toSet()

    /** The addresses to give their photo at launch: the avatar cache itself tells whether an inline one is new. */
    private fun changedSince(
        kept: Map<PhotoAddress, String>?,
        wanted: Map<PhotoAddress, ShownAvatar?>,
    ): Set<PhotoAddress> {
        val photos = wanted.photos()
        return (kept?.keys.orEmpty() + wanted.keys)
            .filter { kept == null || kept[it] != photos[it] || photos[it] == INLINE }
            .toSet()
    }

    /** The photos the last run gave, as [photos] names them; null when none were kept, so every address counts. */
    private fun kept(): Map<PhotoAddress, String>? =
        store
            ?.read()
            ?.let(ContactStore.PHOTOS::of)
            ?.flatMap { (login, photos) -> photos.map { (email, photo) -> PhotoAddress(login, email) to photo } }
            ?.toMap()

    private fun keep(photos: Map<PhotoAddress, String>) {
        if (photos == kept()) return
        val byLogin =
            photos.entries
                .groupBy({ it.key.loginId }, { it.key.email to it.value })
                .mapValues { (_, emails) -> emails.toMap() }
        store?.update { it + ContactStore.PHOTOS.entry(byLogin) }
    }
}

/** Where the photo of each address that has one is, or [INLINE] for one on its card. */
private fun Map<PhotoAddress, ShownAvatar?>.photos(): Map<PhotoAddress, String> =
    entries.mapNotNull { (address, shown) -> shown?.let { address to (it.link ?: INLINE) } }.toMap()

/** An address as mail to one login sees it. */
internal data class PhotoAddress(
    val loginId: String,
    val email: String,
)

/** What an address shows: an avatar [style] from an avatar card, else a [photo], else one the server has at [link]. */
internal data class ShownAvatar(
    val photo: Media? = null,
    val style: AvatarStyle? = null,
    val link: String? = null,
) {
    /** Whether the card itself holds what to show, so nothing is looked up for it. */
    val isOnCard: Boolean get() = style != null || photo != null

    fun toAvatar(): ContactAvatar? =
        style?.let(ContactAvatar::Styled)
            ?: photo?.inlineBytes()?.let { ContactAvatar.Photo(AvatarImage(it), photo.mediaType ?: DEFAULT_PHOTO_TYPE) }
}

/**
 * What mail to each login should show for each address on a card. Cards come in this order: the
 * login's own cards, its avatar cards first, then its other cards, then, with [allAccounts], other
 * logins' own cards and then their other cards. An own card is in a book of the user's that they
 * may write and that nobody shared with them; only own cards count as avatar cards, so a shared
 * book or another login cannot replace the user's choice. A Website style counts only on an own
 * card of the same login, since it asks a website. Other styles draw nothing from the network and
 * count on any card, as in core's server lookup. An address has only where a photo stored as a link
 * or a blob is, so it is still found on the server, when an own card of the login holds it before
 * any card with a style or inline photo, or when no card has one of those; null without any.
 */
internal fun contactPhotos(
    snapshot: ContactsSnapshot,
    allAccounts: Boolean,
): Map<PhotoAddress, ShownAvatar?> {
    val ownBooks =
        snapshot.books
            .filter { it.canWrite && !it.isShared }
            .map { it.key }
            .toSet()
    val entries =
        snapshot.cards.flatMap { card ->
            val own = card.books.any { it in ownBooks }
            card.emails.map { PhotoEntry(card.key.loginId, avatarEmailKey(it.value), own, card.card) }
        }
    val logins = (snapshot.books.map { it.key.loginId } + entries.map { it.loginId }).toSet()
    return logins
        .flatMap { login ->
            entries
                .filter { allAccounts || it.loginId == login }
                .groupBy { it.email }
                .map { (email, found) ->
                    PhotoAddress(login, email) to
                        found
                            .sortedWith(
                                compareBy({ it.loginId != login }, { !it.own }, { !(it.own && it.card.isAvatarCard) }),
                            ).let { cards ->
                                cards.firstNotNullOfOrNull { it.shownTo(login) ?: it.ownLink(login) }
                                    ?: cards.firstNotNullOfOrNull { it.linked() }
                            }
                }
        }.toMap()
}

private class PhotoEntry(
    val loginId: String,
    val email: String,
    val own: Boolean,
    val card: Card,
) {
    fun shownTo(login: String): ShownAvatar? {
        val style = card.avatarStyle?.takeIf { it.mark != AvatarMark.Website || (own && loginId == login) }
        val photo = card.photo
        // Website icons picks between a Website style and a photo, so the server lookup, which knows it, does.
        if (style?.mark == AvatarMark.Website && photo != null) {
            return ShownAvatar(link = photo.blobId ?: photo.uri.hashCode().toString())
        }
        return style?.let { ShownAvatar(style = it) }
            ?: photo?.takeIf { it.inlineBytes() != null }?.let { ShownAvatar(photo = it) }
    }

    /** [linked] for a card the server lookup of [login] reads, so no later card may show instead. */
    fun ownLink(login: String): ShownAvatar? = if (own && loginId == login) linked() else null

    fun linked(): ShownAvatar? =
        card.photo
            ?.let { it.blobId ?: it.uri }
            ?.ifEmpty { null }
            ?.let { ShownAvatar(link = it) }
}

/** Marks a photo the card itself holds. */
private const val INLINE = ""

private const val DEFAULT_PHOTO_TYPE = "image/jpeg"
