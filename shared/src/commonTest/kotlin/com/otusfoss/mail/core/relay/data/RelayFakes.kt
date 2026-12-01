package com.otusfoss.mail.core.relay.data

import com.otusfoss.mail.core.relay.domain.RelayCredentials
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/** Hands out `PrivateToken token="t<n>"`, numbered from 1, and records what was rejected. */
class CountingCredentials(
    private val available: Int = Int.MAX_VALUE,
) : RelayCredentials {
    var handedOut = 0
        private set
    val rejected = mutableListOf<String>()

    override suspend fun next(endpoint: RelayEndpoint): String? {
        if (handedOut >= available) return null
        handedOut++
        return "PrivateToken token=\"t$handedOut\""
    }

    override suspend fun rejected(
        endpoint: RelayEndpoint,
        value: String,
    ) {
        rejected += value
    }
}

/**
 * A relay connection that answers with [answer] in pieces of [pieceBytes], each after [pauseMillis],
 * then reports the end, and keeps what was written to it.
 */
class ScriptedConnection(
    answer: ByteArray,
    private val pieceBytes: Int = PIECE_BYTES,
    private val pauseMillis: Long = 0,
) : RelayConnection {
    private val remaining = Buffer().apply { write(answer) }
    private val sent = Buffer()
    var closed = false
        private set

    val sentBytes: ByteArray get() = sent.copy().readByteArray()

    val written: String get() = sentBytes.decodeToString()

    override suspend fun read(buffer: ByteArray): Int {
        delay(pauseMillis)
        if (remaining.exhausted()) return -1
        val bytes = remaining.readByteArray(minOf(pieceBytes.toLong(), remaining.size, buffer.size.toLong()).toInt())
        bytes.copyInto(buffer)
        return bytes.size
    }

    override suspend fun write(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) {
        sent.write(bytes, offset, offset + length)
    }

    override fun close() {
        closed = true
    }

    private companion object {
        const val PIECE_BYTES = 7
    }
}

/** Always hands out [value]. */
class FixedCredentials(
    private val value: String,
) : RelayCredentials {
    override suspend fun next(endpoint: RelayEndpoint): String = value

    override suspend fun rejected(
        endpoint: RelayEndpoint,
        value: String,
    ) = Unit
}

/** A relay connection that takes what is written and never answers. */
class SilentConnection : RelayConnection {
    override suspend fun read(buffer: ByteArray): Int = awaitCancellation()

    override suspend fun write(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) = Unit

    override fun close() = Unit
}

/** Opens one [ScriptedConnection] per answer, in order; past the last, the relay is unreachable. */
class ScriptedConnector(
    vararg answers: String,
) : RelayConnector {
    private val pending = ArrayDeque(answers.toList())
    val opened = mutableListOf<ScriptedConnection>()

    override suspend fun connect(endpoint: RelayEndpoint): RelayConnection {
        val answer = pending.removeFirstOrNull() ?: throw RelayUnreachable("No relay")
        val connection = ScriptedConnection(answer.encodeToByteArray())
        opened += connection
        return connection
    }
}
