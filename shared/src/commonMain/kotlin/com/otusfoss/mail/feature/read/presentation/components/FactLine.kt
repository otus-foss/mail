package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.mail.read.components.ContextLine
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_folder
import com.otusfoss.core.designsystem.resources.symbol_key
import com.otusfoss.core.designsystem.resources.symbol_newspaper
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.presentation.components.ONE_TIME_CODE
import com.otusfoss.mail.core.codes.presentation.components.rememberCodeCopy
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.ShownFolders
import com.otusfoss.mail.feature.read.presentation.ReadSheet

/** The line that says what [page] is about. */
@Composable
internal fun FactLine(
    lines: PageLines,
    page: MailMessage,
    fact: PageFact,
) {
    when (fact) {
        is PageFact.Code -> CodeLine(page, fact.code, lines.source.onDelete)
        is PageFact.Parcel -> ParcelLine(lines, page, fact)
        is PageFact.Invite -> PageInviteLine(lines, fact.card)
        is PageFact.Newsletter -> NewsletterLine(fact)
        is PageFact.AlsoIn -> AlsoInLine(fact.folders) { lines.state.sheet = ReadSheet.Folders }
    }
}

/**
 * The [page]'s one-time [code] with Copy, which leaves out its spaces and keeps it out of the
 * system's copy preview, then "Copied" with Delete, since the message has done its job. [onDelete] is
 * null where the message cannot go.
 */
@Composable
private fun CodeLine(
    page: MailMessage,
    code: SignInCode,
    onDelete: (() -> Unit)?,
) {
    val copyCode = rememberCodeCopy()
    var copied by remember(page.id) { mutableStateOf(false) }
    if (copied) {
        val delete = onDelete?.let { UiAction("Delete", onClick = it) }
        ContextLine(Res.drawable.symbol_check, "Copied", detail = code.shown, action = delete)
    } else {
        val copy =
            UiAction("Copy") {
                copied = true
                copyCode(code)
            }
        ContextLine(Res.drawable.symbol_key, code.shown, detail = ONE_TIME_CODE, action = copy)
    }
}

/** A mailing list with Unsubscribe, then "Unsubscribed" with "Archive 12" for its older mail. */
@Composable
private fun NewsletterLine(newsletter: PageFact.Newsletter) {
    if (newsletter.left) {
        val archive = UiAction("Archive ${newsletter.older}", onClick = newsletter.onAction)
        ContextLine(Res.drawable.symbol_check, "Unsubscribed", action = archive)
    } else {
        val leave = UiAction("Unsubscribe", onClick = newsletter.onAction)
        ContextLine(Res.drawable.symbol_newspaper, newsletter.title, action = leave)
    }
}

@Composable
private fun AlsoInLine(
    folders: ShownFolders,
    onClick: () -> Unit,
) {
    val start = if (folders.also) "Also in" else "In"
    ContextLine(
        Res.drawable.symbol_folder,
        "$start ${folderNames(folders.folders).joinToString { it.path.last() }}",
        open = false,
        onClickLabel = "Show the folders",
        onClick = onClick,
    )
}
