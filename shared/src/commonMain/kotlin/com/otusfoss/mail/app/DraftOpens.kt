package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.launch

/** Opens a saved draft's row in Write once its copy loaded. */
@Composable
internal fun rememberDraftOpener(
    states: MailStates,
    navigation: MailNavigation,
    page: MailPage,
): (MailMessage) -> Unit {
    val scope = rememberCoroutineScope()
    return { message ->
        scope.launch {
            val key = MessageKey(message.location.accountId, message.emailId)
            states.compose.savedRequest(key)?.let { navigation.go(MailPage.Compose(it, parent = page)) }
        }
    }
}
