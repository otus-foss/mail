package com.otusfoss.mail.app

import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Has [close] close the server connections nothing uses once they may be dead, so the next request
 * does not wait on one: after another network, and when Mail comes on screen or starts background
 * work after more than [SHORT_ABSENCE] without either. Routers and servers forget a connection that
 * sleeps along with the phone, often without a sign of it. [now] is the clock on the wall, since
 * Android's monotonic one stands still while the phone sleeps. The platform calls it on any thread.
 */
class ConnectionUpkeep internal constructor(
    private val now: () -> Instant = Clock.System::now,
    private val close: () -> Unit,
) {
    /** When Mail was last known to be in use; null until then in this process, which has no connections yet. */
    @Volatile
    private var used: Instant? = null

    @Volatile
    private var shown = false

    /** The device's requests go over another network from now on. */
    fun networkChanged() = close()

    /** Work with Mail off screen starts, such as a check for new mail. On screen, its checks keep connections alive. */
    fun workStarts() {
        if (!shown) resume()
    }

    internal fun shown() {
        resume()
        shown = true
    }

    internal fun hidden() {
        used = now()
        shown = false
    }

    private fun resume() {
        val before = used
        val time = now()
        used = time
        // A clock set back hides how long it was, so that counts as long.
        if (before != null && time - before !in Duration.ZERO..SHORT_ABSENCE) close()
    }
}

/** No connection is worth replacing sooner: servers and routers keep idle ones for longer. */
private val SHORT_ABSENCE = 1.minutes
