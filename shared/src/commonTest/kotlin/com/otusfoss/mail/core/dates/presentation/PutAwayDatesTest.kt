package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.presentation.actions.offerMessage
import com.otusfoss.mail.testing.conversationOf
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Counts how often the decisions are written, and so grouped. */
private class CountingStore(
    private val inner: StringMapStore = InMemoryStringMapStore(),
) : StringMapStore by inner {
    var writes = 0
        private set

    override fun commit(values: Map<String, String>): Boolean {
        writes++
        return inner.commit(values)
    }
}

class PutAwayDatesTest {
    private val store = CountingStore()
    private val dates = MailDates(DeviceStore(store, MailDateStore)) { true }
    private val mails = (1..3).map { MessageKey("ada", "m$it") }

    init {
        dates.add("ada", mails.associate { it.emailId to record(1, leg(10)) })
    }

    @Test
    fun aConversationIsPutAwayAndBroughtBackInOneWriteEach() {
        val thread = conversationOf(mails.map { ThreadMember(it.emailId, setOf("inbox")) })
        val message = offerMessage("1").copy(conversation = thread)

        val undo = checkNotNull(dates.putAwayTickets(message, LocalDate(2027, 3, 10)))

        assertEquals(1, store.writes)
        assertEquals(3, dates.decisions.size)

        undo()

        assertEquals(2, store.writes)
        assertEquals(emptyMap(), dates.decisions)
    }
}
