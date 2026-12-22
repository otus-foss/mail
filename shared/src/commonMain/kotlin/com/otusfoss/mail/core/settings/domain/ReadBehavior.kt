package com.otusfoss.mail.core.settings.domain

import com.otusfoss.mail.core.messages.domain.BodyPrefetch
import com.otusfoss.mail.core.messages.domain.RemoteImages

/**
 * How the Read view shows a message. [showQuotes] shows a reply's quoted text even when earlier
 * messages of its conversation are a swipe away; off, the Read view leaves that text out. [zen]
 * keeps the Read view to the message, its control panel, and its bar. [remoteImages] decides when
 * a message loads images from other servers, and [allowedSenders] are the lowercase addresses whose
 * images always load. [prefetch] decides when the Inbox downloads its first messages ahead, so
 * they open without waiting. [imageRoute] decides how the images [remoteImages] allows travel.
 * [findDates] lets the device look for due dates, tickets, and expiring codes in the mail it has.
 */
data class ReadBehavior(
    val markReadOnOpen: Boolean = true,
    val showQuotes: Boolean = false,
    val zen: Boolean = false,
    val remoteImages: RemoteImages = RemoteImages.Known,
    val allowedSenders: List<String> = emptyList(),
    val prefetch: BodyPrefetch = BodyPrefetch.Always,
    val imageRoute: ImageRoute = ImageRoute.Direct,
    val findDates: Boolean = true,
)
