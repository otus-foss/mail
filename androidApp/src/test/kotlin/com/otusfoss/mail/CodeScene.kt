package com.otusfoss.mail

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * A bank's sign-in mail with a code in its Read view, on the clock, date format, and settings a test
 * sets before it calls [open]. The mail arrived on 22 December 2026 at 14:22 UTC and says its code
 * works for ten minutes.
 */
internal class CodeScene(
    private val compose: AndroidComposeTestRule<*, MainActivity>,
) {
    private var time = Instant.parse("2026-12-22T14:25:00Z")
    var zone: TimeZone = TimeZone.UTC
    private val clock = MailClock({ time }, { zone })
    var findDates by mutableStateOf(true)
    var recorded by mutableStateOf<Duration?>(null)
    var format = DateFormatPreference.DayMonthYearDots
    var arrived = Instant.parse("2026-12-22T14:22:00Z")

    /** The zone the list was loaded in, which wrote the arrival's clock time on the row. */
    var loadedIn: TimeZone = TimeZone.UTC
    var lifetime: Duration? = 10.minutes

    /** Whether the account has a Trash folder, without which mail cannot be deleted. */
    var deletable = true
    var theme = ThemeBase.Otus
    var direction = LayoutDirection.Ltr
    val writer = RecordingWriter()

    /** The role of each folder a mail was moved to. */
    val movedTo = mutableListOf<MailboxRole?>()

    private val message: MailMessage
        get() =
            ReadViewFixtures.digest.copy(
                id = "code",
                emailId = "code",
                sender = MailSender("Birken Bank", "noreply@birkenbank.example"),
                subject = "Your sign-in code",
                body = BODY,
                preview = "Your sign-in code is 482 913.",
                received = arrived.toLocalDateTime(loadedIn).let { ReceivedAt("${it.date}", "${it.time}") },
                arrived = arrived,
            )

    fun open(at: String? = null) {
        at?.let { time = Instant.parse(it) }
        clock.read()
        val mail = message
        val content = MessageContent(BODY, truncated = false, html = null, signInCode = SignInCode("482913", lifetime))
        val trash = MoveTarget("tr", listOf("Trash"), MailboxRole.Trash)
        val actions =
            ReadViewFixtures.actions(listOfNotNull(trash.takeIf { deletable })) { _, to -> movedTo += to.shortcut }
        val context =
            ReadViewFixtures.read(listOf(mail), writer = writer) {
                loadContent = { flowOf(content) }
                display =
                    ReadDisplay(
                        showQuotes = { false },
                        zen = { false },
                        setZen = {},
                        today = { clock.today },
                        codeEnds = CodeEnds({ findDates }) { recorded },
                    )
            }
        compose.show {
            CompositionLocalProvider(
                LocalMailClock provides clock,
                LocalDateFormatter provides DateFormatter(format, "en_US"),
                LocalLayoutDirection provides direction,
            ) {
                OtusTheme(palette(theme)) {
                    ProvideTextStyle(panelTextStyle()) {
                        MessageScreen(mail, actions, null, context, setOf("in"), onClose = {})
                    }
                }
            }
        }
        compose.withStatusBar()
    }

    /** Moves the device's time and lets the app's clock read it, as its tick each minute does. */
    fun tick(to: String) {
        compose.runOnIdle {
            time = Instant.parse(to)
            clock.read()
        }
        compose.waitForIdle()
    }

    fun copied(): String? =
        compose.activity
            .getSystemService(Context.CLIPBOARD_SERVICE)
            .let { it as ClipboardManager }
            .primaryClip
            ?.getItemAt(0)
            ?.text
            ?.toString()

    private companion object {
        val BODY =
            """
            Hi Alex,

            Your sign-in code is 482 913.

            It is valid for 10 minutes. We never ask for it by phone or in a chat.

            Birken Bank
            """.trimIndent()
    }
}

/** The code as screens show it, between the marks that keep its groups left to right. */
internal const val SHOWN_CODE = "\u2066482 913\u2069"
