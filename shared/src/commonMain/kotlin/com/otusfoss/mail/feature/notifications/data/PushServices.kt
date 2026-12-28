package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.push.PushSubscriptions
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.mail.feature.notifications.domain.MailPush

/** What pushes need from Mail's services: the saved logins and each login's push subscription. */
interface PushServices {
    /** The saved logins; throws when storage cannot be read, which an empty list would hide. */
    fun notificationLogins(): List<JmapLogin>

    /** The saved logins; none when storage cannot be read. */
    fun logins(): List<JmapLogin>

    /**
     * Keeps each login's subscription pointed at the push endpoint, for the changes in [push]. Create
     * one per process. [formerId] is one device client id that all logins had before, to replace.
     */
    fun pushSubscriptions(
        states: StringMapStore,
        deviceClientId: (loginId: String) -> String,
        push: MailPush,
        formerId: String? = null,
        beforeCreate: suspend (String) -> Unit = {},
    ): PushSubscriptions
}
