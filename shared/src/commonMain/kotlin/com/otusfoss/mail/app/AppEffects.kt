package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.domain.usesRelay
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.compose.presentation.followRemovals
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

/** Everything the app loads and follows while it runs, for the page [current] shows, which [show] changes. */
@Composable
internal fun AppEffects(
    services: MailServices,
    states: MailStates,
    behaviorState: MailBehaviorState,
    start: SidebarPin,
    navigation: MailNavigation,
    current: () -> MailPage,
    show: (MailPage) -> Unit,
) {
    LoadEffects(states, behaviorState, start, current, show)
    // In work, which outlives the screen, as a removal the user starts does.
    LaunchedEffect(services) { services.work.launch { services.accounts.finishRemovals() } }
    LaunchedEffect(services) { services.clock.followWhileShown(services.visibility.shown) }
    val inbox = current() == MailPage.Inbox
    // Reload whenever the inbox is shown, including at launch.
    LaunchedEffect(inbox) {
        if (inbox) {
            states.list.feed.refresh()
            states.outOfOffice.refresh()
        }
    }
    ServerChangeEffects(services, states) { current() == MailPage.Inbox }
    AvatarEffects(states, behaviorState)
    ImageEffects(services, states, behaviorState)
    CategoryEffects(states, behaviorState)
    DateEffects(services, behaviorState)
    PageRequestEffects(services, states, show)
    MessageOpenEffects(states, navigation::go)
}

/**
 * Loads the rules and the folders at launch, and the folders again whenever Read later turns on or
 * off. Once the folders have loaded, a [start] page no account has gives way to the Inbox through
 * [show] while [current] still shows it.
 */
@Composable
private fun LoadEffects(
    states: MailStates,
    behaviorState: MailBehaviorState,
    start: SidebarPin,
    current: () -> MailPage,
    show: (MailPage) -> Unit,
) {
    // Rules decide whether an open message offers to start one. Turning on an automatic reply can rewrite their script.
    LaunchedEffect(states, states.outOfOffice.turnedOn) { states.folders.rules.refresh() }
    // Folders fill the sidebar. Turning Read later on finds or creates its folders; off unmarks them.
    LaunchedEffect(states, behaviorState.behavior.readLater) { states.folders.all.refresh() }
    StartPageFallback(start, states.folders.all, current, show)
}

/**
 * Opens with [show] the pages toasts ask for, including ones shown before the activity was
 * recreated. Messages an earlier run could not hand to the server go now, or wait in a toast.
 */
@Composable
private fun PageRequestEffects(
    services: MailServices,
    states: MailStates,
    show: (MailPage) -> Unit,
) {
    LaunchedEffect(services) { services.requests.pages.collect { show(it) } }
    LaunchedEffect(states) { states.compose.outgoing.resume { states.requests.pages.show(MailPage.Compose(it)) } }
    LaunchedEffect(services) { services.outbox.followRemovals(services.moveToasts.toasts) }
    LaunchedEffect(services) { sayRefusedMoves(services) }
    // Accounts load after launch, so filing scheduled mail waits for them.
    LaunchedEffect(states.accounts.accounts.map { it.id }) { states.compose.fileScheduled() }
}

/**
 * Says in a toast, while Mail is on screen, that the server refused moves which no page reported,
 * also those of a background run or an earlier process.
 */
private suspend fun sayRefusedMoves(services: MailServices) {
    val refused = services.stores.refusedMoves
    combine(services.visibility.shown, refused.arrivals) { shown, _ -> shown }
        .filter { it }
        .collect {
            val count = withContext(services.io) { refused.take() }
            if (count > 0) services.moveToasts.toasts.show(ToastMessage(refusedMovesNotice(count)))
        }
}

private fun refusedMovesNotice(count: Int): String =
    if (count == 1) "Couldn't move the message" else "Couldn't move $count messages"

/**
 * Shows mail that arrives or changes elsewhere without a pull: each push, and each change a check
 * every [SERVER_CHECK_INTERVAL] finds while Mail is on screen, reloads the folders, the
 * automatic replies, the open list pages, and the inbox while [inboxShown]; the inbox reloads anyway when shown. While
 * Mail is off screen, pushes wait, and one reload follows when it comes back. A push often follows
 * the user's own action, so the lists keep a notice about that action's failure. Alerts of mail
 * handled meanwhile go as Mail comes on screen and with each change its own check finds; a push
 * already has the new-mail check clear them.
 */
