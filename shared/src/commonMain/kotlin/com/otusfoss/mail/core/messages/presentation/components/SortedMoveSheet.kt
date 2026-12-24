package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_inbox
import com.otusfoss.core.designsystem.shared.controls.components.ButtonPair
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.people.components.PersonText
import com.otusfoss.core.designsystem.shared.rows.components.SummaryRow
import com.otusfoss.core.designsystem.shared.rows.elements.Caption
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.messages.presentation.OlderMail
import com.otusfoss.mail.core.messages.presentation.SortedMove

/**
 * Follows a move that added a rule: Undo puts everything back, and older inbox mail the rule
 * matches can move too. Leaving them, or dismissing the sheet, keeps the move and the rule.
 */
@Composable
internal fun SortedMoveSheet(
    move: SortedMove,
    onDismiss: () -> Unit,
) {
    var checking by remember(move) { mutableStateOf(true) }
    val older by produceState<OlderMail?>(null, move) {
        value = move.older()
        checking = false
    }
    val count = older?.count ?: 0
    SheetFrame(
        "Moved to ${move.folderName}",
        onDismiss,
        done =
            UiAction("Undo", onClick = {
                move.undo()
                onDismiss()
            }),
    ) {
        Column(
            Modifier.padding(bottom = SheetTokens.inset),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            PersonText(
                "New mail ${move.catches} will go there too.",
                move.person?.namedByAddress,
                Modifier.sheetInset(),
            )
            when {
                checking -> {
                    OlderMailRow("Checking Inbox and Archive…", "Older mail")
                }

                older == null -> {
                    Caption(
                        "Couldn't check Inbox and Archive for older mail.",
                        Modifier.sheetInset(),
                        heading = false,
                    )
                }

                count == 0 -> {
                    Caption("No older mail in Inbox or Archive matches.", Modifier.sheetInset(), heading = false)
                }

                else -> {
                    OlderMailRow(olderTitle(count), "In Inbox or Archive")
                }
            }
            if (checking || count > 0) {
                val moveOlder = {
                    older?.move?.invoke()
                    onDismiss()
                }
                ButtonPair(
                    UiAction("Leave them", onClick = onDismiss),
                    UiAction(
                        if (checking) "Move them too" else "Move $count too",
                        enabled = !checking,
                        onClick = moveOlder,
                    ),
                    Modifier.sheetInset(),
                )
            } else {
                ActionButton("Done", onDismiss, Modifier.sheetInset().fillMaxWidth())
            }
        }
    }
}

@Composable
private fun OlderMailRow(
    title: String,
    subtitle: String,
) {
    SummaryRow(title, subtitle, leading = { Symbol(Res.drawable.symbol_inbox) })
}

private fun olderTitle(count: Int): String =
    if (count == 1) "1 older message matches" else "$count older messages match"
