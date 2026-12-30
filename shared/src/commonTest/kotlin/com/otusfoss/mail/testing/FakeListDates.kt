package com.otusfoss.mail.testing

import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.datesFrom
import com.otusfoss.mail.core.dates.presentation.events
import com.otusfoss.mail.core.dates.presentation.withEventOn
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.data.ListDates
import kotlinx.datetime.LocalDate

/** Dates that are there once [load] ran, as the ones saved on a device are. */
internal class FakeListDates(
    val kept: MailDates = MailDates(store = null) { true },
    private val saved: MailDates.() -> Unit = {},
) : ListDates {
    val gone = mutableSetOf<MessageKey>()
    private var loaded = false

    override fun withEventOn(days: ClosedRange<LocalDate>) = kept.withEventOn(days)

    override fun withDateFrom(day: LocalDate) = kept.datesFrom(day).keys

    override fun dates(mail: MessageKey) = kept[mail]

    override fun events(mail: MessageKey) = kept.events(mail)

    override fun speaksFor(mail: MessageKey) = kept.speaksFor(mail)

    override fun changed(mail: MessageKey) =
        kept.decisions[mail]?.let { it.dates != null && it.awayUntil == null } == true

    override fun putAway(mail: MessageKey) = kept.decisions[mail]?.awayUntil

    override suspend fun load() {
        if (!loaded) kept.saved()
        loaded = true
    }

    override suspend fun gone(mails: Set<MessageKey>) {
        gone += mails
        kept.drop(mails)
    }
}
