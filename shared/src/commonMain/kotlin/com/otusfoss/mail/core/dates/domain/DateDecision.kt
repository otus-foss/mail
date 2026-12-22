package com.otusfoss.mail.core.dates.domain

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.remoteimages.domain.MESSAGE_KEY_TEXT
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * What the user made of one mail's dates, on this device. [dates] are all its dates as the user left
 * them, none once removed, so a later finder changes nothing here; null leaves them as found.
 * [until] is the last day any of them named, those the user replaced too, so the decision outlasts
 * what the finder read. [putAway] is the day up to which the user put the mail's tickets away, so
 * that none until then holds its conversation on top of the Inbox.
 */
@Serializable
data class DateDecision(
    val dates: List<MailDate>?,
    val until: LocalDate,
    val putAway: LocalDate? = null,
) {
    /** Whether it says nothing, so that there is nothing to keep. */
    val isEmpty: Boolean get() = dates == null && putAway == null
}

/** Each mail's [DateDecision], written at once, since a lost correction brings a wrong date back. */
object MailDateStore : StoreSpec<MessageKey, DateDecision>(
    "mail_dates",
    MESSAGE_KEY_TEXT,
    TextCodec.json(DateDecision.serializer(), JmapJson),
    commit = true,
)
