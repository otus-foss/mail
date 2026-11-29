package com.otusfoss.mail

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.presentation.opensMailFromAlert

/**
 * Hears an alert's button that changes its message without opening Mail: the alert goes at once,
 * with its account's summary when it was the last, and [AlertActionWorker] tells the server. Copy
 * code puts the code on the clipboard first and marks the message read.
 */
class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val copy = intent.action == COPY_CODE
        val button = if (copy) MailAction.Read else alertButton(intent.action)
        val action = button?.takeIf { !it.opensMailFromAlert } ?: return
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val mail =
            intent
                .mail()
                ?.takeUnless { waitsForUnlock(Build.VERSION.SDK_INT, chip = copy) { keyguard.isDeviceLocked } }
                ?: return
        val code = mail.code
        if (copy && code != null) context.copyCode(code)
        MailNotifications(context).clear(listOf(AlertedMail(mail.loginId, mail.emailId)))
        AlertActionWorker.enqueue(context, action, mail)
    }
}

/**
 * Whether a press must be ignored because the phone is locked. Android 12 asks to unlock before a
 * button's press arrives, but older versions send it straight from the lock screen, so the alert
 * stays and the user can press again after unlocking. A [chip] has no such promise on any version.
 */
internal fun waitsForUnlock(
    sdk: Int,
    chip: Boolean = false,
    locked: () -> Boolean,
): Boolean = (chip || sdk < Build.VERSION_CODES.S) && locked()
