package com.otusfoss.mail.feature.notifications.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import com.otusfoss.mail.core.storage.decodedOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/**
 * A message that arrived unread in an inbox since the last check. An alert's buttons and their
 * queued work carry it as [encoded].
 */
@Serializable
data class NewMail(
    val loginId: String,
    val emailId: String,
    val sender: String,
    val subject: String,
    val preview: String,
    val receivedAt: Instant,
    /**
     * The To and Cc addresses and those the server delivered it to, which name the user's address
     * for Bcc and list mail, for previews chosen per address.
     */
    val recipients: List<String> = emptyList(),
    /**
     * Whether [recipients] may lack addresses, left out to fit [encoded] or never read, so previews
     * count it as sent to any address.
     */
    val recipientsPartial: Boolean = false,
    /** The roles of its account's mailboxes, such as Archive, which decide the alert's buttons. */
    val mailboxRoles: Set<MailboxRole> = emptySet(),
    /** Whether its account can send, so the alert can offer Reply. */
    val canSend: Boolean = false,
    /** The one-time code its subject or preview gives, which the alert offers to copy. */
    val code: String? = null,
    /** When that code ends and takes its alert with it; null when the mail does not say how long it works. */
    val codeExpiresAt: Instant? = null,
    /** How the alert interrupts, as the user's phone rules decided. */
    val level: AlertLevel = AlertLevel.Normal,
    /** Whether it is the user's own draft that came back, whose alert has no buttons. */
    val draft: Boolean = false,
    /** Whether a reminder brings the mail back with this alert, which may follow an earlier one of it. */
    val returned: Boolean = false,
) {
    /**
     * This alert as one line of JSON. WorkManager throws above 10,240 bytes, so the words are cut
     * short and a long list of addresses is left out whole, which [recipientsPartial] records.
     */
    fun encoded(): String = Json.encodeToString(carried())

    private fun carried(): NewMail {
        val fits = recipients.sumOf { it.length + 1 } <= MAX_CARRIED_ADDRESSES
        return copy(
            sender = sender.cutTo(MAX_CARRIED_SENDER),
            subject = subject.cutTo(MAX_CARRIED_SUBJECT),
            preview = preview.cutTo(MAX_CARRIED_PREVIEW),
            recipients = recipients.takeIf { fits }.orEmpty(),
            recipientsPartial = recipientsPartial || !fits,
        )
    }

    companion object {
        // Alerts and their queued work outlive an update, so a field another build added or dropped
        // must not lose them.
        private val lenient = Json { ignoreUnknownKeys = true }

        /** The alert [encoded] made, by this build or another; null for anything else. */
        fun decoded(line: String?): NewMail? = line?.decodedOrNull(NewMail.serializer(), lenient)
    }
}

/** The first [length] characters, without half of a pair at the end. */
internal fun String.cutTo(length: Int): String = take(length).dropLastWhile { it.isHighSurrogate() }

// What a button carries of each. A character takes at most 6 of WorkManager's 10,240 bytes, so
// these leave room for the ids.
private const val MAX_CARRIED_SENDER = 100
private const val MAX_CARRIED_SUBJECT = 300
private const val MAX_CARRIED_PREVIEW = 400
private const val MAX_CARRIED_ADDRESSES = 500

/**
 * Each login's Email state from the last check, keyed by login id. It is written at once, since a
 * process killed after the alerts post would otherwise post them again, dismissed ones included.
 */
object MailStateStore : StoreSpec<String, String>("states", TextCodec.Text, TextCodec.Text, commit = true)

/** A message the device has an alert for. */
data class AlertedMail(
    val loginId: String,
    val emailId: String,
)

/**
 * The device's new mail alerts. [show] and [clear] wait for each other, so call them off the main
 * thread.
 */
interface MailAlerts {
    /** The mail with an alert still showing. */
    fun showing(): Set<AlertedMail>

    fun show(mail: List<NewMail>)

    fun clear(mail: List<AlertedMail>)

    /** Clears every alert of the login [loginId], for an account that was removed. */
    fun forget(loginId: String) = clear(showing().filter { it.loginId == loginId })
}

/** Finds mail that arrived since the last check, and alerted mail the user has handled since. */
interface NewMailChecker {
    /**
     * Shows the new mail of every login, oldest first, and clears the alerts of mail that was read,
     * moved out of the inbox, or deleted, on this device or another. Then saves each login's state.
     * The first check of a login only saves its state. A login that fails keeps its old state, so
     * the next check reports its mail.
     */
    suspend fun check(alerts: MailAlerts)

    /**
     * Asks the server about the mail that has an alert showing, and clears the alerts of what was
     * read, moved out of the inbox, or deleted. It posts nothing and leaves the saved states alone,
     * so it may run whenever Mail has a reason to look. It asks nothing while no alert shows.
     */
    suspend fun clearHandled(alerts: MailAlerts)
}
