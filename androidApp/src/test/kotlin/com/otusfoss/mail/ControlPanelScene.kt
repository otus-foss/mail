package com.otusfoss.mail

import android.view.ViewGroup
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.settings.domain.QuickViewModule
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.MailboxSearch
import com.otusfoss.mail.feature.inbox.presentation.QuickViewContext
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen

/** The status bar of the design's phone, which Robolectric leaves out, so the panel can fill it. */
private const val STATUS_BAR_DP = 40
private const val KEYBOARD_DP = 300

/** A pull from the header row, past halfway to the tallest quick view, and too slow to count as a fling. */
private val PULL_FROM = 60.dp
private val PULL_TO = 360.dp
private const val PULL_MILLIS = 1_500L

internal fun palette(base: ThemeBase): OtusPalette = ThemeChoice(base).palette

/**
 * The inbox of [ControlPanelFixtures] in [palette], with its account stack and 33 conversations to
 * show, whose search offers [mailboxSearch]'s accounts and mailboxes, sorted into [categories]' pills.
 * It has an action bar when it gets [actions]. Pulled down, its panel shows [quick].
 */
internal fun AndroidComposeTestRule<*, MainActivity>.showControlInbox(
    palette: OtusPalette = OtusPalette.Otus,
    mailboxSearch: MailboxSearch = MailboxSearch(),
    categories: InboxCategories? = null,
    actions: MessageActions? = null,
    quick: QuickViewContext = QuickViewContext(QuickViewModule.Defaults, ControlPanelFixtures.quickTargets),
) {
    show {
        val scope = rememberCoroutineScope()
        val filters = remember { InboxFilterState(scope = scope, counter = { _, _ -> 33 }) }
        OtusTheme(palette) {
            CompositionLocalProvider(LocalToday provides PinnedToday) {
                InboxScreen(
                    ControlPanelFixtures.messages,
                    context =
                        inboxContext {
                            this.filters = filters
                            filterOptions = FilterPanelFixtures.options
                            this.scope = ControlPanelFixtures.scope()
                            this.mailboxSearch = mailboxSearch
                            this.categories = categories
                            this.quick = quick
                        },
                    messageActions = actions,
                )
            }
        }
    }
    withStatusBar()
}

/** The Read view of [ReadViewFixtures]' thread in [palette]. */
internal fun AndroidComposeTestRule<*, MainActivity>.showControlRead(palette: OtusPalette = OtusPalette.Otus) {
    val fixtures = ReadViewFixtures
    showRead(fixtures.threadRow, fixtures.actions(), fixtures.read(fixtures.thread), palette)
    withStatusBar()
}

/** [message]'s Read view in [palette] and the panel's text style. */
internal fun AndroidComposeTestRule<*, MainActivity>.showRead(
    message: MailMessage,
    actions: MessageActions,
    context: ReadContext,
    palette: OtusPalette = OtusPalette.Otus,
    onClose: () -> Unit = {},
) {
    show {
        OtusTheme(palette) {
            // The default is built once per JVM, in the locale of whichever test runs first.
            CompositionLocalProvider(LocalDateFormatter provides DateFormatter(localeIdentifier = "en-US")) {
                ProvideTextStyle(panelTextStyle()) {
                    MessageScreen(message, actions, context, onClose = onClose)
                }
            }
        }
    }
    waitForIdle()
}

/** Presses the system's Back. */
internal fun AndroidComposeTestRule<*, MainActivity>.back() {
    runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
    waitForIdle()
}

/** Hands the window a status bar inset, as a phone has, so the full-bleed panel pads below it. */
internal fun AndroidComposeTestRule<*, MainActivity>.withStatusBar() =
    withInsets(WindowInsetsCompat.Type.statusBars()) { Insets.of(0, (STATUS_BAR_DP * it).toInt(), 0, 0) }

/** Hands the window a keyboard's inset, which brings up what only shows while typing. */
internal fun AndroidComposeTestRule<*, MainActivity>.withKeyboard() =
    withInsets(WindowInsetsCompat.Type.ime()) { Insets.of(0, 0, 0, (KEYBOARD_DP * it).toInt()) }

private fun AndroidComposeTestRule<*, MainActivity>.withInsets(
    type: Int,
    insetsAt: (density: Float) -> Insets,
) {
    // After the first layout, which applies the window's own, empty insets.
    waitForIdle()
    runOnUiThread {
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(type, insetsAt(activity.resources.displayMetrics.density))
                .setVisible(type, true)
                .build()
        // The content view's child is the ComposeView, whose insets listener feeds WindowInsets.
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        ViewCompat.dispatchApplyWindowInsets(content.getChildAt(0), insets)
    }
    waitForIdle()
}

/** Pulls the panel down to its first stop, the quick view. */
internal fun AndroidComposeTestRule<*, MainActivity>.pullDownQuickView() {
    onRoot().performTouchInput {
        swipeDown(startY = PULL_FROM.toPx(), endY = PULL_TO.toPx(), durationMillis = PULL_MILLIS)
    }
    waitForIdle()
}

/** Drags the list up by [distance] past the touch slop and holds it there, so nothing settles. */
internal fun AndroidComposeTestRule<*, MainActivity>.holdScrolledBy(distance: Dp) {
    onRoot().performTouchInput {
        down(center)
        moveBy(Offset(0f, -viewConfiguration.touchSlop))
        moveBy(Offset(0f, -distance.toPx()))
    }
    waitForIdle()
}

/** Taps the search pill, which focuses the field, and on the inbox grows its search room. */
internal fun ComposeTestRule.openSearch(prompt: String = "Search mail") {
    onNodeWithContentDescription(prompt).performClick()
    waitForIdle()
}

/** Opens the page's search by its [prompt] and shows all results, so the list and the search pills show. */
internal fun ComposeTestRule.openSearchResults(prompt: String = "Search mail") {
    onNodeWithContentDescription(prompt).performClick()
    searchField().performImeAction()
    waitForIdle()
}

/** The search field on screen: the inbox's pill itself, or the field a page without a search room opens. */
internal fun ComposeTestRule.searchField(): SemanticsNodeInteraction = onNode(hasSetTextAction())
