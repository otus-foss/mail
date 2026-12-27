package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.AccountService
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.mail.core.settings.domain.withoutAccount
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.compose.domain.MailOutbox
import com.otusfoss.mail.feature.compose.domain.settle
import com.otusfoss.mail.feature.notifications.domain.InstantPush
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** JMAP Mail (RFC 8621), which connecting checks with `Mailbox/get`. */
internal val MailAccountService = AccountService("mail", JmapCapability.MAIL, "Mailbox")

/**
 * What Mail keeps on the device for a login outside its cache: its pushes, its settings in
 * [stores], the messages [outbox] holds, its new-mail [alerts], and the relay route's queue and
 * images, which [images] forgets. The push goes while the login's credentials still exist, so its
 * subscription on the server goes too, and so do the images, which can be fetched again. Both are
 * forgotten again once the credentials are gone, since work that started before the removal still
 * saw the login and could write them again. All else goes only then: a removal that stops before
 * must not lose a message or a choice, and a check that raced it cannot leave an alert behind. What
 * the user wrote goes first, since the push may ask a server.
 */
internal class DeviceAccountData(
    private val stores: MailDeviceStores,
    private val outbox: MailOutbox,
    private val push: InstantPush?,
    private val alerts: MailAlerts?,
    /** Where the alerts are cleared, off the main thread, since a clear waits while alerts post. */
    private val io: CoroutineContext,
    private val behavior: () -> MailBehaviorState? = { null },
    private val images: suspend (String) -> Unit = {},
    private val imagesKept: suspend (String) -> Unit = {},
) : LoginLifecycle {
    override suspend fun removing(loginId: String) {
        push?.forget(loginId)
        images(loginId)
        outbox.settle()
    }

    override suspend fun removeFailed(loginId: String) = imagesKept(loginId)

    override suspend fun removed(loginId: String) {
        outbox.forget(loginId)
        stores.forgetAccount(loginId)
        push?.forget(loginId)
        withContext(io) { alerts?.forget(loginId) }
        images(loginId)
        behavior()?.update { it.withoutAccount(loginId) }
    }
}
