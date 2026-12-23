package com.otusfoss.mail.app

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.feature.folders.data.RuleScripts
import com.otusfoss.mail.feature.folders.data.SieveRulesBesideReply
import com.otusfoss.mail.feature.folders.data.deviceZone
import com.otusfoss.mail.feature.outofoffice.data.JmapOutOfOfficeRepository
import com.otusfoss.mail.feature.outofoffice.presentation.OutOfOfficeState
import kotlinx.coroutines.CoroutineScope

/** The accounts' automatic replies, which keep the folder rules running beside them. */
internal fun outOfOfficeState(
    connections: JmapConnections,
    mailboxes: Mailboxes,
    scope: CoroutineScope,
    toasts: ToastState,
): OutOfOfficeState {
    val besideRules = SieveRulesBesideReply(RuleScripts(mailboxes, ::deviceZone))
    return OutOfOfficeState(JmapOutOfOfficeRepository(connections, besideRules), scope, toasts)
}
