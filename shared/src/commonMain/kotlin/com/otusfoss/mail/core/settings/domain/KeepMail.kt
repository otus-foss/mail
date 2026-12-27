package com.otusfoss.mail.core.settings.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * How long the device keeps the message bodies of an account after they arrived; [age] is null to
 * keep them all. The values are in order, so a shorter time compares as less.
 */
enum class KeepMail(
    val age: Duration?,
) {
    Month(30.days),
    Quarter(90.days),
    Year(365.days),
    Everything(null),
    ;

    companion object {
        /** What an account keeps until the user chooses, and what every account kept before. */
        val Default = Quarter

        /** One line per login: the choice, a space, and the login's id, which may hold spaces itself. */
        fun encode(choices: Map<String, KeepMail>): List<String> =
            choices.map { (loginId, keep) -> "${keep.storageValue} $loginId" }

        /** The choices saved as [lines]; a line no build wrote is dropped, so its login keeps [Default]. */
        fun decode(lines: List<String>): Map<String, KeepMail> =
            lines
                .mapNotNull { line ->
                    val loginId = line.substringAfter(' ', missingDelimiterValue = "")
                    val keep = entries.firstOrNull { it.storageValue == line.substringBefore(' ') }
                    keep?.takeIf { loginId.isNotEmpty() }?.let { loginId to it }
                }.toMap()
    }

    private val storageValue: String
        get() = name.lowercase()
}

/** How long the device keeps the mail of [loginId]. */
fun MailBehavior.keptFor(loginId: String): KeepMail = keepMail[loginId] ?: KeepMail.Default

/** These settings with [loginId] keeping [keep]; the default is not saved. */
fun MailBehavior.keeping(
    loginId: String,
    keep: KeepMail,
): MailBehavior = copy(keepMail = if (keep == KeepMail.Default) keepMail - loginId else keepMail + (loginId to keep))

/**
 * These settings without what they hold for a removed login. The addresses last written from go
 * whole, since they do not say which login they belong to.
 */
fun MailBehavior.withoutAccount(loginId: String): MailBehavior =
    copy(
        keepMail = keepMail - loginId,
        list = list.copy(pills = list.pills.filterNot { it is InboxPill.Folder && it.accountId == loginId }),
        write = write.copy(recentFrom = emptyList()),
    )
