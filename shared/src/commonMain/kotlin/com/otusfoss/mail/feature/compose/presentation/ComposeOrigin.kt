package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.mail.core.files.AttachmentFiles
import com.otusfoss.mail.core.messages.domain.AddressBook
import com.otusfoss.mail.core.messages.domain.DraftFollower
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.ScheduledSends
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.settings.domain.PhotoCleaning
import com.otusfoss.mail.feature.compose.domain.AttachmentUploads
import com.otusfoss.mail.feature.compose.domain.ThreadHistory
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** An account a draft can be sent from, by its [name] in the Send-from list. */
data class ComposeAccount(
    val id: String,
    val name: String,
)

/**
 * Where a draft saves and finds people to suggest; [scheduled] where sending later works,
 * [threads] for the earlier messages of a reply's thread, and [files] where the user can pick
 * files to attach, which [uploads] sends to the server. [follower] hears when a draft moves to another
 * account.
 */
class ComposeServices(
    val drafts: DraftRepository,
    val addressBook: AddressBook,
    val scheduled: ScheduledSends? = null,
    val threads: ThreadHistory? = null,
    val uploads: AttachmentUploads? = null,
    val files: AttachmentFiles? = null,
    val follower: DraftFollower = DraftFollower { _, _ -> },
)

/**
 * The accounts around a draft: it starts in [accountId], and every one of [accounts] can send it.
 * [ownAddresses] are left out of Reply all, and [recentFrom] picks the address of a new message
 * from all accounts. A new message always gets the identity's signature; replies and forwards
 * get it only with [signatureInReplies]. [photoCleaning] decides whether attached photos lose their
 * metadata and names; without it, files attach as picked. [ownAvatar] is the avatar the user gave
 * an account's address, which the Send-from choices show. [now] is the device's local time, which
 * the reminder counts from.
 */
class ComposeOrigin(
    val accountId: String,
    val accounts: List<ComposeAccount>,
    val ownAddresses: Collection<String>,
    val recentFrom: List<String> = emptyList(),
    val signatureInReplies: Boolean = true,
    val photoCleaning: () -> PhotoCleaning = { PhotoCleaning.Never },
    val ownAvatar: (accountId: String, address: String) -> ResolvedAvatar? = { _, _ -> null },
    val now: () -> LocalDateTime = { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()) },
)

/** Whether a server holding mail [seconds] ahead can take [at]; unknown limits and past times pass. */
internal fun ComposeOrigin.canHold(
    at: LocalDateTime?,
    seconds: Long?,
): Boolean {
    if (at == null || seconds == null) return true
    val zone = TimeZone.currentSystemDefault()
    return at.toInstant(zone) <= now().toInstant(zone) + seconds.seconds
}

/** [identity] with the avatar the user gave its address, for the Send-from choices. */
internal fun ComposeOrigin.withOwnAvatar(identity: SendIdentity): SendIdentity =
    ownAvatar(identity.accountId, identity.sender.address)
        ?.let { identity.copy(sender = identity.sender.copy(avatar = it)) }
        ?: identity
