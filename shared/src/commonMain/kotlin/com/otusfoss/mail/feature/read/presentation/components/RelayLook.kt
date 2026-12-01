package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.otusfoss.core.designsystem.mail.read.elements.LocalImage
import com.otusfoss.core.designsystem.mail.read.elements.LocalImageState
import com.otusfoss.core.designsystem.mail.read.elements.LocalImages
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.resources.symbol_hide_image
import com.otusfoss.core.designsystem.resources.symbol_hourglass_empty
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmQuestion
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.remoteImageUrls
import com.otusfoss.mail.core.settings.domain.usesRelay
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadState
import org.jetbrains.compose.resources.DrawableResource

/**
 * How the Read view shows a page's remote images on the relay route, where they come from the
 * device and a page never fetches anything. Each image's state comes from the relay's message
 * images; a load happens only when the user asks, after [ask] warns that the sender sees its time.
 * Without [ask], the view offers no load.
 */
internal class RelayLook(
    private val read: ReadContext,
    private val state: ReadState,
    private val ask: ((ConfirmQuestion, () -> Unit) -> Unit)?,
) {
    /** Whether images take the relay route, which the user can change at any time. */
    val on: Boolean get() = read.privacy.route().usesRelay

    /** [page]'s images from the device, as their [states] say; an image the cache lacks counts as never queued. */
    fun localImages(
        page: MailMessage,
        states: Map<String, ImageState>,
    ): LocalImages {
        val cache = read.privacy.relay.cache
        val login = page.location.accountId
        return LocalImages(states.mapValues { (_, image) -> image.local(cached = cache != null) }) { url ->
            cache?.read(login, url)?.let { LocalImage(it.bytes, it.type.mediaType) }
        }
    }

    /**
     * Warns that the sender can see when [page]'s images are requested, then shows them and loads
     * them through the relay, in work that outlives the page. Without a warning, nothing loads.
     */
    fun load(
        page: MailMessage,
        body: PageBody,
    ) {
        val warn = ask ?: return
        warn(LOAD_QUESTION) {
            state.bodies.showImages(page)
            val images = read.privacy.relay.images ?: return@warn
            val urls =
                (body as? PageBody.Loaded)
                    ?.content
                    ?.html
                    ?.let { remoteImageUrls(it.html) }
                    .orEmpty()
            if (urls.isNotEmpty()) read.effects.launch { images.loadNow(page.key, urls) }
        }
    }

    /**
     * Says in a toast why [page]'s image is missing: blocked, with Show, while it does not show,
     * or the banner's status for its [shownStates], with its load. Both warn before they load.
     */
    fun prompt(
        page: MailMessage,
        body: PageBody,
        shownStates: Map<String, ImageState>?,
    ) {
        val status = shownStates?.let { status(page, body, it) }
        val message =
            if (status == null) {
                ToastMessage("Images blocked", UiAction("Show") { load(page, body) }, group = ImagesPrompt)
            } else {
                ToastMessage(status.text, status.load, group = ImagesPrompt)
            }
        read.effects.toasts.show(message)
    }

    /** The banner's mark, text, and load for a shown [page] whose images are not all on the device, or null. */
    fun status(
        page: MailMessage,
        body: PageBody,
        states: Map<String, ImageState>,
    ): RelayStatus? {
        val urls =
            (body as? PageBody.Loaded)
                ?.content
                ?.html
                ?.let { remoteImageUrls(it.html) }
                .orEmpty()
        val shown = urls.map { states[it] ?: ImageState.NotQueued }
        val load = UiAction("Load") { load(page, body) }.takeIf { ask != null }
        return when {
            ImageState.Queued in shown -> RelayStatus(Res.drawable.symbol_hourglass_empty, DOWNLOADING, null)
            ImageState.Failed in shown -> RelayStatus(Res.drawable.symbol_error, FAILED, load)
            ImageState.NotQueued in shown -> RelayStatus(Res.drawable.symbol_hide_image, NOT_DOWNLOADED, load)
            else -> null
        }
    }
}

/** What the images banner says on the relay route: its [icon], [text], and the [load] it offers. */
internal class RelayStatus(
    val icon: DrawableResource,
    val text: String,
    val load: UiAction?,
)

/**
 * The relay route's image states of [page], updated as background downloads finish, while [shown];
 * null while they are not, or not known yet. Observing them never starts a download.
 */
@Composable
internal fun rememberRelayStates(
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

private val MailMessage.key: MessageKey get() = MessageKey(location.accountId, emailId)

/** The state [HtmlView][com.otusfoss.core.designsystem.mail.read.elements.HtmlView] draws for this image. */
private fun ImageState.local(cached: Boolean): LocalImageState =
    when (this) {
        ImageState.Cached -> if (cached) LocalImageState.Cached else LocalImageState.NotQueued
        ImageState.Queued -> LocalImageState.Queued
        ImageState.Failed -> LocalImageState.Failed
        ImageState.NotQueued -> LocalImageState.NotQueued
    }

internal const val DOWNLOADING = "Images are downloading in the background"
internal const val FAILED = "Some images couldn't be downloaded"
internal const val NOT_DOWNLOADED = "Images not downloaded"

/** The warning before a load through the relay, which the sender can time. */
internal val LOAD_QUESTION =
    ConfirmQuestion(
        "Load through relay?",
        "The sender can see when the images are requested. The relay keeps your IP address from them.",
        "Load through relay",
    )
