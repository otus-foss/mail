package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.compose.elements.RichText
import com.otusfoss.core.designsystem.mail.compose.elements.insert
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.shared.overlays.components.InputSheet
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.rows.components.GroupRow
import com.otusfoss.core.designsystem.shared.rows.components.PreviewRow
import com.otusfoss.core.designsystem.shared.rows.components.RowGroup
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.domain.newTemplateId
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.TEMPLATE_NOT_SAVED
import com.otusfoss.mail.feature.compose.presentation.nameProblem

/**
 * The templates over Write. A tap inserts one into [body] at the cursor and closes the sheet. While
 * [body] has text, the last row saves it as a new template, on a page of this sheet.
 */
@Composable
internal fun TemplatesSheet(
    templates: TemplatesState,
    body: RichText,
    onDismiss: () -> Unit,
) {
    var saving by remember { mutableStateOf(false) }
    SheetFrame("Templates", onDismiss, done = null, closeButton = true) {
        TemplateChoices(
            templates.templates,
            onInsert = {
                body.insert(it.html)
                onDismiss()
            },
            onSave = { saving = true }.takeIf { body.text.isNotBlank() },
        )
        if (saving) SaveTemplateSheet(templates, body) { saving = false }
    }
}

/** The templates, or how to start while there are none, and the row that saves the text. */
@Composable
private fun ColumnScope.TemplateChoices(
    templates: List<MailTemplate>,
    onInsert: (MailTemplate) -> Unit,
    onSave: (() -> Unit)?,
) {
    Column(
        Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .sheetBodyInset(),
        verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
    ) {
        if (templates.isEmpty()) {
            Text(
                "Save text you send often, then insert it into any mail.",
                style = panelTextStyle(),
                color = OtusColors.text2,
            )
        } else {
            RowGroup(templates.map { { PreviewRow(it.name, it.preview, onClick = { onInsert(it) }) } })
        }
        if (onSave != null) {
            RowGroup(listOf({ GroupRow(Res.drawable.symbol_add, "Save this text as a template", onSave) }))
        }
    }
}

/** Asks what to call the text of [body], and saves it as a new template. */
@Composable
private fun SaveTemplateSheet(
    templates: TemplatesState,
    body: RichText,
    onDismiss: () -> Unit,
) {
    InputSheet(
        "Save template",
        "Name",
        "Save",
        onConfirm = {},
        onDismiss = onDismiss,
        problem = { templates.templates.nameProblem(it) },
        confirmIcon = null,
        beforeConfirm = { name ->
            val saved =
                templates.save(MailTemplate(newTemplateId(), name.trim(), body.htmlWithoutImages, body.text))
            if (saved) null else TEMPLATE_NOT_SAVED
        },
    )
}
