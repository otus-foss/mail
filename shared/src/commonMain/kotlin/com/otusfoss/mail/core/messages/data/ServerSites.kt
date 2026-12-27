package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.core.jmap.login.JmapLogin
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Each login's server domain, which a sender's DMARC result must come from to show a brand logo
 * (see [dmarcPassDomain]): the registrable domain of its JMAP host, or the whole host when it has
 * none or [resolver] fails. Finding one reads the bundled Public Suffix List, so only loads [find]
 * it, and the cached list at launch reads what is [known] and shows icons until then.
 */
class ServerSites(
    private val resolver: AvatarDomainResolver,
) {
    private val sites = MutableStateFlow(emptyMap<String, String>())

    /** The domain a load found for login [loginId], or empty before one did, which trusts no field. */
    fun known(loginId: String): String = sites.value[loginId].orEmpty()

    /**
     * [known] for [login], or before a load found it the server's own host, which the domain covers,
     * so cached rows at launch already leave out the photo of mail that failed DMARC.
     */
    fun known(login: JmapLogin): String = known(login.id).ifEmpty { login.host }

    suspend fun find(login: JmapLogin): String =
        sites.value[login.id] ?: run {
            val site = of(login.host) ?: login.host
            sites.update { it + (login.id to site) }
            site
        }

    /**
     * The site of [login]'s server without the fallback [find] takes, for what is saved and so must
     * be certain: null when the list cannot be read or the address names no host.
     */
    suspend fun listed(login: JmapLogin): String? = login.host.takeIf { it.isNotEmpty() }?.let { of(it) }

    /**
     * The registrable domain of [host], or [host] itself where it has none, as for an IP address.
     * Null when the Public Suffix List cannot be read, so the answer is not known.
     */
    suspend fun of(host: String): String? =
        runCatching { resolver.resolve(host) ?: host }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull()

    private val JmapLogin.host: String get() = runCatching { Url(sessionUrl).host }.getOrDefault("")
}
