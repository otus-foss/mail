package com.otusfoss.mail

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.otusfoss.mail.core.codes.domain.withCodeLeftToRight
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.settings.domain.NOTIFICATION_ACTION_LIMIT
import com.otusfoss.mail.feature.notifications.domain.AlertLevel
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.feature.notifications.domain.NotificationPreviews
import com.otusfoss.mail.feature.notifications.domain.PreviewChoices
import com.otusfoss.mail.feature.notifications.presentation.AlertAccount
import com.otusfoss.mail.feature.notifications.presentation.alertButtons
import com.otusfoss.mail.feature.notifications.presentation.alertFailure
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import com.otusfoss.core.designsystem.R as DesignR

/**
 * Posts one notification per new message, grouped by account, showing what [previews] allows for
 * its account and addresses: by default the sender, subject and preview, never the account. On
 * the lock screen the device's setting decides whether such an alert shows in full or only "New
 * mail". [NotificationPreviews.Hidden] says only "New mail" everywhere, as does each account's
 * summary, which goes once its last message notification is cleared. Tapping an alert opens its message,
 * and an alert that shows the message offers the buttons the user chose, [chosenActions], that its
 * account can run; tapping a summary opens Mail. While codes [end][codesEnd], the alert of a code
 * that says how long it works goes when it ends, and one [posted][now] after that offers no copy.
 */
class MailNotifications(
    context: Context,
    private val chosenActions: () -> List<MailAction> = {
        AndroidMailBehaviorStore(context).read().actions.notificationActions
    },
    private val codesEnd: () -> Boolean = { context.codesEnd() },
    private val now: () -> Instant = { Clock.System.now() },
    private val previews: () -> PreviewChoices = { AndroidNotificationPreviewStore(context).read() },
) : MailAlerts {
    private val context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    fun createChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat
                    .Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(context.getString(R.string.notification_channel_new_mail))
                    .build(),
                NotificationChannelCompat
                    .Builder(QUIET_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(context.getString(R.string.notification_channel_quiet_mail))
                    .build(),
                NotificationChannelCompat
                    .Builder(PRIORITY_CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName(context.getString(R.string.notification_channel_priority_mail))
                    .build(),
                NotificationChannelCompat
                    .Builder(BACKGROUND_CHANNEL, NotificationManagerCompat.IMPORTANCE_MIN)
                    .setName(context.getString(R.string.notification_channel_background))
                    .build(),
            ),
        )
    }

    /** Before Android 12, expedited work runs as a foreground service, which must show this. */
    fun backgroundWork(): ForegroundInfo =
        ForegroundInfo(
            BACKGROUND_ID,
            NotificationCompat
                .Builder(context, BACKGROUND_CHANNEL)
                .setSmallIcon(DesignR.drawable.otus_mail_status_icon)
                .setContentTitle(context.getString(R.string.notification_checking))
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .build(),
        )

    override fun showing(): Set<AlertedMail> =
        manager.activeNotifications
            .filter { it.id == MESSAGE_ID }
            .mapNotNull { it.tag }
            .map { AlertedMail(it.substringBeforeLast('/'), it.substringAfterLast('/')) }
            .toSet()

    override fun clear(mail: List<AlertedMail>) =
        synchronized(posting) {
            // Read before cancelling: the system removes notifications a moment after the call.
            val remaining = (showing() - mail.toSet()).map { it.loginId }.toSet()
            mail.forEach { manager.cancel(it.tag, MESSAGE_ID) }
            mail
                .map { it.loginId }
                .distinct()
                .filterNot { it in remaining }
                .forEach { manager.cancel(it, SUMMARY_ID) }
        }

    /**
     * An alert of [mail] went on its own, with its code or a swipe: its account's summary goes once
     * no alert of it is left. The mail's own tag stays, since a reminder may have posted it again.
     */
    internal fun gone(mail: AlertedMail) =
        synchronized(posting) {
            if (showing().none { it.loginId == mail.loginId }) manager.cancel(mail.loginId, SUMMARY_ID)
        }

    override fun show(mail: List<NewMail>) = post(mail, failed = null)

    /** [mail]'s alert again, saying that its [failed] button's change did not reach the server. */
    internal fun showFailed(
        mail: NewMail,
        failed: MailAction,
    ) = post(listOf(mail), failed)

    private fun post(
        mail: List<NewMail>,
        failed: MailAction?,
    ) {
        // From Android 13 on, posting needs the user's permission.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            if (permission != PackageManager.PERMISSION_GRANTED) return
        }
        val choices = previews()
        val buttons = Buttons(chosenActions(), failed)
        val ends = codesEnd()
        synchronized(posting) {
            // Android takes 50, counting a re-posted summary twice for a moment. Oldest mail goes, no reminder or code.
            val standing = manager.activeNotifications.sortedBy { it.notification.`when` }
            val coming = mail.flatMap { listOf(AlertedMail(it.loginId, it.emailId).tag, it.loginId) }.toSet()
            val excess = (standing.size + coming.size - LIMIT).coerceAtLeast(0)
            val old =
                standing
                    .filter { it.id == MESSAGE_ID && it.tag !in coming && !it.notification.extras.getBoolean(KEPT) }
                    .take(excess)
            old.forEach { manager.cancel(it.tag, MESSAGE_ID) }
            // It counts a cancelled alert until it has removed it, a moment after the call.
            var checks = if (old.isEmpty()) 0 else CHECKS
            while (checks-- > 0 && manager.activeNotifications.size > standing.size - old.size) Thread.sleep(2)
            mail.drop(excess - old.size).groupBy { it.loginId }.forEach { (loginId, messages) ->
                messages.forEach { arrival ->
                    val tag = AlertedMail(loginId, arrival.emailId).tag
                    val shown = choices.forMail(loginId, arrival.recipients)
                    manager.notify(tag, MESSAGE_ID, message(arrival, shown, buttons, arrival.codeTimeLeft(ends, now())))
                }
                manager.notify(loginId, SUMMARY_ID, summary(messages.last()))
            }
        }
    }

    private fun message(
        mail: NewMail,
        shown: NotificationPreviews,
        buttons: Buttons,
        codeLeft: Duration?,
    ) = when (shown) {
        NotificationPreviews.Hidden -> context.newMail(mail).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        NotificationPreviews.Device -> context.detailedMessage(mail, buttons, codeLeft)
    }.setContentIntent(context.openMessage(mail.loginId, mail.emailId))
        .setWhen(mail.receivedAt.toEpochMilliseconds())
        .setShowWhen(true)
        .addExtras(Bundle().apply { putBoolean(KEPT, mail.returned || mail.code != null) })
        .staysFor(context, mail, codeLeft, mayReplace = mail.returned || buttons.failed != null)
        .build()

    /** The account's group: "New mail" alone, so nothing in it needs hiding on a locked device. */
    private fun summary(latest: NewMail) =
        context
            .newMail(latest)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(context.openApp())
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build()

    private companion object {
        const val BACKGROUND_CHANNEL = "background"
        const val BACKGROUND_ID = 3
        const val MESSAGE_ID = 1
        const val SUMMARY_ID = 2
        const val LIMIT = 50
        const val CHECKS = 500
        const val KEPT = "kept"

        /**
         * Held while alerts post and while they clear, which happen on different threads, so an
         * account's summary never goes while an alert of it arrives.
         */
        val posting = Any()
    }
}

