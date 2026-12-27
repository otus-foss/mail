package com.otusfoss.mail.feature.contacts.domain

import com.otusfoss.core.avatar.AVATAR_PHOTO_KEY
import com.otusfoss.core.avatar.AvatarStyle
import com.otusfoss.core.avatar.ContactAvatar
import com.otusfoss.core.avatar.avatarStyle
import com.otusfoss.core.avatar.isAvatarCard
import com.otusfoss.core.avatar.toMedia
import com.otusfoss.core.avatar.withAvatarStyle
import com.otusfoss.core.avatar.withoutAvatarStyle
import com.otusfoss.core.jscontact.Anniversary
import com.otusfoss.core.jscontact.AnniversaryKind
import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.CardKind
import com.otusfoss.core.jscontact.EmailAddress
import com.otusfoss.core.jscontact.Media
import com.otusfoss.core.jscontact.MediaKind
import com.otusfoss.core.jscontact.Name
import com.otusfoss.core.jscontact.NameComponent
import com.otusfoss.core.jscontact.NameComponentKind
import com.otusfoss.core.jscontact.Note
import com.otusfoss.core.jscontact.Organization
import com.otusfoss.core.jscontact.PartialDate
import com.otusfoss.core.jscontact.Phone
import com.otusfoss.core.jscontact.Title
import com.otusfoss.core.jscontact.isEmailAddress

/**
 * What the contact editor changes. Turning it back into a card with [applyTo] keeps every
 * property the editor does not show, such as photos, addresses on the card that were left alone,
 * and vendor properties.
 */
