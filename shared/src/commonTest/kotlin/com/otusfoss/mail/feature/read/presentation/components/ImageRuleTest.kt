package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.feature.read.domain.KnownPeople
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadPrivacy
import com.otusfoss.mail.feature.read.presentation.ReadState
import com.otusfoss.mail.testing.mailMessage
import kotlin.test.Test
import kotlin.test.assertEquals

class ImageRuleTest {
    private val page =
        mailMessage(
            "m1",
            sender = MailSender("Grace", "grace@example.org", brandDomain = "example.org"),
            location = MailLocation("Inbox", "Ada", mailboxRole = MailboxRole.Inbox, mailboxId = "in"),
        )
    private val body = PageBody.Loaded(MessageContent("", false, MessageHtml("<img>", remoteContent = true)))

    private fun offersAlways(setting: RemoteImages): Boolean =
        ImageRule(
            ReadPrivacy({ setting }, { emptyList() }, KnownPeople { emptySet() }, {}),
            ReadState(page),
            page,
            known = emptySet(),
            folders = mapOf("in" to MessageFolder("in", listOf("Inbox"), role = MailboxRole.Inbox)),
        ).blocks(page, body)

    @Test
    fun alwaysShowImagesIsOfferedOnlyWhereItWouldLoadThem() {
        assertEquals(true, offersAlways(RemoteImages.Known))
        assertEquals(false, offersAlways(RemoteImages.Never))
    }
}
