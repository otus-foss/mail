package com.otusfoss.mail.app

import com.otusfoss.mail.feature.folders.domain.FolderRuleRepository
import com.otusfoss.mail.feature.folders.domain.MailFacts
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.notifyLevel
import com.otusfoss.mail.feature.notifications.domain.AlertLevel
import com.otusfoss.mail.feature.notifications.domain.AlertRules

/**
 * The new-mail check's alert levels from the user's phone rules, kept on the device. A Notify
 * rule decides; mail no rule speaks for alerts as usual in the inbox and stays quiet elsewhere.
 */
internal fun phoneAlertRules(rules: FolderRuleRepository): AlertRules =
    AlertRules { facts ->
        val level =
            rules
                .keptRules(facts.loginId)
                .notifyLevel(
                    MailFacts(
                        facts.mailboxIds,
                        facts.from,
                        facts.to,
                        facts.cc,
                        facts.subject,
                        facts.listId,
                        facts.keywords,
                    ),
                )
        when (level) {
            null -> AlertRules.InboxOnly.level(facts)
            NotifyLevel.Off -> null
            NotifyLevel.Quiet -> AlertLevel.Quiet
            NotifyLevel.Normal -> AlertLevel.Normal
            NotifyLevel.Priority -> AlertLevel.Priority
        }
    }
