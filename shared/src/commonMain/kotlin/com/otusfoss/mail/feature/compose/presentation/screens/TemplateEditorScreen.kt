package com.otusfoss.mail.feature.compose.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.otusfoss.core.designsystem.mail.compose.components.CompactSendButton
import com.otusfoss.core.designsystem.mail.compose.components.FormattingBar
import com.otusfoss.core.designsystem.mail.compose.components.RichTextField
import com.otusfoss.core.designsystem.mail.compose.components.formattingKeys
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.shared.actionbar.components.BarMorph
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputNote
import com.otusfoss.core.designsystem.shared.input.elements.isKeyboardUp
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.ActionBarTokens
import com.otusfoss.mail.feature.compose.presentation.TemplateEditorState
import com.otusfoss.mail.feature.compose.presentation.components.LinkSheet

/**
 * Edits one template's name and text, laid out like the signature editor. The round button saves
 * and goes [onBack]; it joins the formatting row while the text is typed. The header's delete
 * acts at once and hands [onDeleted] what brings the template back.
 */
@Composable
fun TemplateEditorScreen(
    editor: TemplateEditorState,
    onBack: () -> Unit,
    onDeleted: (undo: () -> Boolean) -> Unit,
) {
    LaunchedEffect(editor) { editor.follow() }
    DisposableEffect(editor) { onDispose { editor.close() } }
    val nameFocus = remember { FocusRequester() }
    // A new template starts at its name.
    LaunchedEffect(editor) { if (!editor.isStored && editor.name.isEmpty()) nameFocus.requestFocus() }
    var textFocused by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    val formatting = isKeyboardUp() && textFocused
    Subpage(
        "Template",
        onBack = {
            if (editor.leave()) {
                onBack()
            } else if (editor.needsName) {
                nameFocus.requestFocus()
            }
        },
        footer = {
            val save: @Composable () -> Unit = {
                SaveButton(editor.canSave) { if (editor.save()) onBack() }
            }
            BarMorph(formatting) { typing ->
                if (typing) {
                    FormattingBar(editor.text, onLink = { linking = true }, trailing = save)
                } else {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { save() }
                }
            }
        },
        action = if (editor.isStored) deleteAction { editor.delete()?.let(onDeleted) } else null,
    ) {
        Column(
            Modifier.padding(top = PageTokens.rowGap),
            verticalArrangement = Arrangement.spacedBy(PageTokens.contentInset),
        ) {
            InputField(
                "Name",
                editor.name,
                { editor.name = it },
                Modifier.focusRequester(nameFocus),
                note = editor.problem?.let { InputNote(it, announced = true) },
            )
            RichTextField(
                "Text",
                editor.text,
                Modifier
                    .formattingKeys(editor.text) { linking = true }
                    .onFocusChanged { textFocused = it.hasFocus },
            )
        }
    }
    if (linking) LinkSheet(editor.text.selectedText, editor.text::addLink) { linking = false }
}

private fun deleteAction(onDelete: () -> Unit): @Composable () -> Unit =
    {
        IconButton("Delete template", onDelete, look = IconButtonLook.Bare) { Symbol(Res.drawable.symbol_delete) }
    }

@Composable
private fun SaveButton(
    enabled: Boolean,
    onSave: () -> Unit,
) {
    Box(Modifier.height(ActionBarTokens.height)) {
        CompactSendButton("Save", onSave, enabled, icon = Res.drawable.symbol_check)
    }
}
