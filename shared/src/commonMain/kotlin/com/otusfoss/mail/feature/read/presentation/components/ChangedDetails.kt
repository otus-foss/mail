package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.fullLabel
import com.otusfoss.mail.core.relations.domain.FactChange
import com.otusfoss.mail.core.relations.domain.FactField
import com.otusfoss.mail.core.relations.domain.MAX_FACT_TEXT
import com.otusfoss.mail.core.relations.domain.changedFacts
import com.otusfoss.mail.core.text.presentation.components.TextCorrection
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.plainPage
import kotlinx.coroutines.withContext

internal class ChangedDetails(
    private val changes: List<FactChange>,
    private val show: (FactChange) -> Unit,
) {
    fun inChunk(
        start: Int,
        chunk: String,
    ): List<TextCorrection> =
        changes.mapNotNull { change ->
            val range = change.old.range
            val local = (range.first - start)..(range.last - start)
            if (local.first >= 0 && local.last < chunk.length && chunk.substring(local) == change.old.value) {
                TextCorrection(local) { show(change) }
            } else {
                null
            }
        }
}

private fun PageLines.correctionSource(page: MailMessage): MailMessage? {
    val thread = source.row.conversation
    val enabled = look.showChanges && state.complete && conversation && thread?.codePages?.isEmpty() == true
    return if (enabled && !inJunk(page)) {
        state.pages.firstOrNull()?.takeIf { it.id != page.id && !inJunk(it) }
    } else {
        null
    }
}

/** Use only loaded conversation pages. A missing or edited source immediately removes the annotation. */
@Composable
internal fun PageLines.changedDetails(
    page: MailMessage,
    body: PageBody,
): ChangedDetails? {
    val latest = correctionSource(page)
    val old = latest?.let { body.fullText() }
    val new = latest?.let { state.bodies.body(it).fullText() }
    if (latest == null || old == null || new == null) return null
    return key(page, latest, old, new) {
        val changes by produceState(emptyList<FactChange>()) {
            value =
                withContext(CpuScheduler.shared.on(WorkPriority.Low)) {
                    changedFacts(page, old.displayedText(), latest, new.displayedText())
                }
        }
        var selected by remember { mutableStateOf<FactChange?>(null) }
        selected?.let { change ->
            ChangeSource(change, latest, { selected = null }) {
                selected = null
                val index = state.pages.indexOfFirst { it.id == change.replacement.messageId }
                if (index >= 0) turnTo(index)
            }
        }
        remember(changes) { if (changes.isEmpty()) null else ChangedDetails(changes) { selected = it } }
    }
}

private fun PageBody.fullText(): String? =
    (this as? PageBody.Loaded)
        ?.content
        ?.takeIf { !it.truncated && it.html == null }
        ?.text
        ?.takeIf { it.isNotBlank() && it.length <= MAX_FACT_TEXT }

private fun String.displayedText() = plainPage(this).chunks.joinToString("\n")

@Composable
private fun ChangeSource(
    change: FactChange,
    source: MailMessage,
    dismiss: () -> Unit,
    open: () -> Unit,
) {
    val title =
        when (change.field) {
            FactField.Departure -> "Departure changed"
            FactField.Meeting -> "Meeting moved"
            FactField.Gate -> "Gate changed"
            FactField.Room -> "Room changed"
        }
    SheetFrame(title, dismiss, done = UiAction("Open email", onClick = open)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).sheetBodyInset()) {
            Text("${change.old.value} → ${change.replacement.value}")
            Text(
                "${source.sender.shownName} · ${LocalDateFormatter.current.fullLabel(source.received)}",
                Modifier.padding(top = SheetTokens.gap, bottom = SheetTokens.rowPadding),
                color = OtusColors.text2,
                fontSize = SheetTokens.detailSize,
            )
            Text(change.evidence)
        }
    }
}