data class ContactDraft(
    val given: String = "",
    val surname: String = "",
    val emails: List<DraftValue> = listOf(DraftValue()),
    val phones: List<DraftValue> = emptyList(),
    val organization: String? = null,
    val title: String? = null,
    val birthday: PartialDate? = null,
    val note: String? = null,
    val photo: Media? = null,
    val style: AvatarStyle? = null,
) {
    /** This draft with [avatar] as its look, a photo or a style; null takes both away. */
    fun withAvatar(avatar: ContactAvatar?): ContactDraft =
        copy(photo = (avatar as? ContactAvatar.Photo)?.toMedia(), style = (avatar as? ContactAvatar.Styled)?.style)

    /** A draft is worth saving once it names the person or has an address, and every address it has is valid. */
    val canSave: Boolean
        get() =
            (given.isNotBlank() || surname.isNotBlank() || emails.any { it.value.isNotBlank() }) &&
                emails.none { it.isInvalidEmail }

    val fullName: String get() = listOf(given, surname).map(String::trim).filter(String::isNotEmpty).joinToString(" ")

    /** [card] with the draft's values; [card] is an empty individual for a new contact. */
    fun applyTo(card: Card = Card(kind = CardKind.Individual)): Card {
        val keptPhones = phones.filter { it.value.isNotBlank() }
        val phoneKeys = valueKeys(keptPhones, "p", card.phones.orEmpty().keys)
        return card
            .copy(
                name = nameFor(card),
                emails = emailsFor(card),
                phones =
                    keptPhones
                        .mapIndexed { index, value ->
                            val old = value.id?.let { id -> card.phones?.get(id) }
                            phoneKeys[index] to value.toPhone(old)
                        }.toMap()
                        .takeIf { it.isNotEmpty() },
                organizations =
                    replaceFirst(card.organizations, organization, card.organizationName) { old, text ->
                        old?.copy(name = text) ?: Organization(name = text)
                    },
                titles =
                    replaceFirst(card.titles, title, card.titleName) { old, text ->
                        old?.copy(name = text) ?: Title(text)
                    },
                anniversaries = anniversariesFor(card),
                notes =
                    replaceFirst(card.notes, note, card.firstNote) { old, text ->
                        old?.copy(note = text) ?: Note(text)
                    },
            ).let {
                if (photo == card.photo && style == card.avatarStyle) it else it.withPhoto(photo).withAvatarStyle(style)
            }
    }

    private fun emailsFor(card: Card): Map<String, EmailAddress>? {
        val kept = emails.filter { it.value.isNotBlank() }
        val keys = valueKeys(kept, "e", card.emails.orEmpty().keys)
        // While the star stays where the card had it, every address keeps its own preference.
        val primary = card.primaryEmailId.takeIf { card.emails.orEmpty().size > 1 }
        val restarred = kept.any { it.preferred && (it.id == null || it.id != primary) }
        val saved =
            kept
                .mapIndexed { index, value ->
                    val email = value.toEmail(value.id?.let { id -> card.emails?.get(id) })
                    val pref = 1.takeIf { value.preferred && kept.size > 1 }
                    keys[index] to if (restarred) email.copy(pref = pref) else email
                }.toMap()
        val grown = !restarred && kept.size > 1 && kept.any { it.id == null }
        // The form shows the starred address as primary, or the first one with none starred.
        val shown = keys.getOrNull(kept.indexOfFirst { it.preferred }.coerceAtLeast(0))
        return (if (grown) saved.pinned(shown) else saved).takeIf { it.isNotEmpty() }
    }

    // A birthday the editor cannot show, such as one with a time, stays until the user picks another.
    private fun anniversariesFor(card: Card): Map<String, Anniversary>? {
        if (birthday == card.birthday) return card.anniversaries
        val births = card.anniversaries.orEmpty().filterValues { it.kind == AnniversaryKind.Birth }
        val old = births.entries.firstOrNull()
        val new =
            birthday?.let { date ->
                (old?.key ?: BIRTHDAY) to
                    (old?.value?.copy(date = date) ?: Anniversary(AnniversaryKind.Birth, date))
            }
        return (card.anniversaries.orEmpty() - births.keys + listOfNotNull(new)).takeIf { it.isNotEmpty() }
    }

    // Rebuilding the name sets its full form, order and separators from the two fields alone, so a
    // name the user left alone stays as the card had it.
    private fun nameFor(card: Card): Name? =
        if (given == card.draftGiven && surname == card.surname) card.name else name(card.name)

    private fun name(old: Name?): Name? {
        val parts =
            listOf(NameComponentKind.Given to given, NameComponentKind.Surname to surname)
                .filter { (_, value) -> value.isNotBlank() }
                .map { (kind, value) -> NameComponent(value.trim(), kind) }
        if (parts.isEmpty()) return null
        val others =
            old?.components.orEmpty().filter {
                it.kind != NameComponentKind.Given &&
                    it.kind != NameComponentKind.Surname
            }
        val components = parts + others
        return (old ?: Name()).copy(
            components = components,
            full =
                FULL_NAME_ORDER
                    .flatMap { kind -> components.filter { it.kind == kind } }
                    .joinToString(" ") { it.value },
            isOrdered = null,
            defaultSeparator = null,
        )
    }

    /** The draft with the custom [label] gone from every address and number, which then keep no label. */
    fun withoutLabel(label: String): ContactDraft =
        copy(emails = emails.withoutCustomLabel(label), phones = phones.withoutCustomLabel(label))

    companion object {
        /** The editor's values for [card]: its first organization, title and note, and its birthday. */
        fun of(card: ContactCard): ContactDraft =
            ContactDraft(
                given = card.card.draftGiven,
                surname = card.card.surname,
                emails = card.emails.map { DraftValue(it.id, it.value, it.label, it.preferred) },
                phones = card.phones.map { DraftValue(it.id, it.value, it.label) },
                organization = card.card.organizationName,
                title = card.card.titleName,
                birthday = card.card.birthday,
                note = card.card.firstNote,
                photo = card.card.photo,
                style = card.card.avatarStyle,
            )

        private const val BIRTHDAY = "birthday"

        // The parts a rebuilt full name holds, in the order it writes them.
        private val FULL_NAME_ORDER =
            listOf(
                NameComponentKind.Title,
                NameComponentKind.Given,
                NameComponentKind.Given2,
                NameComponentKind.Surname,
                NameComponentKind.Surname2,
                NameComponentKind.Generation,
                NameComponentKind.Credential,
            )
    }
}

