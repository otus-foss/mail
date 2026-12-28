package com.otusfoss.mail.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.avatar.ui.presentation.components.LocalWebsiteIcons
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.shared.pages.components.BottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.SlidingPages
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarSwipeArea
import com.otusfoss.core.designsystem.shared.sidebar.components.rememberSidebarState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.brand.AppIconStyle
import com.otusfoss.core.designsystem.theme.motion.LocalMotionScale
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.core.settings.presentation.components.rememberDateFormatter
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.messages.presentation.components.SortedMoveSheet
import com.otusfoss.mail.core.reminders.presentation.components.ReminderSheet
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.folders.presentation.components.SenderRuleSheets
import com.otusfoss.mail.feature.inbox.presentation.components.LaunchCover
import com.otusfoss.mail.feature.inbox.presentation.components.RestoredPlace
import com.otusfoss.mail.feature.updates.domain.InstalledBuild
import com.otusfoss.mail.feature.updates.presentation.NightlyUpdateState
import com.otusfoss.mail.feature.updates.presentation.components.BuildFooter
import com.otusfoss.mail.feature.updates.presentation.components.UpdateSheets
import com.otusfoss.mail.feature.updates.presentation.components.UpdateToastEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

@Composable
fun App(
    settings: SharedSettings = remember { SharedSettings() },
    services: MailServices = remember { MailServices() },
    behaviorState: MailBehaviorState = remember { MailBehaviorState() },
    build: InstalledBuild? = null,
) {
    val dateFormatter = rememberDateFormatter(settings.dateFormat)
    val currentDates = rememberUpdatedState(dateFormatter)
    // The start page is read once per launch; changing it in settings applies at the next launch.
    val start = remember(behaviorState) { behaviorState.behavior.startChoice }
    var page by rememberPage(start)
    val sidebar = rememberSidebarState()
    val scope = rememberCoroutineScope()
    val states = rememberMailStates(services, settings, behaviorState, scope) { currentDates.value }
    val nightly = rememberNightlyUpdate(services, build)
    var updateOpen by rememberSaveable { mutableStateOf(false) }
    // Each page keeps its own saved state, such as an inbox search, while another page is shown.
    val pages = rememberSaveableStateHolder()
    val navigation = rememberMailNavigation({ page = it }) { scope.launch { sidebar.open() } }
    AppEffects(services, states, behaviorState, start, navigation, current = { page }) { page = it }
    val onboarding = rememberOnboarding(states, behaviorState)
    // A launch that may open on the first run plays no launch animation, over it or after a rotation.
    val firstRun = rememberSaveable { !behaviorState.behavior.onboarded }
    val iconStyle = settings.appIcon?.style ?: AppIconStyle.Accent
    AppTheme(settings, dateFormatter, services.clock, behaviorState.behavior.avatars.websiteIcons) {
        Box(Modifier.fillMaxSize()) {
            if (onboarding) {
                // Another account is added where accounts live, not by running the setup again.
                OnboardingPage(states, settings) { page = MailPage.EmailAccounts }
            } else if (behaviorState.behavior.onboarded) {
                // Until the saved accounts say whether the first run shows, nothing does.
                BackToInbox(page) { page = MailPage.Inbox }
                // Subpages lead back to their parent, so only top-level pages swipe the sidebar open.
                SidebarSwipeArea(sidebar, enabled = page.parent == null) {
                    SlidingPages(page, depth = MailPage::depth) { shown ->
                        pages.PageState(shown, left = { page != shown }) {
                            MailPageContent(shown, states, settings, navigation)
                        }
                    }
                }
                BottomToasts(states.moveToasts.toasts)
                UpdateToastEffect(nightly, behaviorState.behavior.updateToasts, states.moveToasts.toasts) {
                    updateOpen = true
                }
                AppSidebar(
                    sidebar,
                    current = page.root,
                    states,
                    footer = { build?.let { BuildFooter(it, nightly, iconStyle) { updateOpen = true } } },
                    onSelect = {
                        navigation.go(it)
                        scope.launch { sidebar.close() }
                    },
                )
            }
            if (!firstRun) {
                LaunchCover(
                    states.list.feed,
                    iconStyle,
                    inbox = page == MailPage.Inbox,
                )
            }
        }
        AppSheets(states, nightly.takeIf { updateOpen }) { updateOpen = false }
    }
}

