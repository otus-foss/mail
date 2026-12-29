package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.JmapException

/** [read]'s result, or null when the server refused that call. */
internal inline fun <T> unlessRefused(read: () -> T): T? =
    try {
        read()
    } catch (expected: JmapException.MethodError) {
        null
    }

/** [unlessRefused] for `/changes`, whose null drops what was saved: `serverUnavailable` is no refusal, so it throws. */
internal inline fun <T> unlessCannotFollow(read: () -> T): T? =
    try {
        read()
    } catch (error: JmapException.MethodError) {
        if (error.type == SERVER_UNAVAILABLE) throw error
        null
    }
