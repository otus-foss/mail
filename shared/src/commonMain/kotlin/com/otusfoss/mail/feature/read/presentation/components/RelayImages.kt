package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.otusfoss.core.designsystem.mail.read.html.shownImageAddresses
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadContext
import kotlinx.coroutines.withContext

/**
 * A page's images on the relay route: the remote [addresses] the page shows, null until read,
 * their [states], null until known or while the images do not show, and whether a failed
 * background attempt left queued images [retrying] later, such as while the relay is down.
 */
internal data class RelayImages(
    val addresses: List<String>?,
    val states: Map<String, ImageState>?,
    val retrying: Boolean = false,
) {
    /** The addresses the relay can load: `https:` only. */
    val secure: List<String> get() = addresses.orEmpty().filter { it.startsWith(HTTPS, ignoreCase = true) }

    /** Whether the page shows images the relay never loads, over `http:` or without a scheme. */
    val insecure: Boolean get() = addresses.orEmpty().any { !it.startsWith(HTTPS, ignoreCase = true) }

    /** Whether both the addresses and their states are known. */
    val known: Boolean get() = addresses != null && states != null
}

/**
 * [page]'s images on the relay route. The addresses come from the page as the view shows it, with
 * its quote unless [hideQuote], read off the main thread once per body; the states while [shown].
 */
@Composable
internal fun rememberRelayImages(
    read: ReadContext,
    page: MailMessage,
    body: PageBody,
    hideQuote: Boolean,
    shown: Boolean,
): RelayImages {
    val html = (body as? PageBody.Loaded)?.content?.html?.html
    val addresses by produceState<List<String>?>(null, html, hideQuote) {
        value = null
        if (html != null) {
            value =
                withContext(CpuScheduler.shared.on(WorkPriority.Immediate)) { shownAddresses(html, hideQuote) }
        }
    }
    return RelayImages(addresses, rememberRelayStates(read, page, shown), rememberRetrying(read, page, shown))
}

/** The image addresses of [html] as the Read view shows it, folded at its quote, which shows unless [hideQuote]. */
internal fun shownAddresses(
    html: String,
    hideQuote: Boolean,
): List<String> {
    val fold = htmlFold(html)
    return shownImageAddresses(fold.main, fold.quote?.takeUnless { hideQuote })
}

/**
 * The relay route's image states of [page], updated as background downloads finish, while [shown];
 * null while they are not, or not known yet. Observing them never starts a download.
 */
@Composable
private fun rememberRelayStates(
    read: ReadContext,
    page: MailMessage,
    shown: Boolean,
): Map<String, ImageState>? {
    val images = read.privacy.relay.images
    val states by produceState<Map<String, ImageState>?>(null, images, page.key, shown) {
        value = null
        when {
            !shown -> Unit
            images == null -> value = emptyMap()
            else -> images.states(page.key).collect { value = it }
        }
    }
    return states
}

/**
 * Whether [page]'s queued images wait for a retry after a failed background attempt, while
 * [shown]; false until known. Observing never starts a download.
 */
@Composable
private fun rememberRetrying(
    read: ReadContext,
    page: MailMessage,
    shown: Boolean,
): Boolean {
    val images = read.privacy.relay.images
    val retrying by produceState(false, images, page.key, shown) {
        value = false
        if (shown && images != null) images.retrying(page.key).collect { value = it }
    }
    return retrying
}

/** The message [MessageImages][com.otusfoss.mail.core.remoteimages.domain.MessageImages] knows this page by. */
internal val MailMessage.key: MessageKey get() = MessageKey(location.accountId, emailId)

private const val HTTPS = "https://"
