package com.otusfoss.mail.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class ConnectionUpkeepTest {
    private var now = Instant.parse("2026-12-26T08:00:00Z")
    private var closed = 0
    private val connections = ConnectionUpkeep({ now }) { closed++ }
    private val visibility = MailVisibility(connections)

    @Test
    fun theFirstStartOfAProcessClosesNothing() {
        visibility.show()
        assertEquals(0, closed)
    }

    @Test
    fun onlyARealAbsenceClosesConnections() {
        visibility.show()
        repeat(5) { awayFor(20.seconds) }
        assertEquals(0, closed, "Switching between apps keeps them")
        awayFor(2.minutes)
        assertEquals(1, closed)
    }

    @Test
    fun aClockSetBackMeanwhileCountsAsAbsence() {
        visibility.show()
        awayFor(-1.hours)
        assertEquals(1, closed)
    }

    @Test
    fun aRecreatedScreenIsNoReturn() {
        visibility.show()
        now += 1.hours
        visibility.show()
        visibility.hide()
        assertEquals(0, closed)
    }

    @Test
    fun connectionsCloseBeforeTheScreenLoads() {
        lateinit var screen: MailVisibility
        var shownAtClose = true
        screen = MailVisibility(ConnectionUpkeep({ now }) { shownAtClose = screen.shown.value })
        screen.show()
        screen.hide()
        now += 1.hours
        screen.show()
        assertFalse(shownAtClose)
    }

    /** WorkManager starts the process without a screen, and Mail counts as shown until one reports. */
    @Test
    fun backgroundWorkClosesThemWithoutAnyScreenBefore() {
        connections.workStarts()
        now += 10.seconds
        connections.workStarts()
        assertEquals(0, closed, "Work right after other work keeps its connection")
        now += 15.minutes
        connections.workStarts()
        assertEquals(1, closed)
    }

    @Test
    fun backgroundWorkWhileMailIsShownClosesNothing() {
        visibility.show()
        now += 15.minutes
        connections.workStarts()
        assertEquals(0, closed)
    }

    @Test
    fun anotherNetworkAlwaysClosesThem() {
        visibility.show()
        connections.networkChanged()
        assertEquals(1, closed)
    }

    private fun awayFor(time: Duration) {
        visibility.hide()
        now += time
        visibility.show()
    }
}
