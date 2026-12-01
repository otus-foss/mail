package com.otusfoss.mail.core.remoteimages.domain

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.messages.domain.showsRemoteImages
import kotlin.time.Instant

/**
 * Which new mail the relay route fetches images for: what the remote images rule [images] allows,
 * with the [allowed] senders, for mail received at or after [since], the moment the route was
 * turned on. Decided when mail syncs, never when it opens, and the same for read and unread mail.
 */
data class PrefetchRule(
    val images: RemoteImages,
    val allowed: List<String>,
    val since: Instant,
) {
    /** Whether the rule needs the people the user knows, which [RemoteImages.Known] does. */
    val needsKnownPeople: Boolean get() = images == RemoteImages.Known

    /** Whether the rule can allow any mail at all. */
    val allowsAny: Boolean get() = images != RemoteImages.Never

    /**
     * Whether [mail] could qualify before the sender is looked at: received since the route was on,
     * in neither Spam nor Trash, and not the user's own mail.
     */
    fun mayQueue(mail: PrefetchCandidate): Boolean = !mail.inBin && !mail.ownMail && mail.received >= since

    /** Whether [mail]'s images are fetched, given the people the user [known]s on its account. */
    fun queues(
        mail: PrefetchCandidate,
        known: Set<EmailAddressKey>,
    ): Boolean =
        mayQueue(mail) &&
            showsRemoteImages(images, mail.sender, mail.verified, known, allowed, inSpam = false)
}

/**
 * New mail as the prefetch sees it: its [sender]'s address, whether the user's server [verified]
 * that sender, when it was [received], whether it is in Spam or Trash ([inBin]), and whether it is
 * the user's own mail ([ownMail]): a draft, or in Drafts, Sent, Scheduled, or an outbox.
 */
data class PrefetchCandidate(
    val emailId: String,
    val sender: String,
    val verified: Boolean,
    val received: Instant,
    val inBin: Boolean,
    val ownMail: Boolean = false,
)
