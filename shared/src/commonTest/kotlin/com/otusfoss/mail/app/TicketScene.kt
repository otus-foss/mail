package com.otusfoss.mail.app

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.messages.domain.BarButton
import com.otusfoss.mail.core.messages.domain.EmailChangeStore
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.offer
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.domain.upcomingFirst
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlin.time.Duration.Companion.seconds

/**
 * The app over one server, with tickets in three folders: `old`, filed in the Archive, today at
 * 7:00; `m1`, in the Inbox, today at 9:00; `paid`, in the user's Receipts, tomorrow. `m2` in the
 * Inbox has none. The device's cache and date decisions stay across [TicketScene]s.
 */
internal class TicketScene(
    private val scope: CoroutineScope,
    private val device: TicketDevice = TicketDevice(),
    behavior: MailBehaviorState = MailBehaviorState(),
    alerts: MailAlerts? = null,
) {
    val server = device.server
    val services =
        MailServices(
            adaLogins(),
            stores =
                MailDeviceStores(
                    cache = device.cache,
                    dates = DeviceStore(device.decisions, MailDateStore),
                    waiting = WaitingStores(changes = DeviceStore(device.changes, EmailChangeStore)),
                ),
            host = MailPlatform(alerts = alerts),
            // A JVM test has no main thread.
            main = Dispatchers.Unconfined,
            domains = testSuffixes(),
            createClient = {
                // The fake server takes one request at a time.
                JmapClient(
                    stalwartLike(
                        STALWART_SESSION,
                        emptyMap(),
                        {
                            device.held(it)
                            server.answer(it)
                        },
                        Dispatchers.Default.limitedParallelism(1),
                    ),
                )
            },
        )
    val states =
        MailStates(services, SharedSettings(), scope, behavior, { MailScopeChoice.All }, {}) { error("no dates") }
    val feed = states.list.feed

    init {
        services.dates.kept.add("ada", mapOf("old" to event(0, 7), "m1" to event(0, 9), "paid" to event(1, 8)))
    }

    /** The record of an event [days] from today at [hour]. */
    fun event(
        days: Int,
        hour: Int,
    ): DateRecord {
        val day = services.clock.today.plus(days, DateTimeUnit.DAY)
        return record(0, MailDate(DateKind.Event, day, LocalTime(hour, 0), source = DateSource.Booking))
    }

    /** Puts the email [id] on the server, in [box], as a newer mail of the conversation of [to]. */
    fun reply(
        id: String,
        to: String,
        box: String = "a",
    ) = device.server.add(emailAt(id, 10, box).replace("t-$id", "t-$to"))

    /** The rows of [list] in the order the screen gives them; a row put back stands last in the list itself. */
    fun ids(list: InboxFeedState = feed) = list.messages.upcomingFirst().map { it.emailId }

    fun row(
        id: String,
        list: InboxFeedState = feed,
    ) = list.messages.first { it.emailId == id }

    /** The toasts on screen, which the actions fill. */
    fun toasts() =
        services.moveToasts.toasts.messages
            .map { it.text }

    /** Runs the Undo of the newest toast. */
    fun undo() =
        requireNotNull(
            services.moveToasts.toasts.messages
                .last()
                .action,
        ).onClick()

    /** The offer of [button] on the rows [ids] of [list], as its swipe, bar, or menu runs it. */
    fun offer(
        button: BarButton = MailAction.Archive,
        vararg ids: String,
        list: InboxFeedState = feed,
    ) = ActionSubject(states.list.messageActions(list), ids.map { row(it, list) }).offer(button)

    fun putAway(id: String) =
        services.dates.kept.decisions[MessageKey("ada", id)]
            ?.awayUntil

    /** Loads the folders, then the Inbox, until it shows [top] first. */
    suspend fun open(vararg top: String) {
        states.folders.all.refresh()
        await {
            !states.folders.all.loading &&
                states.folders.all.accounts
                    .isNotEmpty()
        }
        feed.refresh()
        await { !feed.loading && ids().take(top.size) == top.toList() }
    }

    /** Waits for [state], passing on the state writes that no screen is there to apply. */
    suspend fun await(state: () -> Boolean) =
        withContext(Dispatchers.Default) {
            withTimeout(10.seconds) {
                while (!state()) {
                    Snapshot.sendApplyNotifications()
                    delay(10)
                }
            }
        }

    fun mailboxes(id: String) = server.email(id)?.get("mailboxIds")?.toString()

    fun search(scope: MailScope) = states.list.feedOf(scope, this.scope)
}

/** What outlasts a restart of the app: the server, the cache, the date decisions, and what waits to be sent. */
internal class TicketDevice(
    val server: FakeMailServer = ticketServer(),
    val cache: InMemoryMailCache = InMemoryMailCache(),
) {
    /** What an answer waits for, by request body; a test holds one back with it. */
    var held: suspend (String) -> Unit = {}
    val decisions = InMemoryStringMapStore()
    val changes = InMemoryStringMapStore()

    /** This device after the app was killed: a scene that still runs on this one writes nothing there. */
    fun restarted() =
        TicketDevice(server, cache).also {
            it.decisions.write(decisions.read())
            it.changes.write(changes.read())
        }
}

private fun ticketServer() =
    FakeMailServer(
        """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "z", "name": "Archive", "role": "archive"},
        {"id": "r", "name": "Receipts"}, {"id": "w", "name": "Work"},
        {"id": "t", "name": "Trash", "role": "trash"}, {"id": "j", "name": "Spam", "role": "junk"},
        {"id": "l", "name": "Read later"}""",
        listOf(emailAt("m1", 9), emailAt("m2", 8), emailAt("old", 1, "z"), emailAt("paid", 2, "r"))
            .joinToString(),
    )
