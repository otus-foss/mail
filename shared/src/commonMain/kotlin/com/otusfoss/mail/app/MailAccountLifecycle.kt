package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.AccountService
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.mail.core.settings.domain.withoutAccount
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.compose.domain.MailOutbox
import com.otusfoss.mail.feature.notifications.domain.InstantPush
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** JMAP Mail (RFC 8621), which connecting checks with `Mailbox/get`. */
internal val MailAccountService = AccountService("mail", JmapCapability.MAIL, "Mailbox")

/**
 * What Mail keeps on the device for a login outside its cache: its pushes, its settings in
 * [stores], the messages [outbox] holds, its new-mail [alerts], and the relay route's queue and
 * images, which [images] forgets. Removing the login deletes them while its credentials still
 * exist, so the push subscription on the server goes too. The alerts go once the credentials are
 * gone, so a check that raced the removal cannot leave one behind, and the push and the relay
 * route's data are forgotten again then, since work that started before the removal still saw the
 * login and could write them again. What [behavior] holds for the login goes then too, so a
 * removal that fails keeps the choice.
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
) : LoginLifecycle {
    override suspend fun removing(loginId: String) {
        push?.forget(loginId)
        stores.forgetAccount(loginId)
        images(loginId)
        outbox.forget(loginId)
    }

    override suspend fun removed(loginId: String) {
        push?.forget(loginId)
        withContext(io) { alerts?.forget(loginId) }
        images(loginId)
        behavior()?.update { it.withoutAccount(loginId) }
    }
}
