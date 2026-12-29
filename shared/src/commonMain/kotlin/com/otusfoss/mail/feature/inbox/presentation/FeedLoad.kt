package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.InboxStorage
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

internal const val MAX_AUTO_PAGES = 4

/** One load's request number and inputs. [served] once the server's snapshot shows. */
internal class FeedLoad(
    val number: Int,
    val scope: MailScope,
    val query: MailQuery,
    val options: AvatarOptions,
) {
    var served = false

    /** The server takes long, so the device's copy keeps the rows past its last one, as an answer does. */
    var late = false
}

/** Loads from [source]. With several accounts, [show] puts up the device's copy at 1 s and about 5 s while it runs. */
internal suspend fun FeedLoad.showingWhenSlow(
    source: MailSource,
    show: suspend () -> Unit,
): InboxSnapshot =
    coroutineScope {
        val answer = async(start = CoroutineStart.UNDISPATCHED) { source.messages(scope, query) }
        late = withTimeoutOrNull(1.seconds) { answer.join() } == null
        val early =
            launch(start = CoroutineStart.LAZY) {
                show()
                delay(4.seconds)
                show()
            }
        if (late && source.accountCount(scope) > 1) early.start()
        answer.await().also { early.cancel() }
    }

internal fun loadNotice(
    reported: String?,
    loading: String?,
): String? = listOfNotNull(reported, loading).distinct().joinToString(" ").ifEmpty { null }

internal val InboxStorage.notice: String
    get() =
        when (this) {
            InboxStorage.Accounts -> "Couldn't load saved accounts. Try again in Settings."
            InboxStorage.Cache -> "Couldn't save cached mail. Refresh to try again."
        }
