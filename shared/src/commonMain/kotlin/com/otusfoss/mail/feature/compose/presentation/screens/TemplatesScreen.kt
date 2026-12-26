package com.otusfoss.mail.feature.compose.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_file_text
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingPageRow
import com.otusfoss.mail.core.settings.domain.MailTemplate

/**
 * Settings › Mail behavior › Templates: each saved template with the start of its text. A tap on
 * one runs [onEdit], and the plus in the header [onAdd].
 */
@Composable
fun TemplatesScreen(
    templates: List<MailTemplate>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (MailTemplate) -> Unit,
) {
    Subpage(
        "Templates",
        onBack,
        action = {
            IconButton("Add template", onAdd, look = IconButtonLook.Bare) { Symbol(Res.drawable.symbol_add) }
        },
        // The empty state centers itself on the page, which a scrolling page cannot give it.
        scrolls = templates.isNotEmpty(),
    ) {
        if (templates.isEmpty()) {
            EmptyState("No templates yet", "Save text you send often.", Res.drawable.symbol_file_text)
        } else {
            // Rows sit against each other, without the page's gap between its parts.
            Column {
                templates.forEach { template ->
                    key(template.id) {
                        SettingPageRow(
                            template.name,
                            onOpen = { onEdit(template) },
                            description = template.preview,
                            fadesDescription = true,
                        )
                    }
                }
            }
        }
    }
}
