package com.otusfoss.mail.feature.mailsettings.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.settings.domain.KeepMail
import com.otusfoss.mail.core.settings.domain.keeping
import com.otusfoss.mail.core.settings.domain.keptFor
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.domain.StorageUse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * How long each account's mail stays on the device, and what it takes there now. [measure] counts
 * it off the main thread; [use] is empty until the first count ends, and a count that fails keeps
 * the last one. [trim] drops what a shorter time no longer keeps, in [work], which outlives the page.
 */
class StorageState(
    private val behavior: MailBehaviorState,
    private val measure: suspend () -> Map<String, StorageUse>?,
    private val trim: suspend () -> Unit,
    private val work: CoroutineScope,
) {
    var use: Map<String, StorageUse> by mutableStateOf(emptyMap())
        private set

    fun keptFor(loginId: String): KeepMail = behavior.behavior.keptFor(loginId)

    fun keep(
        loginId: String,
        keep: KeepMail,
    ) = behavior.update { it.keeping(loginId, keep) }

    suspend fun refresh() {
        use = measure() ?: use
    }

    /** Trims now, then counts again, so the sizes follow. */
    fun trimNow() {
        work.launch {
            trim()
            refresh()
        }
    }
}
