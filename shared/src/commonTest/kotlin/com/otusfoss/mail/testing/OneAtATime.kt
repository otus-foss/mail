package com.otusfoss.mail.testing

import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.internal.SynchronizedObject
import kotlinx.coroutines.internal.synchronized

/**
 * Runs one block at a time, for a fake that several requests reach at once: the mock engine answers
 * on Ktor's threads. A block may run another one. A coroutine `Mutex` allows neither that nor
 * callers that cannot suspend.
 */
@OptIn(InternalCoroutinesApi::class)
internal class OneAtATime {
    private val lock = SynchronizedObject()

    operator fun <T> invoke(block: () -> T): T = synchronized(lock, block)
}
