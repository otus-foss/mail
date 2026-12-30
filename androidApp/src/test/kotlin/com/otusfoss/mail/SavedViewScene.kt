package com.otusfoss.mail

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.domain.SavedViewStore

/** The app signed in as Ada with saved views on the device, opened on the first view when there is one. */
internal class SavedViewScene(
    private val compose: AndroidComposeTestRule<*, out ComponentActivity>,
    vararg views: SavedView,
) {
    val store = DeviceStore(InMemoryStringMapStore(), SavedViewStore).apply { write(views.associateBy { it.id }) }
    val behavior =
        MailBehaviorState(
            initial =
                MailBehavior(
                    sidebar =
                        views
                            .map { SidebarPin.View(it.id) }
                            .fold(SidebarBehavior()) { sidebar, pin -> sidebar.withPinned(pin) }
                            .copy(startPage = views.firstOrNull()?.let { SidebarPin.View(it.id) } ?: SidebarPin.Inbox),
                ),
        )
    val layout get() = behavior.behavior.sidebar.layout
    private var running by mutableStateOf(true)
    private var saved by mutableStateOf(registry(null))
    val server = FakeFolderServer()
    private val services = server.services(views = store)

    fun show(
        settings: SharedSettings = SharedSettings(),
        fontScale: Float = 1f,
    ) {
        compose.show {
            if (running) {
                CompositionLocalProvider(
                    LocalToday provides PinnedToday,
                    LocalSaveableStateRegistry provides saved,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                ) {
                    App(settings, services = services, behaviorState = behavior)
                }
            }
        }
        compose.waitForNode(hasText("Welcome"))
        compose.waitForIdle()
    }

    /** Ends the app and starts it again with only what it saved, as after Android ends the process. */
    fun restart() {
        val kept = compose.runOnIdle { saved.performSave() }
        running = false
        compose.waitForIdle()
        saved = registry(kept)
        running = true
        compose.waitForIdle()
    }

    fun openFilters() = tap("Open filters", substring = true)

    fun openEditor() {
        openFilters()
        tap("Edit view")
    }

    /** Scrolls the open editor to its end, where Delete view is clear of the Save bar over the page. */
    fun scrollEditorToEnd() {
        compose.onNodeWithText("Delete view").performScrollTo()
        compose.onRoot().performTouchInput { swipeUp(startY = centerY) }
        compose.waitForIdle()
    }

    fun openSidebar() = tap("Open navigation")

    fun tap(
        description: String,
        substring: Boolean = false,
    ) {
        compose.onNodeWithContentDescription(description, substring = substring).performClick()
        compose.waitForIdle()
    }

    private fun registry(kept: Map<String, List<Any?>>?) = SaveableStateRegistry(kept) { true }

    companion object {
        val unread = SavedView("unread", "Unread receipts", InboxFilters(status = ReadStatus.Unread))

        val orders =
            SavedView(
                "receipts",
                "Orders",
                InboxFilters(folders = setOf(FolderRef("ada", "r", includeSubfolders = false))),
            )

        /** A view of Unread mail in a folder and an account that no longer exist. */
        val missing =
            unread.copy(
                filters = unread.filters.copy(account = "gone", folders = setOf(FolderRef("ada", "gone"))),
            )
    }
}
