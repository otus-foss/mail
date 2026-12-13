package com.otusfoss.mail.core.remoteimages.data

/**
 * What one message's images may still use: [totalBytes] read in all, at most [perImage] each, and
 * at most [MAX_MESSAGE_REQUESTS] requests to at most [MAX_MESSAGE_HOSTS] hosts, redirects included.
 * Each request may open a relay tunnel, which spends a Privacy Pass token, so one message cannot
 * drain the token pool. Used by one fetch at a time. [onSpend] hears every charge.
 */
internal class MessageAllowance(
    private val totalBytes: Long,
    private val perImage: Long,
    private val onSpend: (Long) -> Unit = {},
) {
    private var spent = 0L
    private var requests = 0
    private val hosts = mutableSetOf<String>()

    /** The most bytes the next image may read. */
    fun nextCap(): Long = minOf(perImage, totalBytes - spent)

    /** Charges [count] bytes read, whether or not their image is kept. */
    fun spend(count: Long) {
        spent += count
        onSpend(count)
    }

    /** Counts a request to [host], or returns false when the message has used its requests or hosts. */
    fun admit(host: String): Boolean {
        val admitted = requests < MAX_MESSAGE_REQUESTS && (host in hosts || hosts.size < MAX_MESSAGE_HOSTS)
        if (admitted) {
            requests++
            hosts += host
        }
        return admitted
    }
}

/** The most requests, and so tunnels, one message's images may make, redirects included. */
const val MAX_MESSAGE_REQUESTS: Int = 48

/** The most distinct image hosts one message's images may reach, redirects included. */
const val MAX_MESSAGE_HOSTS: Int = 16
