package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.MailStateStore
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import kotlin.time.Instant

/** Saved check states, read and written in memory. */
internal class States(
    saved: Map<String, String> = emptyMap(),
) : InMemoryStringMapStore(saved) {
    val typed = DeviceStore(this, MailStateStore)
}

/** A check's own time, soon after the mail of these tests arrived. */
private val CHECKED_AT = Instant.parse("2026-10-14T08:01:00Z")

/** The device's alerts, with [alerted] already showing, and what was shown and cleared since. */
internal class Alerts(
    alerted: Set<AlertedMail> = emptySet(),
) : MailAlerts {
    private var current = alerted
    val shown = mutableListOf<NewMail>()
    val cleared = mutableListOf<AlertedMail>()

    /** How often mail was shown; alerts shown in one go ring together. */
    var rings = 0

    override fun showing() = current

    override fun show(mail: List<NewMail>) {
        rings++
        shown += mail
        current = current + mail.map { AlertedMail(it.loginId, it.emailId) }
    }

    override fun clear(mail: List<AlertedMail>) {
        cleared += mail
        current = current - mail.toSet()
    }
}

internal fun newMailChecker(
    connections: JmapConnections,
    states: States,
    findDates: Boolean = false,
    now: Instant = CHECKED_AT,
) = JmapNewMailChecker(connections, Mailboxes(InMemoryMailCache()), states.typed, now = { now }) { findDates }

/** Runs one check for Ada against a server answering API calls with [reply]; the alerts it showed. */
internal suspend fun checkMail(
    states: States,
    alerts: Alerts = Alerts(),
    session: String = STALWART_SESSION,
    reply: suspend (String) -> String,
): List<NewMail> {
    newMailChecker(adaConnections(session, api = reply), states).check(alerts)
    return alerts.shown
}

/** One email of an `Email/get` list, from Grace unless [name] says otherwise. */
internal fun emailJson(
    id: String,
    mailbox: String,
    keywords: String,
    name: String? = "Grace",
) = """{"id": "$id", "mailboxIds": {"$mailbox": true}, "keywords": $keywords,
        "from": [{${name?.let { "\"name\": \"$it\", " }.orEmpty()}"email": "grace@example.org"}],
        "subject": "Hello $id", "preview": "Preview", "receivedAt": "2026-10-14T08:00:00Z"}"""
