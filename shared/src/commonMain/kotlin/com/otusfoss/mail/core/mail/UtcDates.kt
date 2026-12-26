package com.otusfoss.mail.core.mail

import kotlin.time.Instant

/**
 * [EmailObject.received] for a load that cannot go on without it. Throws [IllegalArgumentException], which
 * [com.otusfoss.core.jmap.jmapDecoding] reads as data the server got wrong.
 */
internal val EmailObject.receivedTime: Instant
    get() = received ?: throw IllegalArgumentException("receivedAt is not a date")
