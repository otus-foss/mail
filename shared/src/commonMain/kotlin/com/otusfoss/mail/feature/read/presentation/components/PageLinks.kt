package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import com.otusfoss.core.designsystem.mail.read.components.LinkAddress
import com.otusfoss.core.designsystem.mail.read.components.LinkSheet
import com.otusfoss.core.designsystem.mail.read.components.LinkWarningSheet
import com.otusfoss.core.designsystem.mail.read.html.HtmlLink
import com.otusfoss.core.designsystem.shared.controls.elements.openLink
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.text.presentation.setPlainText
import com.otusfoss.mail.feature.read.domain.LinkCheck
import com.otusfoss.mail.feature.read.domain.LinkReport
import com.otusfoss.mail.feature.read.domain.ShownAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What tapping and holding the links of a mail from [sender] does. A tap opens a link with [open]
 * unless [check] finds that its text names another site, or its text is unknown, which includes a
 * page that went to an address by itself; then, and on every hold, a sheet shows the address first.
 */
@Stable
internal class PageLinks(
    private val sender: MailSender,
    private val check: LinkCheck,
    private val scope: CoroutineScope,
    val open: (String) -> Unit,
) {
    /** The link whose sheet shows, and where it goes. */
    var held by mutableStateOf<Pair<HtmlLink, LinkReport>?>(null)

    fun tap(link: HtmlLink) {
        // A tapped number or mail address opens at once.
        if (!link.isWeb && link.text != null) return open(link.url)
        scope.launch {
            val report = report(link)
            // A link hidden from the check may show any text, so its address shows before it opens.
            val unsure = report.mixed || link.text == null
            if (report.claims != null || unsure) held = link to report else open(link.url)
        }
    }

    fun hold(link: HtmlLink) {
        scope.launch { held = link to report(link) }
    }

    private suspend fun report(link: HtmlLink) = check.report(link.url, link.text.orEmpty(), sender)
}

@Composable
internal fun rememberPageLinks(
    sender: MailSender,
    check: LinkCheck,
): PageLinks {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    return remember(sender, check, uriHandler) {
        PageLinks(sender, check, scope) { url -> openLink(uriHandler::openUri, url) }
    }
}

/** The sheet of the link that was held, or tapped while its text names another site. */
@Composable
internal fun PageLinks.Sheet() {
    val (link, report) = held ?: return
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val dismiss = { held = null }
    val openAndClose = {
        dismiss()
        open(link.url)
    }
    val opens = report.opens.toLinkAddress()
    val claims = report.claims?.toLinkAddress()
    if (claims != null) return LinkWarningSheet(claims, opens, openAndClose, dismiss)
    val copy: () -> Unit = {
        scope.launch {
            clipboard.setPlainText("Link", link.url)
            dismiss()
        }
    }
    LinkSheet(opens, copy, openAndClose, dismiss)
}

private fun ShownAddress.toLinkAddress() = LinkAddress(text, site)
