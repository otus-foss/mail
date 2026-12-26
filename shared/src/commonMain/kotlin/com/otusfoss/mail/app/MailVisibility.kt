package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.presentation.MailClock
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.time.Duration

/**
 * Whether Mail is on screen, as the platform reports it; until it reports, Mail counts as shown.
 * Pushed server changes reload the open pages only while it is; see [reloadWhileShown]. [connections]
 * hears of it first, so what loads when Mail comes on screen finds no dead connection.
 */
class MailVisibility internal constructor(
    private val connections: ConnectionUpkeep = ConnectionUpkeep {},
) {
    private val visible = MutableStateFlow(true)
    private var screens = 0

    internal val shown: StateFlow<Boolean> = visible.asStateFlow()

    /** One of Mail's screens came up, as when its activity started. */
    fun show() {
        if (screens == 0) connections.shown()
        screens += 1
        visible.value = true
    }

    /**
     * One of Mail's screens went away, as when its activity stopped. Android stops an activity it
     * replaces, as after an app update, only once the new one has started, and Mail stays shown then.
     */
    fun hide() {
        screens = maxOf(screens - 1, 0)
        if (screens == 0) connections.hidden()
        visible.value = screens > 0
    }
}

/**
 * Runs [reload] for each of [changes] while [shown], and once when Mail shows again after changes
 * came while it was hidden, so a push in the background loads nothing.
 */
internal suspend fun reloadWhileShown(
    changes: Flow<Unit>,
    shown: StateFlow<Boolean>,
    reload: () -> Unit,
) {
    coroutineScope {
        var missed = false
        launch {
            changes.collect {
                if (shown.value) reload() else missed = true
            }
        }
        shown.collect { visible ->
            if (visible && missed) {
                missed = false
                reload()
            }
        }
    }
}

/** Runs [check] each time Mail comes on screen and then after each [wait] while it stays there. */
internal suspend fun checkWhileShown(
    shown: StateFlow<Boolean>,
    wait: () -> Duration,
    check: suspend () -> Unit,
) {
    shown.collectLatest { visible ->
        while (visible) {
            check()
            delay(wait())
        }
    }
}

/**
 * Runs [reload] when Mail comes on screen on another day than it last did, by the zone the phone is
 * in then. Lists stay in memory overnight, and which rows stand on top of one depends on the day.
 * While Mail stays on screen over midnight, rows stay where they are.
 */
internal suspend fun MailClock.reloadOnNewDay(
    shown: StateFlow<Boolean>,
    reload: () -> Unit,
) {
    read()
    var seen = today
    shown.filter { it }.collect {
        read()
        if (today != seen) {
            seen = today
            reload()
        }
    }
}

/** Moves this clock while Mail is [shown]: at once when it comes on screen, then at each full minute. */
internal suspend fun MailClock.followWhileShown(shown: StateFlow<Boolean>) {
    checkWhileShown(shown, ::untilNextMinute) { read() }
}
