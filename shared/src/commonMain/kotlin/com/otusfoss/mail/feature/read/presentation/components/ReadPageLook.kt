package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.otusfoss.core.designsystem.mail.read.components.ImageBanner
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_hide_image
import com.otusfoss.core.designsystem.resources.symbol_image
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmQuestion
import com.otusfoss.core.designsystem.shared.pages.elements.holdsSpace
import com.otusfoss.core.designsystem.shared.rows.components.DetailLine
import com.otusfoss.core.designsystem.shared.swipe.components.SwipeToDismiss
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.messages.domain.orderedFolders
import com.otusfoss.mail.core.messages.domain.showsRemoteImages
import com.otusfoss.mail.core.messages.presentation.fullLabel
import com.otusfoss.mail.feature.read.presentation.PageBodies
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * How the Read view's pages look: whether each one's remote images load, by the privacy setting,
 * the account's [known] people, still loading while null, and whether the page or the [row] is in
 * Spam; and every folder of the account by id, [folders], for the sender details. On the relay
 * route the images come from the device instead, and [ask] warns before the user loads them
 * through the relay; without it, the relay route offers no load.
 */
internal class ReadPageLook(
    private val read: ReadContext,
    private val state: ReadState,
    private val row: MailMessage,
    private val known: Set<EmailAddressKey>?,
    val folders: Map<String, MessageFolder>,
    ask: ((ConfirmQuestion, () -> Unit) -> Unit)? = null,
) {
    private val relay = RelayLook(read, state, ask)

    /**
     * Whether [page]'s remote images may load without asking; null while the known people that
     * decide it are loading. A folder the account does not list yet counts as Spam, so images wait
     * until it is known.
     */
    private fun allowed(page: MailMessage): Boolean? {
        val setting = read.privacy.setting()
        val people = known ?: if (setting == RemoteImages.Known) return null else emptySet()
        val boxes = page.location.mailboxIds + page.location.mailboxId + row.location.mailboxId - ""
        val inSpam = inJunk(boxes, folders) || boxes.any { it !in folders }
        return showsRemoteImages(
            setting,
            page.sender.address,
            page.sender.isVerified,
            people,
            read.privacy.allowed(),
            inSpam,
        )
    }

    private fun hasRemote(body: PageBody): Boolean = (body as? PageBody.Loaded)?.content?.html?.remoteContent == true

    /** Whether [page]'s images show: the rule allows them, or the user showed them. */
    private fun shows(page: MailMessage): Boolean = allowed(page) == true || state.bodies.imagesShown(page)

    /**
     * How [page]'s images show. On the relay route, given its [relayImages], the page never loads
     * them itself: it shows them from the device by their states, once known, and every placeholder
     * asks in a toast.
     */
    fun images(
        page: MailMessage,
        body: PageBody,
        relayImages: RelayImages? = null,
    ): PageImages {
        val load = shows(page)
        if (relayImages == null) return PageImages(load, { askToShow(page) }.takeIf { !load && hasRemote(body) })
        val states = relayImages.states?.takeIf { load }
        val local = states?.let { relay.localImages(page, it) }
        val waiting = load && hasRemote(body) && states == null
        val onPlaceholder = { relay.prompt(page, relayImages, load) }.takeIf { hasRemote(body) }
        return PageImages(load = false, onPlaceholder, local, waiting)
    }

    /** [page]'s images on the relay route, see [rememberRelayImages]; null on the direct route or without any. */
    @Composable
    fun relayImages(
        page: MailMessage,
        body: PageBody,
        hideQuote: Boolean,
    ): RelayImages? =
        if (relay.on && hasRemote(body)) rememberRelayImages(read, page, body, hideQuote, shows(page)) else null

    /**
     * Asks in a toast whether to show [page]'s images, since a placeholder sits inside the message,
     * whose own styles can stretch it unseen over the text. The app draws the toast above the page,
     * so its Show is the user's choice. Another tap replaces the toast instead of adding one.
     */
    private fun askToShow(page: MailMessage) =
        read.effects.toasts.show(
            ToastMessage("Images blocked", UiAction("Show") { state.bodies.showImages(page) }, group = ImagesPrompt),
        )

    /**
     * Whether [page]'s sender is not allowed to show remote images, so the ⋯ menu offers to always
     * show them, also after the user showed them this time. Not for a sender the server did not
     * confirm, since allowing that address would not load its images.
     */
    fun blocked(
        page: MailMessage,
        body: PageBody,
    ): Boolean = hasRemote(body) && allowed(page) == false && page.sender.isVerified

    /**
     * The banner above [page]'s text, below the sender details: images blocked with Show, or shown
     * this time with Hide, and Always for a confirmed sender; nothing once they are allowed. It
     * shows while the rule that may allow them is still loading too, when they are blocked all the
     * same, so the text below it does not move and reload once the rule answers. Zen mode hides it
     * but keeps its space, so the text does not move and reload; there a tap on an image's
     * placeholder asks in a toast, whose Show loads them.
     *
     * On the relay route, given [relayImages], Show loads them through the relay after a warning,
     * and appears only when there is something to load. Shown images that are not all on the device
     * get a banner of their status instead, such as Downloading images, and a shown page waits for
     * its images' states before it shows any banner. Each kind of banner swipes away on its own.
     */
    @Composable
    fun Banner(
        page: MailMessage,
        body: PageBody,
        relayImages: RelayImages? = null,
    ) {
        val shown = shows(page)
        val status = relayImages?.takeIf { shown }?.let { relay.status(page, it) }
        // A shown relay page waits for its images' states, so it never flashes Images shown.
        val waiting = relayImages != null && shown && !relayImages.known
        val nothingToSay = allowed(page) == true && status == null
        if (!hasRemote(body) || waiting || nothingToSay) return
        val bodies = state.bodies
        val kind = status?.kind?.name ?: PRIVACY_BANNER
        Dismissible(bodies, page, kind, Modifier.holdsSpace(read.display.zen())) {
            if (status != null) {
                ImageBanner(status.kind.icon, status.kind.banner, listOfNotNull(status.load))
            } else if (!bodies.imagesShown(page)) {
                val show =
                    if (relayImages == null) {
                        UiAction("Show") { bodies.showImages(page) }
                    } else {
                        relay.show(page, relayImages)
                    }
                ImageBanner(Res.drawable.symbol_hide_image, "Images blocked for privacy", listOfNotNull(show))
            } else {
                // Always shows this sender's images from now on, which the ⋯ menu names in full.
                ImageBanner(
                    Res.drawable.symbol_image,
                    "Images shown",
                    listOfNotNull(
                        UiAction("Hide") { bodies.hideImages(page) },
                        UiAction("Always") { read.privacy.allowSender(page.sender.address) }
                            .takeIf { page.sender.isVerified },
                    ),
                )
            }
        }
    }

    /**
     * Whether the page at [index] leaves its quoted text out: unless the user shows quotes, a page
     * with older pages in its conversation does, since a swipe shows them. Until the pages load,
     * the row's count says whether there are older ones, so the page's HTML is not loaded twice.
     */
    fun hidesQuote(index: Int): Boolean = !read.display.showQuotes() && index < state.messageCount(row) - 1

    /** [page]'s full record, with every folder it is in, the one shown included. */
    @Composable
    fun detailLines(page: MailMessage): List<DetailLine> =
        messageDetailLines(
            page,
            LocalDateFormatter.current.fullLabel(page.received),
            orderedFolders(page.location.mailboxIds, folders),
            onFolders = { state.sheet = ReadSheet.Folders },
            onPerson = read.services.person?.let { { person -> state.sheet = ReadSheet.Person(person) } },
        )
}

/**
 * [page]'s [banner], which swipes away like a toast, in either state; the images stay as they are, and
 * a tap on their placeholders still asks to show them. Once gone, its space stays, so the text the page leaves
 * room for does not move and reload.
 */
@Composable
private fun Dismissible(
    bodies: PageBodies,
    page: MailMessage,
    kind: String,
    modifier: Modifier,
    banner: @Composable () -> Unit,
) {
    var height by remember(page.id, kind) { mutableIntStateOf(0) }
    if (bodies.bannerDismissed(page, kind)) {
        Spacer(Modifier.height(with(LocalDensity.current) { height.toDp() }))
        return
    }
    SwipeToDismiss({ bodies.dismissBanner(page, kind) }, modifier.onSizeChanged { height = it.height }) { banner() }
}

/** The kind of the banner that blocks or shows images, which every route has. */
private const val PRIVACY_BANNER = "privacy"
