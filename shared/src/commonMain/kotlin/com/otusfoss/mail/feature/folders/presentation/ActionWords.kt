package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.mail.folders.components.RuleChipLine
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_all_inbox
import com.otusfoss.core.designsystem.resources.symbol_filter_alt
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.resources.symbol_notifications_off
import com.otusfoss.core.designsystem.resources.symbol_report
import com.otusfoss.core.designsystem.resources.symbol_schedule
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.presentation.components.kind
import org.jetbrains.compose.resources.DrawableResource

/** An action as a rule chip, such as "File into" with bright "CI". */
fun RuleAction.chipLine(folders: FolderNames): RuleChipLine =
    when (this) {
        is RuleAction.FileInto -> chip("File into", folders.shown(folderId))
        is RuleAction.AlsoFile -> chip("Also file into", folders.shown(folderId))
        RuleAction.Spam -> chip("Move to Spam")
        RuleAction.MarkRead -> chip("Mark read")
        RuleAction.Flag -> chip("Flag")
        is RuleAction.Label -> chip("Label", keyword)
        is RuleAction.Forward -> chip("Forward to", address)
        is RuleAction.Notify -> chip("Notify", level.label)
        is RuleAction.PutInCategory -> chip("Category", path.text)
        is RuleAction.RelevantFor.Lasting -> chip("Needs me for", duration.toString())
        is RuleAction.RelevantFor.UntilField -> chip("Needs me until", field)
        is RuleAction.Extract -> chip("Show only", pattern)
        RuleAction.MuteThread -> chip("Mute conversation")
    }.copy(icon = icon)

/** The icon at the start of an action's chip. */
private val RuleAction.icon: DrawableResource
    get() =
        kind?.icon ?: when (this) {
            RuleAction.Spam -> Res.drawable.symbol_report
            is RuleAction.Notify -> Res.drawable.symbol_notifications
            is RuleAction.PutInCategory -> Res.drawable.symbol_all_inbox
            is RuleAction.RelevantFor -> Res.drawable.symbol_schedule
            is RuleAction.Extract -> Res.drawable.symbol_filter_alt
            else -> Res.drawable.symbol_notifications_off
        }

val NotifyLevel.label: String
    get() =
        when (this) {
            NotifyLevel.Normal -> "Normal"
            NotifyLevel.Quiet -> "Quietly"
            NotifyLevel.Off -> "Never"
            NotifyLevel.Priority -> "With priority"
        }
