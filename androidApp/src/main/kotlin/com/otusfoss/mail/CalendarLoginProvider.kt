package com.otusfoss.mail

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginProvider
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.OtusApp
import com.otusfoss.mail.app.accountPicture

/** Lets Calendar copy a saved login when its user picks it there. */
class CalendarLoginProvider : LoginProvider() {
    override val reader = OtusApp.Calendar
    override val logins: LoginStore get() = app.logins
    private val app get() = context?.applicationContext as OtusMailApplication

    override suspend fun picture(login: JmapLogin): ByteArray? = app.services.accountPicture(login.id, app.behavior)
}
