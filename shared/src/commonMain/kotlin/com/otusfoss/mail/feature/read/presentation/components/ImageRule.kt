package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.messages.domain.inJunk
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.messages.domain.showsRemoteImages
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadPrivacy
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * Whether a page's remote images may load, by the privacy setting, the account's [known] people,
 * still loading while null, and whether the page or the [row] is in Spam, as [folders] say.
 */
internal class ImageRule(
    private val privacy: ReadPrivacy,
    private val state: ReadState,
    private val row: MailMessage,
    private val known: Set<EmailAddressKey>?,
    private val folders: Map<String, MessageFolder>,
) {
    /**
     * Whether [page]'s remote images may load without asking; null while the known people that
     * decide it are loading. A folder the account does not list yet counts as Spam, so images wait
     * until it is known.
     */
    private fun allowed(
        page: MailMessage,
        senders: List<String> = privacy.allowed(),
    ): Boolean? {
        val setting = privacy.setting()
        val people = known ?: if (setting == RemoteImages.Known) return null else emptySet()
        val boxes = page.location.mailboxIds + page.location.mailboxId + row.location.mailboxId - ""
        val inSpam = inJunk(boxes, folders) || boxes.any { it !in folders }
        return showsRemoteImages(
            setting,
            page.sender.address,
            page.sender.isVerified,
            people,
            senders,
            inSpam,
        )
    }

    /** Whether [page]'s images show: the rule allows them, or the user showed them. */
    fun shows(page: MailMessage): Boolean = allowed(page) == true || state.bodies.imagesShown(page)

    /** Whether [page] has remote images that only the user can show, also after they did. */
    fun asks(
        page: MailMessage,
        body: PageBody,
    ): Boolean = body.hasRemoteImages && allowed(page) != true

    /**
     * Whether the ⋯ menu offers to always show the remote images of [page]'s sender: they are
     * blocked, also after the user showed them this time, and allowing the address would load them.
     * It would not with images set to Never, in Spam, or for an address the server did not confirm.
     */
    fun blocks(
        page: MailMessage,
        body: PageBody,
    ): Boolean =
        body.hasRemoteImages &&
            allowed(page) == false &&
            allowed(page, privacy.allowed() + page.sender.address) == true
}

/** Whether the text names images on other servers. */
internal val PageBody.hasRemoteImages: Boolean
    get() = (this as? PageBody.Loaded)?.content?.html?.remoteContent == true
