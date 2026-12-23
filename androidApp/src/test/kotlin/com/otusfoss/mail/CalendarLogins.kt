package com.otusfoss.mail

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginOffers

/** Calendar with an account for each of [usernames] on the mail server. */
internal class CalendarLogins(
    private vararg val usernames: String,
) : LoginOffers {
    override suspend fun logins() =
        usernames.map { user ->
            val url = "https://mail.example.org/.well-known/jmap"
            JmapLogin("$user $url", url, user, user)
        }

    override suspend fun password(id: String): String = "secret"

    override suspend fun picture(id: String): ByteArray? = null
}
