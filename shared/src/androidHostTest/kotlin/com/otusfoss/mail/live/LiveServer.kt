package com.otusfoss.mail.live

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapPolicy
import io.ktor.client.engine.HttpClientEngine
import org.junit.Assume.assumeTrue

/** The real server a run names with `-Dotus.live.*`, which `tools/live_servers/run.py` passes. */
internal data class LiveServer(
    val name: String,
    val url: String,
    val password: String,
    /** The account most tests use, and a second one that writes to it. */
    val user: String,
    val other: String,
    /** An account the server gives no contacts, Sieve, or submission, where it can. */
    val limited: String?,
    /** The server runs with very low limits, such as three objects per `/get`. */
    val limits: Boolean,
) {
    /** The address of [username], which some servers sign in without its domain. */
    fun address(username: String): String = if ('@' in username) username else "$username@example.org"

    companion object {
        /** The named server. Without one, the running test is reported as skipped. */
        fun named(): LiveServer {
            val name = property("server")
            assumeTrue("No -Dotus.live.server, so no live server test runs", name != null)
            return LiveServer(
                name = requireNotNull(name),
                url = requireNotNull(property("url")),
                password = requireNotNull(property("password")),
                user = requireNotNull(property("user")),
                other = requireNotNull(property("other")),
                limited = property("limited"),
                limits = property("limits") == "true",
            )
        }

        private fun property(key: String): String? = System.getProperty("otus.live.$key")
    }
}

/** The client the app uses, allowed to talk plain HTTP to a server on this machine. */
internal fun liveClient(engine: HttpClientEngine? = null): JmapClient =
    JmapClient(engine, JmapPolicy(allowInsecureHttp = true))
