package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.mail.AUTHENTICATION_RESULTS_PROPERTY
import com.otusfoss.mail.core.mail.DELIVERED_TO_PROPERTY
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.LIST_ID_PROPERTY
import com.otusfoss.mail.core.mail.LIST_UNSUBSCRIBE_POST_PROPERTY
import com.otusfoss.mail.core.mail.LIST_UNSUBSCRIBE_PROPERTY
import com.otusfoss.mail.core.mail.ORIGINAL_TO_PROPERTY
import com.otusfoss.mail.core.mail.RECEIVED_PROPERTY
import com.otusfoss.mail.core.messages.data.toMessage
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.newsletters.data.ListAddresses
import com.otusfoss.mail.core.newsletters.data.listIdentifier
import com.otusfoss.mail.core.newsletters.data.listName
import com.otusfoss.mail.core.newsletters.data.unsubscribe
import com.otusfoss.mail.feature.subscriptions.domain.NewsletterMail
import kotlinx.datetime.TimeZone

/** What the Subscriptions page reads of an email: who sent it when, and its list headers. */
internal val NEWSLETTER_PROPERTIES =
    listOf(
        "id",
        "receivedAt",
        "mailboxIds",
        "from",
        "to",
        "cc",
        LIST_ID_PROPERTY,
        LIST_UNSUBSCRIBE_PROPERTY,
        LIST_UNSUBSCRIBE_POST_PROPERTY,
        DELIVERED_TO_PROPERTY,
        ORIGINAL_TO_PROPERTY,
        AUTHENTICATION_RESULTS_PROPERTY,
        RECEIVED_PROPERTY,
    )

/** Whose mail an email is, and what it is mapped with. */
internal class NewsletterOwner(
    val login: JmapLogin,
    /** The server domain DMARC results count from. */
    val serverSite: String,
    val zone: TimeZone,
    private val addresses: ListAddresses,
    /** The user's own addresses in this account, which Mail never sends an unsubscribe request to. */
    private val own: List<String>,
) {
    private val place = MailLocation("", login.name, login.id, login.username)

    /** [email] as one mail of a newsletter; null when it is from no list or has no date. */
    suspend fun mail(email: EmailObject): NewsletterMail? {
        val received = email.received?.takeIf { email.fromList } ?: return null
        val message = email.toMessage(place, zone, serverSite)
        val how = email.unsubscribe()?.let { addresses.sited(it) }
        return NewsletterMail(
            message,
            received,
            listIdentifier(email.listId),
            listName(email.listId),
            how?.usable(message.sender),
            email.deliveredAddresses,
            how?.site,
        )
    }

    /**
     * The routes that can work for [sender]; null when none can. Mail never writes to an address
     * that [ListAddresses] refuses, so a row with only that offers no Unsubscribe.
     */
    private suspend fun Unsubscribe.usable(sender: MailSender): Unsubscribe? {
        val mail = mail?.takeIf { addresses.find(it, sender, own) != null }
        return copy(mail = mail).takeIf { mail != null || web != null }
    }
}
