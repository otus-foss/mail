package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.withMailAccount
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.concurrent.Volatile

/** Gives the bytes of a picture, from the device or the server. */
internal fun interface PictureLoader {
    /**
     * The bytes of [part], asked for as [type]; null when there are none. Throws a [JmapException]
     * when the server fails or sends more than [maxBytes].
     */
    suspend fun load(
        part: EmailBodyPart,
        type: String,
        maxBytes: Long,
    ): ByteArray?
}

/**
 * Loads the embedded pictures of one open mail of [loginId]: from [kept] where it has them, else from
 * the server. [savedAccountId] is the mail account the saved bodies came from, which finds kept
 * pictures while the server cannot be reached.
 */
internal class MessagePictures(
    private val connections: JmapConnections,
    private val loginId: String,
    private val savedAccountId: String?,
    private val kept: EmbeddedPictures?,
) : PictureLoader {
    /** The mail account a picture was downloaded from; null while none was. */
    @Volatile
    var downloadedFrom: String? = null
        private set

    private val lock = Mutex()
    private var server: Server? = null

    override suspend fun load(
        part: EmailBodyPart,
        type: String,
        maxBytes: Long,
    ): ByteArray? {
        val blobId = part.blobId ?: return null
        return keptPicture(blobId) ?: download(blobId, part.name, type, maxBytes)
    }

    private suspend fun keptPicture(blobId: String): ByteArray? =
        (savedAccountId ?: server().account?.id)?.let { kept?.read(pictureKey(loginId, it, blobId)) }

    private suspend fun download(
        blobId: String,
        name: String?,
        type: String,
        maxBytes: Long,
    ): ByteArray? {
        val server = server()
        val account = server.account ?: return null
        val bytes =
            server.turns.withPermit {
                account.connection.download(account.id, blobId, type, maxBytes, name ?: "image").bytes
            }
        downloadedFrom = account.id
        kept?.keep(pictureKey(loginId, account.id, blobId), bytes)
        return bytes
    }

    /** Asks for the account once, so a mail with many pictures does not wait offline for each. */
    private suspend fun server(): Server =
        lock.withLock { server ?: Server(connections.withMailAccount(loginId) { it }).also { server = it } }

    /** The mail [account], null when it cannot be reached, and how many downloads it takes at once. */
    private class Server(
        val account: MailAccount?,
    ) {
        val turns = Semaphore(account?.session?.maxConcurrentRequests.orPicturesAtOnce())
    }
}

/** The server's limit counts API requests (RFC 8620, section 2), but one that sets less than ours means it. */
private fun Long?.orPicturesAtOnce(): Int =
    (this ?: PICTURES_AT_ONCE.toLong()).coerceIn(1L, PICTURES_AT_ONCE.toLong()).toInt()
