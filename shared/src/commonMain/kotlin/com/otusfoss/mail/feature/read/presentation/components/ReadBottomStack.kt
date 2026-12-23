package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.animation.core.Transition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.designsystem.mail.read.components.AlsoInStrip
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailingList
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.folderHint
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.messages.domain.shownName
import com.otusfoss.mail.core.messages.presentation.shortLabel
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState
import com.otusfoss.mail.feature.read.presentation.subtitle

/**
 * The context strip above the action bar; the page's files are in the control panel. A page with
 * a one-time code shows its code strip, then shipment mail offers tracking, and a parcel's grouped
 * mails list there as its updates, each turning to its page with [onTurn], and a calendar
 * invitation shows its card, which [folds] open into the day. Otherwise the strip of the
 * conversation's date shows, over the thread strip in a conversation. A single message without a
 * date shows its newsletter strip when it can be left and is not spam, else the folders it is also
 * in, else nothing. Until the pages load, the row's message count tells a conversation from a single
 * message, so the strip does not change kind until the page's body shows a code, whose strip then
 * takes the thread strip's place on that page. Above them, a page in Sent names the recipients it
 * did not reach, and one that came back because nobody replied says so. The thread strip follows the
 * pages as [slide] turns them, and a drag on it turns them too. A swipe up opens the thread strip's
 * list or the folders sheet. [onFoldedHeight] gets the stack's height, which the page leaves room for
 * under its text.
 */
@Composable
internal fun ReadBottomStack(
    state: ReadState,
    current: Int,
    source: ReadStripSource,
    actions: ReadStripActions,
    slide: StripGestures,
    folds: StripFolds,
    onTurn: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onFoldedHeight: (Dp) -> Unit = {},
) {
    val page = state.pages.getOrNull(current) ?: return
    val content = (state.bodies.body(page) as? PageBody.Loaded)?.content
    val code = content?.signInCode
    // A grouped parcel's card always shows its newest update, whichever of its mails is on screen.
    val reported = if (source.row.shipmentPages.isEmpty()) null else state.parcelShipments()
    val junk = page.location.mailboxRole == MailboxRole.Junk || inJunk(page.location.mailboxIds, source.folders)
    val shipment = (reported?.values?.firstNotNullOfOrNull { it } ?: content?.shipment)?.takeUnless { junk }
    val invite = pageInvite(page, if (junk) emptyList() else content?.attachments.orEmpty(), actions)
    val date =
        dateTransition(
            state,
            source,
            actions.dates,
            taken = code != null || shipment != null || invite != null,
            awaited = state.awaitsStrip(page, source.row, junk, actions.invites),
            carded = page.key.takeIf { state.awaitsCard(page, junk, actions.invites) },
        )
    ReadStripStack(date, page.id, onFoldedHeight, modifier) {
        // On top, so that what follows stays in place when a reply takes it away.
        actions.reminders?.let { NoReplyStrip(page, it, source.today) }
        DeliveryStrip(page, source, actions)
        val updates = reported?.let { state.shipmentUpdates(it, current, source.today, onTurn) }.orEmpty()
        when {
            code != null -> CodeStrip(page, code, source)
            shipment != null -> ReadShipmentStrip(page.id, shipment, actions.openLink, updates)
            invite != null -> ReadInviteStrip(invite, state, folds, source.today)
            else -> DatedStrips(state, current, source, content, actions, slide, date)
        }
    }
}

/** The [date]'s strip over the thread strip, or for a single message in place of its newsletter and folders. */
@Composable
private fun DatedStrips(
    state: ReadState,
    current: Int,
    source: ReadStripSource,
    content: MessageContent?,
    actions: ReadStripActions,
    slide: StripGestures,
    date: Transition<ShownDate?>,
) {
    val conversation = state.messageCount(source.row) > 1
    ReadDateSlot(date, state, actions, source.reminder) {
        if (!conversation) ContextStrip(state, state.pages[current], source, content, actions, slide)
    }
    if (conversation) ConversationStrip(state, current, source, slide)
}

@Composable
private fun ContextStrip(
    state: ReadState,
    page: MailMessage,
    source: ReadStripSource,
    content: MessageContent?,
    actions: ReadStripActions,
    slide: StripGestures,
) {
    val unsubscribe = content?.unsubscribe?.takeUnless { inJunk(page.location.mailboxIds, source.folders) }
    if (unsubscribe != null) {
        val list by produceState<MailingList?>(null, page.id) { value = actions.list(page) }
        val title = content.listName ?: list?.name ?: page.sender.shownName
        ReadNewsletterStrip(
            title,
            list?.subtitle() ?: "Mailing list",
            actions.step(page, unsubscribe),
            list?.olderIds?.size ?: 0,
            onUnsubscribe = { actions.unsubscribe(page, unsubscribe) },
            onArchive = { list?.let { actions.archiveOlder(page, it) } },
        )
        return
    }
    val folders = folderHint(page.location.mailboxIds, source.folders, source.cameFrom).folders
    if (folders.isNotEmpty()) {
        AlsoInStrip(folderNames(folders), { state.sheet = ReadSheet.Folders }, slide.folders)
    }
}

/**
 * The recipients [page] did not reach, read once when it opens and only for mail in Sent; nothing
 * when it reached everyone or the server cannot say.
 */
@Composable
private fun DeliveryStrip(
    page: MailMessage,
    source: ReadStripSource,
    actions: ReadStripActions,
) {
    val sent = page.location.mailboxIds.any { source.folders[it]?.role == MailboxRole.Sent }
    val failed by produceState(emptyList<FailedDelivery>(), page.id, sent) {
        if (sent) value = actions.deliveries?.failed(page).orEmpty()
    }
    if (failed.isEmpty()) return
    val recipients = page.to + page.cc + page.bcc
    val names =
        failed.map { failure ->
            recipients.firstOrNull { it.address.equals(failure.address, ignoreCase = true) }?.shownName
                ?: failure.address
        }
    ReadDeliveryStrip(names, failed.first().reply)
}

/** How many messages [row]'s Read view pages through; until the pages load, the row's count says. */
internal fun ReadState.messageCount(row: MailMessage): Int =
    if (loaded) pages.size else row.conversation?.messageCount ?: 1

/**
 * The thread strip for the conversation at [current] of [source]'s row, its end naming the
 * conversation's other folders. A tap opens its message list.
 */
@Composable
internal fun ConversationStrip(
    state: ReadState,
    current: Int,
    source: ReadStripSource,
    slide: StripGestures,
) {
    val row = source.row
    val page = state.pages[current]
    val count = state.messageCount(row)
    val everyFolder =
        state
            .mailboxes(row)
            .values
            .flatten()
            .toSet()
    val folders = folderHint(everyFolder, source.folders, source.cameFrom)
    val open = { state.threadOpen = true }
    // Until the pages load, the row's count may name pages not here yet; the strip never shows them.
    val dates = LocalDateFormatter.current
    val pageAt = { index: Int ->
        val shown = state.pages.getOrNull(index) ?: page
        ThreadPosition(shown, index, count, dates.shortLabel(shown.received, source.today))
    }
    ReadThreadStrip(pageAt, current, count, folders, row.attributes.flagged, open, slide)
}