private val AlertedMail.tag get() = "$loginId/$emailId"

/** The buttons the user [chosen] picked for alerts, and, on an alert that came back, the one that [failed]. */
private class Buttons(
    val chosen: List<MailAction>,
    val failed: MailAction?,
)

private const val CHANNEL = "new_mail"
private const val QUIET_CHANNEL = "new_mail_quiet"
private const val PRIORITY_CHANNEL = "new_mail_priority"

/** Each level has its own channel, so the user sets its sound and importance in system settings. */
private val NewMail.channel: String
    get() =
        when (level) {
            AlertLevel.Normal -> CHANNEL
            AlertLevel.Quiet -> QUIET_CHANNEL
            AlertLevel.Priority -> PRIORITY_CHANNEL
        }

private fun Context.detailedMessage(
    mail: NewMail,
    buttons: Buttons,
    codeLeft: Duration?,
): NotificationCompat.Builder {
    val subject = withCodeLeftToRight(mail.subject(this), mail.code)
    return mailAlert(mail)
        .setContentTitle(mail.sender)
        .setContentText(subject)
        // The header stays app name and time, unless a button failed.
        .setSubText(buttons.failed?.let(::alertFailure))
        .setStyle(
            NotificationCompat.BigTextStyle().bigText("$subject\n${withCodeLeftToRight(mail.preview, mail.code)}"),
        ).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(newMail(mail).build())
        // Only an alert that shows the message offers to change it; the locked version has no buttons.
        .addButtons(this, mail, buttons.chosen.takeUnless { mail.draft }.orEmpty(), codeLeft?.isPositive() == false)
}

/** "New mail" alone: a hidden alert, and what a locked device shows when it hides details. */
private fun Context.newMail(mail: NewMail) = mailAlert(mail).setContentTitle(getString(R.string.notification_new_mail))

/**
 * The [chosen] buttons that [mail]'s account can run, in order, and Copy code when [mail] gives a
 * code that has not [ended][codeEnded]. A chip takes no button's place, so Copy code is the first
 * button only where Android has no chips. It marks the mail read too, so such an alert has no Mark
 * read button. Mail's chip stands in for the system's own suggestions, which would offer to copy
 * the code a second time, or one that no longer works.
 */
private fun NotificationCompat.Builder.addButtons(
    context: Context,
    mail: NewMail,
    chosen: List<MailAction>,
    codeEnded: Boolean,
): NotificationCompat.Builder {
    val copy = if (codeEnded) null else context.copyCodeAction(mail)
    val picked =
        chosen
            .alertButtons(AlertAccount(mail.mailboxRoles, mail.canSend))
            .filterNot { copy != null && it == MailAction.Read }
            .map { context.alertAction(mail, it) }
    val (chips, buttons) = (listOfNotNull(copy) + picked).partition { it.isContextual }
    // Chips last, so a watch that lists every action still starts with the chosen buttons.
    (buttons.take(NOTIFICATION_ACTION_LIMIT) + chips).forEach(::addAction)
    return setAllowSystemGeneratedContextualActions(mail.code == null)
}

/** The parts every alert about [mail] shares: its channel, icon, and account group. */
private fun Context.mailAlert(mail: NewMail) =
    NotificationCompat
        .Builder(this, mail.channel)
        .setSmallIcon(DesignR.drawable.otus_mail_status_icon)
        .setCategory(NotificationCompat.CATEGORY_EMAIL)
        .setGroup("mail/${mail.loginId}")
        .setAutoCancel(true)
        .setOnlyAlertOnce(true)

private fun Context.openApp() =
    PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

private fun NewMail.subject(context: Context) = subject.ifBlank { context.getString(R.string.notification_no_subject) }
