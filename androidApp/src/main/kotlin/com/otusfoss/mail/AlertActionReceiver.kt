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

/**
 * Hears an alert's button that changes its message without opening Mail: the alert goes at once,
 * with its account's summary when it was the last, and [AlertActionWorker] tells the server. Copy
 * code puts the code on the clipboard first and marks the message read; a code that ended meanwhile
 * is not copied. It also hears that an alert went with its code, or was swiped away, and takes the
 * summary with the last one.
 */
class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == ALERT_GONE) {
            intent.mail()?.let { MailNotifications(context).gone(it.alerted) }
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
        clearAlert(mail)
        AlertActionWorker.enqueue(this, action, mail)
    }

    private fun Context.clearAlert(mail: NewMail) = MailNotifications(this).clear(listOf(mail.alerted))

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
