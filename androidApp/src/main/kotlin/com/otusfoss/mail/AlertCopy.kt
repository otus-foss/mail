package com.otusfoss.mail

import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.otusfoss.mail.core.text.presentation.markSensitive
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.core.designsystem.R as DesignR

/**
 * Copy code for the alert about [mail], or null when it gives no code. [AlertActionReceiver] copies
 * the code and marks the message read. Android 10 and later show it as a chip under the message,
 * beside the alert's buttons, and older versions as one of the buttons. The code shows in the alert,
 * so it asks to unlock on a lock screen as the buttons that change mail do.
 */
internal fun Context.copyCodeAction(mail: NewMail): NotificationCompat.Action? {
    if (mail.code == null) return null
    val intent =
        Intent(this, AlertActionReceiver::class.java)
            .setAction(COPY_CODE)
            .setData(alertUri(mail.loginId, mail.emailId, COPY_CODE))
            .putMail(mail)
    val pending =
        PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    // Names Mail's package, so whatever draws the chip finds the icon without Mail's context.
    val icon = IconCompat.createWithResource(this, DesignR.drawable.otus_mail_alert_copy_code)
    return NotificationCompat.Action
        .Builder(icon, COPY_LABEL, pending)
        .setContextual(showsAlertChips(Build.VERSION.SDK_INT))
        .setShowsUserInterface(false)
        .setAuthenticationRequired(true)
        .build()
}

/** Whether Android shows an action that depends on the message as a chip, which Android 10 added. */
private fun showsAlertChips(sdk: Int): Boolean = sdk >= Build.VERSION_CODES.Q

/**
 * Puts [code] on the clipboard, out of the copy preview. Android 13 and later say it was copied
 * themselves, so Mail shows nothing more.
 */
internal fun Context.copyCode(code: String) {
    val clip = ClipData.newPlainText(CLIP_LABEL, code).apply { markSensitive() }
    getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

/** The intent action of Copy code. */
internal const val COPY_CODE = "CopyCode"

private const val COPY_LABEL = "Copy code"
private const val CLIP_LABEL = "One-time code"