@Composable
private fun ServerChangeEffects(
    services: MailServices,
    states: MailStates,
    inboxShown: () -> Boolean,
) {
    LaunchedEffect(states) {
        reloadWhileShown(services.serverChanges.changes, services.visibility.shown) {
            states.compose.fileScheduled()
            services.work.launch { services.reminders.mailArrived() }
            states.folders.all.refresh()
            states.outOfOffice.refresh()
            states.list.refreshPages(keepReport = true)
            if (inboxShown()) states.list.feed.refresh(keepReport = true)
        }
    }
    // Each run is its own job: one that an account removal cancels must not end the collecting.
    LaunchedEffect(services) {
        services.visibility.shown
            .filter { it }
            .collect { launch { services.clearHandledAlerts() } }
    }
    // Push may not be set up or may not reach the device, so the open lists also look for changes.
    // A reminder can be due already when Mail comes on screen, as after the phone was off.
    LaunchedEffect(services) {
        services.visibility.shown
            .filter { it }
            .collect { launch { services.reminders.check() } }
    }
    // A new day moves tickets on and off the top, so every list loads again as after a change.
    LaunchedEffect(services) {
        services.clock.reloadOnNewDay(services.visibility.shown, services.serverChanges::changed)
    }
    LaunchedEffect(services) {
        checkWhileShown(services.visibility.shown, { SERVER_CHECK_INTERVAL }) {
            if (services.serverStates.changed()) {
                services.serverChanges.changed()
                launch { services.clearHandledAlerts() }
            }
        }
    }
}

/** How often Mail on screen asks the server whether mail changed. */
private val SERVER_CHECK_INTERVAL = 30.seconds

/** Keeps sender avatars in step with the avatar settings and the contacts' photos. */
@Composable
private fun AvatarEffects(
    states: MailStates,
    behaviorState: MailBehaviorState,
) {
    // Changing where avatars load from stops the lists' avatar lookups and looks again with the new choice.
    LaunchedEffect(states) {
        snapshotFlow { behaviorState.avatarOptions() }
            .drop(1)
            .collect { states.list.refreshAll() }
    }
    // Contacts load at launch so sender avatars can show their photos. Photos from all accounts
    // changes which of those photos the avatars take.
    LaunchedEffect(states) {
        states.contacts.cards.loadCards()
        snapshotFlow { behaviorState.behavior.avatars.allAccountPhotos }
            .drop(1)
            .collect { states.contacts.avatars.apply() }
    }
}

/**
 * Finds the images of new mail when a sync of the Inbox ends with a relay chosen, without fetching
 * them; only the platform's scheduler fetches, at each message's random time. A change of the image
 * route records when the route went on, or forgets the queue at once when it went back to direct.
 * Nothing runs when a message opens: the reader only observes the images.
 */
@Composable
private fun ImageEffects(
    services: MailServices,
    states: MailStates,
    behaviorState: MailBehaviorState,
) {
    LaunchedEffect(states) {
        snapshotFlow { states.list.feed.loading }
            .drop(1)
            .filter { loading -> !loading && behaviorState.behavior.read.imageRoute.usesRelay }
            .collect { services.remoteImages.syncFinished() }
    }
    LaunchedEffect(states) {
        snapshotFlow { behaviorState.behavior.read.imageRoute }
            .drop(1)
            .collect { services.remoteImages.routeChanged() }
    }
}

/**
 * Turning categories on sorts the mail already listed, which only a new list read does, so the
 * Inbox loads again. Turning them off needs nothing: the pills go and rows keep their order.
 */
@Composable
private fun CategoryEffects(
    states: MailStates,
    behaviorState: MailBehaviorState,
) {
    LaunchedEffect(states) {
        snapshotFlow { behaviorState.behavior.list.categories.enabled }
            .drop(1)
            .collect { on -> if (on) states.list.feed.refresh() }
    }
}

/**
 * Shows the dates in mail at launch, and a little later reads the bodies this version of the finder
 * has not read. Turning Find dates in mail on does the same; off, both do nothing. New mail is read
 * ahead after list loads; changing what it may do starts that over, as does the date model once it is
 * ready.
 */
@Composable
private fun DateEffects(
    services: MailServices,
    behaviorState: MailBehaviorState,
) {
    val read = behaviorState.behavior.read
    LaunchedEffect(services) {
        // Only a change is the user's own tap; the first value is what an earlier start left.
        snapshotFlow { behaviorState.behavior.read.usesDateModel }
            .withIndex()
            .collect { (index, wanted) -> services.dates.model.follow(wanted, asked = index > 0) }
    }
    LaunchedEffect(services) {
        services.visibility.shown
            .filter { it }
            .collect { services.dates.model.retry() }
    }
    LaunchedEffect(services, read.findDates, read.dateModel) {
        services.dates.load()
        delay(FIRST_LIST_TIME)
        services.dates.readMissing()
    }
    LaunchedEffect(services, read.findDates, read.prefetch, services.dates.model.version) {
        services.dates.readAhead(services.visibility.shown)
    }
}

/** The first seconds after launch belong to the first list. */
private val FIRST_LIST_TIME = 3.seconds
