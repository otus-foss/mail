package com.otusfoss.mail.feature.read.presentation

/** What the user opened in the card above the bar: which [kind], of the message or parcel [owner]. */
internal data class OpenPart(
    val owner: String,
    val kind: Kind,
) {
    /** One that is looked at [alone] dims the page behind it, and Back folds it. */
    enum class Kind(
        val alone: Boolean = false,
    ) {
        Files,
        Parcel,
        Delivery,
        Messages(alone = true),
        Invite(alone = true),
    }
}

internal fun ReadState.isOpen(
    owner: String,
    kind: OpenPart.Kind,
): Boolean = open == OpenPart(owner, kind)

/** Opens this part of the card in place of the last one, or folds it. */
internal fun ReadState.toggle(
    owner: String,
    kind: OpenPart.Kind,
) {
    open = OpenPart(owner, kind).takeUnless { it == open }
}
