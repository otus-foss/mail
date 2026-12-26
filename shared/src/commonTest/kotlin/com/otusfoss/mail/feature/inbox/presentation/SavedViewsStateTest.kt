package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.domain.SavedViewStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SavedViewsStateTest {
    private val store = DeviceStore(InMemoryStringMapStore(), SavedViewStore)
    private val views = SavedViewsState(store)
    private val unread = SavedView("1", "Work", InboxFilters(status = ReadStatus.Unread))

    @Test
    fun viewsOutlastTheAppAndListByName() {
        listOf(unread, SavedView("2", "bills", query = "bill"), SavedView("3", "Trips", query = "hotel"))
            .forEach(views::save)
        assertEquals(listOf("bills", "Trips", "Work"), SavedViewsState(store).views.map { it.name })
    }

    @Test
    fun renamingKeepsTheViewItsIdAndFilters() {
        views.save(unread)
        views.save(unread.copy(name = "Office"))
        assertEquals(listOf(unread.copy(name = "Office")), SavedViewsState(store).views)
    }

    @Test
    fun twoViewsWithOneNameStayApart() {
        val other = SavedView("2", "Work", query = "report")
        views.save(unread)
        views.save(other)
        views.delete("1")
        assertNull(views.of("1"))
        assertEquals(other, views.of("2"))
    }

    @Test
    fun withoutAStoreViewsLastAsLongAsTheState() {
        val memory = SavedViewsState()
        memory.save(unread)
        assertEquals(unread, memory.of("1"))
        memory.delete("1")
        assertEquals(emptyList(), memory.views)
    }
}
