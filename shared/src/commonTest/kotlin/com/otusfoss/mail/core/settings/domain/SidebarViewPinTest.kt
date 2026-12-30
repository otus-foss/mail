package com.otusfoss.mail.core.settings.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class SidebarViewPinTest {
    private val view = SidebarPin.View("8f14e45f-ceea-467f-a0e6-1c2d3b4a5f60")

    @Test
    fun aLayoutKeepsAViewsPlaceAndSize() {
        val layout =
            SidebarLayout(pinned = listOf(view, SidebarPin.Inbox), sizes = mapOf(view to PinSize.Wide))
        val restored = SidebarLayout.decode(SidebarLayout.encode(layout))
        assertEquals(PinSize.Wide, restored.sizeOf(view))
        assertEquals(view, restored.pinned.first())
    }

    @Test
    fun aDeletedViewLeavesNoTrace() {
        val sidebar = SidebarBehavior().withPinned(view)
        assertEquals(view, sidebar.layout.pinned.last())
        val sized =
            sidebar.copy(layout = sidebar.layout.copy(sizes = mapOf(view to PinSize.Full)), startPage = view)
        assertEquals(SidebarBehavior(), sized.without(view))
    }
}
