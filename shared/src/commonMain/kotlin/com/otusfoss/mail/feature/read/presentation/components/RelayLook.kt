package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.mail.read.html.LocalImage
import com.otusfoss.core.designsystem.mail.read.html.LocalImageState
import com.otusfoss.core.designsystem.mail.read.html.LocalImages
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_cloud_off
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.resources.symbol_hide_image
import com.otusfoss.core.designsystem.resources.symbol_hourglass_empty
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.settings.domain.usesRelay
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadState
import org.jetbrains.compose.resources.DrawableResource
import kotlin.coroutines.cancellation.CancellationException

/**
 * How the Read view shows a page's remote images on the relay route, where they come from the
 * device and a page never fetches anything. Each image's state comes from the relay's message
 * images; a load happens only when the user asks. Without the relay's message images, the view
 * offers no load.
 */
internal class RelayLook(
    private val read: ReadContext,
    private val state: ReadState,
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

    /** Show for [page]'s blocked [images], which loads them through the relay; null when there is nothing to load. */
    fun show(
        page: MailMessage,
        images: RelayImages,
    ): UiAction? = UiAction("Show") { load(page, images.secure) }.takeIf { canLoad(images) }

    /**
     * The kind of the word and the toast, and the load they offer, for a shown
     * [page] whose [images] are not all on the device; null when they are, or not known yet.
     */
    fun status(
        page: MailMessage,
        images: RelayImages,
    ): RelayStatus? {
        val states = images.states ?: return null
        val shown = images.secure.map { states[it] ?: ImageState.NotQueued }
        return bannerOf(shown, images.retrying)?.let { kind ->
            RelayStatus(kind, show(page, images)?.takeIf { kind.loads })
        }
    }

    /**
     * Says in a toast why an image of [page] is missing: blocked, with Show, while its images do not
     * show; else the status of its [images]; else, for an image the relay never loads, that it is
     * insecure.
     */
    fun prompt(
        page: MailMessage,
        images: RelayImages,
        shown: Boolean,
    ) {
        val status = status(page, images).takeIf { shown }
        // An insecure image alone has nothing to show through the relay, so it never offers Show.
        val blocked = !shown && (canLoad(images) || !images.insecure)
        val message =
            when {
                blocked -> ToastMessage(BLOCKED, show(page, images), group = ImagesPrompt)
                status != null -> ToastMessage(status.kind.toast, status.load, group = ImagesPrompt)
                images.insecure -> ToastMessage(INSECURE, group = ImagesPrompt)
                else -> null
            }
        if (message != null) read.effects.toasts.show(message)
    }

    /** Whether the user can load [images] through the relay: there is a relay, and an image it loads. */
    private fun canLoad(images: RelayImages): Boolean = read.privacy.relay.images != null && images.secure.isNotEmpty()

    /**
     * Shows [page]'s images and loads [urls] through the relay, in work that outlives the page. A
     * failed load says so in a toast.
     */
    private fun load(
        page: MailMessage,
        urls: List<String>,
    ) {
        val images = read.privacy.relay.images ?: return
        state.bodies.showImages(page)
        read.effects.launch {
            runCatching { images.loadNow(page.key, urls) }
                .onFailure { if (it is CancellationException) throw it }
                .onFailure { read.effects.toasts.show(ToastMessage(LOAD_FAILED)) }
        }
    }
}

/**
 * What the word about the images says on the relay route: its [icon], its short [label], the [toast]
 * text, and whether a tap [loads] them through the relay. Images still downloading offer no load, since
 * one is already on its way; once an attempt failed and they wait for a retry, they do.
 */
internal enum class RelayBanner(
    val icon: DrawableResource,
    val label: String,
    val toast: String,
    val loads: Boolean,
) {
    Downloading(
        Res.drawable.symbol_hourglass_empty,
        "Loading images",
        "Images are downloading in the background",
        loads = false,
    ),
    Retrying(
        Res.drawable.symbol_cloud_off,
        "Images will retry later",
        "The relay couldn't be reached; images will retry later",
        loads = true,
    ),
    Failed(Res.drawable.symbol_error, "Some images failed", "Some images couldn't be downloaded", loads = true),
    NotDownloaded(Res.drawable.symbol_hide_image, "Images not downloaded", "Images not downloaded", loads = true),
}

/** What the word about the images shows on the relay route: its [kind], and the [load] it offers. */
internal class RelayStatus(
    val kind: RelayBanner,
    val load: UiAction?,
) {
    fun word(): MailWord =
        MailWord(ImagesKey, kind.icon, kind.label, onClickLabel = "Load the images", onClick = load?.onClick)
}

/** The word about a page's images keeps its place while what it says changes. */
internal data object ImagesKey

/**
 * The kind for images in the [shown] states: still on their way, waiting for a retry when
 * [retrying], failed, or never downloaded, in that order; null when all are on the device.
 */
private fun bannerOf(
    shown: List<ImageState>,
    retrying: Boolean,
): RelayBanner? =
    when {
        ImageState.Queued in shown && retrying -> RelayBanner.Retrying
        ImageState.Queued in shown -> RelayBanner.Downloading
        ImageState.Failed in shown -> RelayBanner.Failed
        ImageState.NotQueued in shown -> RelayBanner.NotDownloaded
        else -> null
    }

/** The state [HtmlView][com.otusfoss.core.designsystem.mail.read.elements.HtmlView] draws for this image. */
private fun ImageState.local(cached: Boolean): LocalImageState =
    when (this) {
        ImageState.Cached -> if (cached) LocalImageState.Cached else LocalImageState.NotQueued
        ImageState.Queued -> LocalImageState.Queued
        ImageState.Failed -> LocalImageState.Failed
        ImageState.NotQueued -> LocalImageState.NotQueued
    }

internal const val BLOCKED = "Images blocked"
internal const val INSECURE = "Insecure images aren't loaded through the relay"
internal const val LOAD_FAILED = "Images couldn't be loaded"
