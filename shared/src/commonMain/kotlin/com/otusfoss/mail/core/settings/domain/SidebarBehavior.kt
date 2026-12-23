package com.otusfoss.mail.core.settings.domain

/**
 * How the sidebar is arranged, and the [startPage] mailbox Mail opens on; while no account has it,
 * Mail opens on the Inbox and keeps the choice.
 */
data class SidebarBehavior(
    val layout: SidebarLayout = SidebarLayout(),
    val startPage: SidebarPin = SidebarPin.Inbox,
) {
    /** Shows [pin] last in the sidebar, once. */
    fun withPinned(pin: SidebarPin): SidebarBehavior = copy(layout = layout.copy(pinned = layout.pinned - pin + pin))

    /** Forgets everything about [pin], whose page is gone for good. */
    fun without(pin: SidebarPin): SidebarBehavior =
        copy(
            layout = layout.copy(pinned = layout.pinned - pin, sizes = layout.sizes - pin),
            startPage = if (startPage == pin) SidebarPin.Inbox else startPage,
        )
}
