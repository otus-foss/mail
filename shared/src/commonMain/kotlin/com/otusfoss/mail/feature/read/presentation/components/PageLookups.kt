package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.feature.read.presentation.PageBody

/**
 * What was looked up about each page beside its body, by page id: its [failed] deliveries, and its
 * [images] on the relay route.
 */
@Stable
internal class PageLookups {
    val failed = mutableStateMapOf<String, List<FailedDelivery>>()
    val images = mutableStateMapOf<String, RelayImages>()
}

/**
 * Looks up what the card above the bar says about [page] and its [body] does not. A page's neighbors do
 * so too, so the card is complete once the page is on screen.
 */
@Composable
internal fun LookUpPage(
    lines: PageLines,
    page: MailMessage,
    body: PageBody,
    relayImages: RelayImages?,
) {
    val found = lines.act.found
    LookUpInvite(lines, page, (body as? PageBody.Loaded)?.content)
    LookUpFailures(lines, page)
    val reminders = lines.act.reminders
    LaunchedEffect(reminders) { reminders?.load() }
    LaunchedEffect(page.id, relayImages) {
        if (relayImages == null) found.images.remove(page.id) else found.images[page.id] = relayImages
    }
}
