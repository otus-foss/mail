package com.otusfoss.mail.testing

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import kotlinx.coroutines.CoroutineDispatcher

/** Saved logins for [ADA_LOGIN] and then each of [others], all with the password `secret`. */
internal fun adaLogins(vararg others: JmapLogin): InMemoryLoginStore =
    InMemoryLoginStore().apply {
        listOf(ADA_LOGIN, *others).forEach { save(it, "secret") }
    }

/**
 * Connections for [store] to a [stalwartLike] server that offers [session] and answers API calls
 * with [api], on [dispatcher] when a test's virtual time must see the answers.
 */
internal fun adaConnections(
    session: String = STALWART_SESSION,
    store: LoginStore = adaLogins(),
    files: Map<String, ByteArray> = emptyMap(),
    dispatcher: CoroutineDispatcher? = null,
    api: suspend (String) -> String = { error("unexpected API call: $it") },
): JmapConnections = JmapConnections(JmapClient(stalwartLike(session, files, api, dispatcher)), store)