/** The app's states, showing the mail of the scope the user chose, which lasts for the process like the page. */
@Composable
private fun rememberMailStates(
    services: MailServices,
    settings: SharedSettings,
    behaviorState: MailBehaviorState,
    scope: CoroutineScope,
    dates: () -> DateFormatter,
): MailStates {
    var chosenScope by rememberSaveable(stateSaver = MailScopeChoiceSaver) {
        mutableStateOf<MailScopeChoice>(MailScopeChoice.All)
    }
    val states =
        remember(services, behaviorState) {
            MailStates(services, settings, scope, behaviorState, { chosenScope }, { chosenScope = it }, dates)
        }
    // Before the Inbox loads, which happens before its page is on screen.
    RestoredPlace(states.list.feed.place)
    return states
}

/** Keeps what [shown] saves for its next visit. A Write that was [left] is closed and has none. */
@Composable
private fun SaveableStateHolder.PageState(
    shown: MailPage,
    left: () -> Boolean,
    content: @Composable () -> Unit,
) {
    DisposableEffect(shown) { onDispose { if (shown is MailPage.Compose && left()) removeState(shown.stateKey) } }
    SaveableStateProvider(shown.stateKey, content)
}

/** The theme, font, motion speed, date format, time, website icons, and bottom clearance every page reads. */
@Composable
private fun AppTheme(
    settings: SharedSettings,
    dateFormatter: DateFormatter,
    clock: MailClock,
    websiteIcons: Boolean,
    content: @Composable () -> Unit,
) {
    OtusTheme(settings.theme.palette, settings.font.font) {
        CompositionLocalProvider(
            LocalMotionScale provides settings.animation.speed.scale,
            LocalDateFormatter provides dateFormatter,
            LocalMailClock provides clock,
            LocalWebsiteIcons provides websiteIcons,
            LocalBottomClearance provides remember { BottomClearance() },
            content = content,
        )
    }
}

/**
 * The sheets above every page: a reminder's time, sorting a move, a sender's rule, and installing
 * [nightly] while it is open.
 */
@Composable
private fun AppSheets(
    states: MailStates,
    nightly: NightlyUpdateState?,
    onUpdateClosed: () -> Unit,
) {
    ReminderSheet(states.list.reminders.choice)
    // Outlives the page a move closed, such as the open message.
    states.folders.sorting.sorted
        ?.let { SortedMoveSheet(it, onDismiss = states.folders.sorting::dismiss) }
    SenderRuleSheets(
        states.folders.senderRules,
        states.folders.all,
        states.folders.rules,
        known = states::knownAddresses,
    ) {
        states.folders.all.refresh()
        states.list.refreshAll()
    }
    if (nightly != null) InstallingUpdateSheets(nightly, states.moveToasts.toasts, states.work, onUpdateClosed)
}

/**
 * Back from another sidebar page returns to the inbox, through [onBack], so only the inbox's back
 * closes Mail. Pages and sheets shown later take back first.
 */
@Composable
private fun BackToInbox(
    page: MailPage,
    onBack: () -> Unit,
) {
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = page.parent == null && page != MailPage.Inbox,
        onBackCompleted = onBack,
    )
}

/**
 * Only nightly builds on a platform that can install one look for a newer nightly, each time Mail
 * comes on screen, because Android keeps the activity when the user leaves and returns to it.
 */
@Composable
private fun rememberNightlyUpdate(
    services: MailServices,
    build: InstalledBuild?,
): NightlyUpdateState? {
    val nightly = remember(services, build) { services.kept.nightly(build) }
    LaunchedEffect(nightly) {
        nightly ?: return@LaunchedEffect
        services.visibility.shown
            .filter { it }
            .collect { nightly.check() }
    }
    return nightly
}

/**
 * The [UpdateSheets], which install [nightly] in [scope] and say in [toasts] when that fails. The
 * sheet closes as the download starts, so the download runs in the process's scope, which also
 * outlives a recreated activity.
 */
@Composable
private fun InstallingUpdateSheets(
    nightly: NightlyUpdateState,
    toasts: ToastState,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    UpdateSheets(
        nightly,
        onInstall = {
            scope.launch { if (!nightly.install()) toasts.show(ToastMessage("Couldn't download the update")) }
        },
        onDismiss = onDismiss,
    )
}

/** Shows [toasts] at the bottom, above the page's action bar when it has one. */
@Composable
private fun BoxScope.BottomToasts(toasts: ToastState) {
    ToastHost(toasts, Modifier.align(Alignment.BottomCenter))
}
