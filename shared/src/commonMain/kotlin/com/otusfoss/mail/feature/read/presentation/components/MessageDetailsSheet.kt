package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.MailHeader

/**
 * View details: [message]'s raw headers from [loadHeaders], each name in `text2` over its value,
 * which the user can select and copy. It says so while they load and when they could not be loaded.
 */
@Composable
fun MessageDetailsSheet(
    message: MailMessage,
    loadHeaders: suspend () -> List<MailHeader>?,
    onDismiss: () -> Unit,
) {
    val headers by produceState<HeadersLoad>(HeadersLoad.Loading, message.id) {
        value = loadHeaders()?.let(HeadersLoad::Loaded) ?: HeadersLoad.Failed
    }
    SheetFrame("Details", onDismiss) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .sheetBodyInset(),
        ) {
            when (val load = headers) {
                HeadersLoad.Loading -> HeadersNote("Loading headers…")
                HeadersLoad.Failed -> HeadersNote("Couldn't load the headers. Check your connection.")
                is HeadersLoad.Loaded -> HeaderLines(load.headers)
            }
        }
    }
}

@Composable
private fun HeaderLines(headers: List<MailHeader>) {
    if (headers.isEmpty()) {
        HeadersNote("This message has no headers.")
        return
    }
    SelectionContainer {
        Column { headers.forEach { header -> HeaderLine(header) } }
    }
}

@Composable
private fun HeaderLine(header: MailHeader) {
    Column(Modifier.padding(vertical = SheetTokens.rowPadding)) {
        Text(header.name, color = OtusColors.text2, fontSize = SheetTokens.detailSize)
        Text(header.value.replace(FOLDED, " ").trim())
    }
}

@Composable
private fun HeadersNote(text: String) {
    Text(text, Modifier.padding(vertical = SheetTokens.gap), color = OtusColors.text2)
}

private sealed interface HeadersLoad {
    data object Loading : HeadersLoad

    data object Failed : HeadersLoad

    data class Loaded(
        val headers: List<MailHeader>,
    ) : HeadersLoad
}

/** A header continued on the next line, which reads as one line (RFC 5322, section 2.2.3). */
private val FOLDED = Regex("\\r?\\n[ \\t]+")
