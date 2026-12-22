package com.otusfoss.mail

import com.otusfoss.core.jmap.login.LoginProvider
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.OtusApp

/** Lets Calendar copy a saved login when its user picks it there. */
class CalendarLoginProvider : LoginProvider() {
    override val reader = OtusApp.Calendar
    override val logins: LoginStore get() = (context?.applicationContext as OtusMailApplication).logins
}
