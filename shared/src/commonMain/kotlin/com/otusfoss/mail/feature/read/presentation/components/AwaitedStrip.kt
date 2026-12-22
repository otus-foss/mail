package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.codes.domain.previewCode
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isInvite
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.read.presentation.InviteCards
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * Whether [page] may still get a strip of its own, which would take the date's place: the row says
 * that its mail has a code, a parcel or an invite and the body has not arrived, or the body has and
 * its invite file is still being read. [row] tells of a grouped parcel. Junk shows only a code.
 */
internal fun ReadState.awaitsStrip(
    page: MailMessage,
    row: MailMessage,
    junk: Boolean,
    invites: InviteCards,
): Boolean =
    when (val body = bodies.body(page)) {
        PageBody.Loading -> {
            page.previewCode() != null ||
                (!junk && (page.attributes.invite || row.shipmentPages.isNotEmpty() || page.previewShipment() != null))
        }

        is PageBody.Loaded -> {
            awaitsCard(page, junk, invites)
        }

        PageBody.Failed -> {
            false
        }
    }

/**
 * Whether the invite card of [page]'s calendar file may still come: the body is on its way, or the
 * file is still being looked at. Junk shows none.
 */
internal fun ReadState.awaitsCard(
    page: MailMessage,
    junk: Boolean,
    invites: InviteCards,
): Boolean =
    !junk &&
        when (val body = bodies.body(page)) {
            PageBody.Loading -> true
            is PageBody.Loaded -> body.content.attachments.any { it.isInvite } && invites.awaits(page.id)
            PageBody.Failed -> false
        }