/** The editor's given name for this card: its given names, else its full name when it has no parts. */
private val Card.draftGiven: String
    get() =
        givenName.ifEmpty {
            name
                ?.full
                .orEmpty()
                .takeIf { surname.isEmpty() }
                .orEmpty()
        }

/** The card's photo: the avatar photo on an avatar card, else its first. */
internal val Card.photo: Media?
    get() =
        media?.get(AVATAR_PHOTO_KEY)?.takeIf { it.kind == MediaKind.Photo }
            ?: media?.values?.firstOrNull { it.kind == MediaKind.Photo }

/**
 * This card with [photo] in place of every photo it had, so other apps show the same one; null
 * removes them. An avatar card stays one: the photo goes under the avatar key and replaces its
 * style, as the avatar settings save a photo.
 */
internal fun Card.withPhoto(photo: Media?): Card {
    val avatar = isAvatarCard
    val photos =
        media
            .orEmpty()
            .filterValues { it.kind != MediaKind.Photo }
            .plus(listOfNotNull(photo?.let { photoKey to it }))
            .takeIf { it.isNotEmpty() }
    return copy(media = photos).let { if (avatar && photo != null) it.withoutAvatarStyle() else it }
}

/** Where this card keeps its photo: under the avatar key on an avatar card, so it stays one. */
internal val Card.photoKey: String get() = if (isAvatarCard) AVATAR_PHOTO_KEY else PHOTO_KEY

private const val PHOTO_KEY = "photo"

/** One address or number in the editor; [id] is its key on the card, null for a new one. */
data class DraftValue(
    val id: String? = null,
    val value: String = "",
    val label: ContactLabel = ContactLabel.Other,
    val preferred: Boolean = false,
) {
    /** Filled in but not an address a server accepts, such as "ada" without a domain. */
    val isInvalidEmail: Boolean get() = value.isNotBlank() && !isEmailAddress(value.trim())
}

private fun List<DraftValue>.withoutCustomLabel(label: String): List<DraftValue> =
    map { if (it.label.custom.equals(label, ignoreCase = true)) it.copy(label = ContactLabel.Other) else it }

/**
 * The card key for each of [values]: its own, else the next key such as `e2n` that neither the
 * card's [taken] keys nor another value uses, so a new value never replaces one that stays.
 */
private fun valueKeys(
    values: List<DraftValue>,
    prefix: String,
    taken: Set<String>,
): List<String> {
    val fresh = freeKeys(prefix, taken + values.mapNotNull { it.id }, NEW_SUFFIX).iterator()
    return values.map { it.id ?: fresh.next() }
}

// New keys get a suffix so they rarely look like a key another app chose.
private const val NEW_SUFFIX = "n"

/**
 * [values] with its first entry set to [text] through [update], which gets the old entry so its
 * other properties stay, or removed when [text] is blank; the other entries stay. Nothing changes
 * while [text] is what the editor [shown] when it opened.
 */
private fun <T> replaceFirst(
    values: Map<String, T>?,
    text: String?,
    shown: String?,
    update: (old: T?, text: String) -> T,
): Map<String, T>? {
    if (text.orEmpty() == shown.orEmpty()) return values
    val first = values?.keys?.firstOrNull() ?: "1"
    val rest = values.orEmpty() - first
    val kept =
        text
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { mapOf(first to update(values?.get(first), it)) }
            .orEmpty()
    return (kept + rest).takeIf { it.isNotEmpty() }
}

// A label the user left alone keeps the card's own contexts, such as both work and private.
private fun DraftValue.toEmail(old: EmailAddress?): EmailAddress {
    val email = (old ?: EmailAddress(value.trim())).copy(address = value.trim())
    if (old != null && label == ContactLabel.of(old.contexts, old.label)) return email
    return email.copy(contexts = label.contexts(old?.contexts), label = label.custom)
}

private fun DraftValue.toPhone(old: Phone?): Phone {
    val phone = (old ?: Phone(value.trim())).copy(number = value.trim())
    if (old != null && label == ContactLabel.of(old.contexts, old.label)) return phone
    return phone.copy(contexts = label.contexts(old?.contexts), label = label.custom)
}
