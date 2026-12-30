package com.otusfoss.mail.core.settings.domain

import com.otusfoss.mail.core.messages.domain.BodyPrefetch
import com.otusfoss.mail.core.messages.domain.RemoteImages

/**
 * How the Read view shows a message. [showQuotes] shows a reply's quoted text even when earlier
 * messages of its conversation are a swipe away; off, the Read view leaves that text out.
 * [showChanges] lets the reader link a replaced value to the email that changed it.
 * [remoteImages] decides when
 * a message loads images from other servers, and [allowedSenders] are the lowercase addresses whose
 * images always load. [prefetch] decides when the Inbox downloads its first messages ahead, so
 * they open without waiting. [imageRoute] decides how the images [remoteImages] allows travel.
 * [findDates] lets the device look for due dates, tickets, and expiring codes in the mail it has.
 * [highlights] sets the minimum length and the amount to mark on the open page.
 * [dateModel] has it download a model that finds dates in mail whose words the finder does not know.
 */
data class ReadBehavior(
    val markReadOnOpen: Boolean = true,
    val showQuotes: Boolean = false,
    val remoteImages: RemoteImages = RemoteImages.Known,
    val allowedSenders: List<String> = emptyList(),
    val prefetch: BodyPrefetch = BodyPrefetch.Always,
    val imageRoute: ImageRoute = ImageRoute.Direct,
    val findDates: Boolean = true,
    val dateModel: Boolean = false,
    val showChanges: Boolean = false,
    val highlights: PhraseHighlights = PhraseHighlights.Off,
) {
    /** Whether the date model is in use, which finds more only where dates are looked for at all. */
    val usesDateModel: Boolean get() = findDates && dateModel
}
