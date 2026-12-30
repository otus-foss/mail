package com.otusfoss.mail

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.presentation.opensMailFromAlert
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutionException

/**
 * Hears an alert's button that changes its message without opening Mail: the change is queued for
 * [AlertActionWorker], which tells the server, and then the alert goes at once, with its account's
 * summary when it was the last. Copy code puts the code on the clipboard first and marks the
 * message read; a code that ended meanwhile is not copied. When the change cannot be saved, as on a
 * full disk, the alert stays and says which change failed. It also hears that an alert went with its
 * code, or was swiped away, and takes the summary with the last one. Alerts are cleared on
 * [background], since that waits for alerts that are posting. [save] queues the change and returns
 * once it is on disk.
 */
class AlertActionReceiver(
    private val background: CoroutineDispatcher = Dispatchers.IO,
    private val save: (Context, MailAction, NewMail) -> Unit = { context, action, mail ->
        AlertActionWorker.enqueue(context, action, mail).result.get()
    },
) : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == ALERT_GONE) {
            intent.mail()?.let { mail -> inBackground { MailNotifications(context).gone(mail.alerted) } }
        } else {
            context.press(intent)
        }
    }

    private fun Context.press(intent: Intent) {
        val copy = intent.action == COPY_CODE
        val button = if (copy) MailAction.Read else alertButton(intent.action)
        val action = button?.takeIf { !it.opensMailFromAlert } ?: return
        val keyguard = getSystemService(KeyguardManager::class.java)
        val mail =
            intent
                .mail()
                ?.takeUnless { waitsForUnlock(Build.VERSION.SDK_INT) { keyguard.isDeviceLocked } }
                ?: return
        val code = mail.code
        if (copy && code != null && mail.codeTimeLeft(codesEnd())?.isPositive() != false) copyCode(code)
        inBackground { saveThenClear(action, mail) }
    }

    /** Saved before the alert goes, so a press never loses both. */
    private fun Context.saveThenClear(
        action: MailAction,
        mail: NewMail,
    ) {
        try {
            save(this, action, mail)
        } catch (expected: ExecutionException) {
            MailNotifications(this).showFailed(mail, action)
            return
        }
        MailNotifications(this).clear(listOf(mail.alerted))
    }

    /** Runs [work] off the main thread and keeps the process until it is done. */
    private fun inBackground(work: () -> Unit) {
        val pending = goAsync()
        CoroutineScope(background).launch {
            try {
                work()
            } finally {
                pending?.finish()
            }
        }
    }

    private val NewMail.alerted get() = AlertedMail(loginId, emailId)
}

/**
 * Whether a button press must be ignored because the phone is locked. Android 12 asks to unlock
 * before the press arrives, but older versions send it straight from the lock screen, so the
 * alert stays and the user can press again after unlocking.
 */
internal fun waitsForUnlock(
    sdk: Int,
    locked: () -> Boolean,
): Boolean = sdk < Build.VERSION_CODES.S && locked()
