package com.otusfoss.mail.feature.notifications.domain

/** How an alert interrupts: as usual, without sound, or ahead of other alerts. */
enum class AlertLevel { Normal, Quiet, Priority }

/** What the new-mail check knows of one unread message, for deciding its alert. */
data class AlertFacts(
    val loginId: String,
    /** The mailboxes it is in, by id. */
    val mailboxIds: Set<String>,
    /** Whether one of them is an inbox. */
    val inInbox: Boolean,
    val from: List<String>,
    val to: List<String>,
    val cc: List<String>,
    val subject: String,
    /** Its `List-Id` header, or null. */
    val listId: String?,
    val keywords: Set<String> = emptySet(),
)

/**
 * Decides each new message's alert: its level, or null for none. The app wires in the user's
 * phone rules (Core decision 0021); without them, only inbox mail alerts.
 */
fun interface AlertRules {
    suspend fun level(facts: AlertFacts): AlertLevel?

    companion object {
        /** Mail in an inbox alerts as usual, and other mail stays quiet. */
        val InboxOnly = AlertRules { facts -> AlertLevel.Normal.takeIf { facts.inInbox } }
    }
}
