package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_hide_image
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.rows.components.DetailLine
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.orderedFolders
import com.otusfoss.mail.core.messages.presentation.actions.ActionSwitch
import com.otusfoss.mail.core.messages.presentation.fullLabel
import com.otusfoss.mail.feature.read.domain.LinkCheck
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * How the Read view's pages look: whether each one's remote images load, by the privacy setting,
 * the account's [known] people, still loading while null, and whether the page or the [row] is in
 * Spam; and every folder of the account by id, [folders], for the sender details. On the relay
 * route the images come from the device instead, and Show loads them through the relay.
 */
internal class ReadPageLook(
    private val read: ReadContext,
    private val state: ReadState,
    private val row: MailMessage,
    known: Set<EmailAddressKey>?,
    val folders: Map<String, MessageFolder>,
) {
    private val relay = RelayLook(read, state)

    /** Whether the pages' remote images may load. */
    val rule = ImageRule(read.privacy, state, row, known, folders)

    /** Checks where the pages' links go. */
    val links: LinkCheck get() = read.loads.links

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
        val load = rule.shows(page)
        if (relayImages == null) return PageImages(load, { askToShow(page) }.takeIf { !load && body.hasRemoteImages })
        val states = relayImages.states?.takeIf { load }
        val local = states?.let { relay.localImages(page, it) }
        val waiting = load && body.hasRemoteImages && states == null
        val onPlaceholder = { relay.prompt(page, relayImages, load) }.takeIf { body.hasRemoteImages }
        return PageImages(load = false, onPlaceholder, local, waiting)
    }

    /** [page]'s images on the relay route, see [rememberRelayImages]; null on the direct route or without any. */
    @Composable
    fun relayImages(
        page: MailMessage,
        body: PageBody,
        hideQuote: Boolean,
    ): RelayImages? =
        if (relay.on && body.hasRemoteImages) {
            rememberRelayImages(read, page, body, hideQuote, rule.shows(page))
        } else {
            null
        }

    /**
     * Asks in a toast whether to show [page]'s images, since a placeholder sits inside the message,
     * whose own styles can stretch it unseen over the text. The app draws the toast above the page,
     * so its Show is the user's choice. Another tap replaces the toast instead of adding one.
     */
    private fun askToShow(page: MailMessage) =
        read.effects.toasts.show(
            ToastMessage(BLOCKED, UiAction("Show") { state.bodies.showImages(page) }, group = ImagesPrompt),
        )

    /**
     * The word about [page]'s images: Show images while they are blocked, which leaves once they show.
     * It is there while the rule that may allow them is still loading too, when they are blocked all the
     * same.
     *
     * On the relay route, given [relayImages], the word loads them through the relay, and only says that
     * they are blocked where there is nothing to load. Shown images that are not all on the device have
     * their status instead, such as Loading images.
     */
    fun imagesWord(
        page: MailMessage,
        body: PageBody,
        relayImages: RelayImages? = null,
    ): MailWord? =
        when {
            !body.hasRemoteImages -> null
            rule.shows(page) -> relayImages?.let { relay.status(page, it) }?.word()
            else -> blockedWord(page, relayImages)
        }

    private fun blockedWord(
        page: MailMessage,
        relayImages: RelayImages?,
    ): MailWord {
        val show =
            when (relayImages) {
                null -> UiAction(SHOW_IMAGES) { state.bodies.showImages(page) }
                else -> relay.show(page, relayImages)
            }
        return MailWord(
            ImagesKey,
            Res.drawable.symbol_hide_image,
            if (show == null) BLOCKED else SHOW_IMAGES,
            onClick = show?.onClick,
        )
    }

    /**
     * Showing [page]'s blocked images this time, or hiding them again; null while it has none or its
     * sender may show them. The relay route only hides them, since its word says what a load does.
     */
    fun imagesSwitch(
        page: MailMessage,
        body: PageBody,
    ): ActionSwitch? {
        val bodies = state.bodies
        val shown = bodies.imagesShown(page)
        if (!rule.asks(page, body) || (relay.on && !shown)) return null
        return ActionSwitch(shown) { show -> if (show) bodies.showImages(page) else bodies.hideImages(page) }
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

private const val SHOW_IMAGES = "Show images"
