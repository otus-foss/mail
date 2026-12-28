package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.avatar.AvatarImage
import com.otusfoss.core.avatar.AvatarOrigin
import com.otusfoss.core.avatar.AvatarStyle
import com.otusfoss.core.avatar.GeneratedAvatar
import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.core.avatar.generatedAvatar
import com.otusfoss.core.jscontact.Media
import com.otusfoss.mail.feature.contacts.domain.ContactDraft
import com.otusfoss.mail.feature.contacts.domain.photo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlin.io.encoding.Base64

/**
 * What the editor shows for the contact it is making: its style, else [photo], the draft photo's
 * decoded bytes, else initials. The caller keeps [photo] across edits, because the avatar cache
 * knows an image by its byte array, and decoding again on every typed letter would flash the initials.
 */
internal fun ContactDraft.look(photo: ByteArray?): ResolvedAvatar =
    contactLook(generatedAvatar(shownName, emails.firstOrNull()?.value ?: shownName), style, photo)

/** The draft's full name, else its first address, else "?". */
internal val ContactDraft.shownName: String
    get() = fullName.ifEmpty { emails.firstOrNull()?.value.orEmpty() }.ifEmpty { "?" }

/** A contact's look: [style] when it has one, else [photo], else the [fallback] initials. */
internal fun contactLook(
    fallback: GeneratedAvatar,
    style: AvatarStyle?,
    photo: ByteArray?,
): ResolvedAvatar =
    when {
        style != null -> ResolvedAvatar(fallback, origin = AvatarOrigin.Contact, style = style)
        photo != null -> ResolvedAvatar(fallback, AvatarImage(photo), AvatarOrigin.Contact)
        else -> ResolvedAvatar(fallback)
    }

/** Whether the look is the contact's own style or photo rather than initials. */
internal val ResolvedAvatar.isLooked: Boolean get() = origin == AvatarOrigin.Contact

/**
 * The image of a photo stored inline as a `data:` URI; null for a link or a blob. The same photo
 * gives the same bytes every time, because the avatar cache knows an image by its byte array, and
 * new bytes on each redraw, such as when a sheet opens, would flash the initials.
 */
internal fun Media.inlineBytes(): ByteArray? {
    val bytes = decodedPhotos.value[uri] ?: keep(uri, dataBytes(uri) ?: NO_PHOTO)
    return bytes.takeIf { it !== NO_PHOTO }
}

/** Keeps [bytes] for [uri] and returns them, or the ones another thread kept while these were decoded. */
private fun keep(
    uri: String,
    bytes: ByteArray,
): ByteArray =
    decodedPhotos
        .updateAndGet { kept ->
            val room = if (kept.size < DECODED_PHOTOS) kept else emptyMap()
            if (uri in kept) kept else room + (uri to bytes)
        }.getValue(uri)

// The list and the avatar updates read photos on different threads, so the map is only ever replaced.
private val decodedPhotos = MutableStateFlow(emptyMap<String, ByteArray>())
private val NO_PHOTO = ByteArray(0)
private const val DECODED_PHOTOS = 200

/** The bytes of a `data:` URI with base64 content; null for any other kind of link. */
private fun dataBytes(uri: String): ByteArray? {
    val comma = uri.indexOf(',')
    val inline = uri.startsWith("data:") && comma >= 0 && uri.substring(0, comma).endsWith(";base64")
    return if (inline) runCatching { Base64.decode(uri.substring(comma + 1)) }.getOrNull() else null
}
