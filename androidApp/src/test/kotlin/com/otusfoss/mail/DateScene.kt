package com.otusfoss.mail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.shared.pages.components.BottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.read.domain.ConversationMessages
import com.otusfoss.mail.feature.read.domain.ConversationPages
import com.otusfoss.mail.feature.read.domain.Invites
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.ReadFiles
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Made-up mail that names dates, as Alex reads it on Sunday, 24 January 2027. */
internal object DateScene {
    val today = LocalDate(2027, 1, 24)
    val friday = LocalDate(2027, 1, 29)

    private val water = MailSender("Wasserwerk Birkental", "rechnung@wasserwerk.example.ch")
    private val hall = MailSender("Halle Zwölf", "tickets@halle.example.ch")
    private val joiner = MailSender("Schreinerei Holm", "jana@holm.example.ch")

    val bill = mail("bill", water, "Rechnung für Januar", "2027-01-23", BILL)
    val ticket = mail("ticket", hall, "Dein Ticket: Nachtfalter, live", "2027-01-23", TICKET)

    /** A conversation about one invoice, newest first: the newest mail moves what the oldest asked. */
    private val replies =
        listOf(
            mail("extended", joiner, REPLY, "2027-01-23", EXTENDED),
            mail("asked", ReadViewFixtures.alex, REPLY, "2027-01-22", ASKED),
            mail("invoiced", joiner, "Rechnung 1042", "2027-01-10", INVOICED),
        )

    val thread = replies

    /** The conversation's row, which knows its emails before their pages load. */
    val threadRow =
        replies.first().copy(
            conversation =
                MailConversation(
                    "t1",
                    replies.size,
                    ThreadEmail(joiner, emptyList(), replies.first().received),
                    replies.map { it.sender },
                    answered = true,
                    members = replies.map { ThreadMember(it.emailId, setOf("in"), "in") },
                ),
        )

    val due = due(friday, "Zahlbar bis 29. Januar 2027")
    val extended = due(LocalDate(2027, 2, 12), "zahlbar bis 12. Februar 2027")
    val concert =
        MailDate(DateKind.Event, LocalDate(2027, 3, 12), LocalTime(20, 0), source = DateSource.Booking)

    /** A day to pay by, quoted as [words], whose last three words are the date. */
    fun due(
        day: LocalDate,
        words: String,
    ): MailDate {
        val start = words.lowercase().indexOf("bis ") + "bis ".length
        return MailDate(DateKind.Due, day, source = DateSource.Words(words, start, words.length))
    }

    private fun mail(
        id: String,
        from: MailSender,
        subject: String,
        day: String,
        body: String,
    ): MailMessage =
        ReadViewFixtures.invoice.copy(
            id = id,
            emailId = id,
            sender = from,
            subject = subject,
            preview = body.lineSequence().first(),
            body = body,
            received = ReceivedAt(day, "09:14"),
            location = ReadViewFixtures.invoice.location.copy(mailboxIds = setOf("in")),
        )
}

/** Dates as the finder keeps them, holding [found] by email id. */
internal fun mailDates(
    vararg found: Pair<String, MailDate>,
    enabled: () -> Boolean = { true },
): MailDates {
    val dates = MailDates(DeviceStore(InMemoryStringMapStore(), MailDateStore), enabled)
    found.forEach { (emailId, date) -> dates.keep(emailId, date) }
    return dates
}

/** Keeps [found] as all the dates of the mail [emailId]. */
internal fun MailDates.keep(
    emailId: String,
    vararg found: MailDate,
) = add("acc", mapOf(emailId to DateRecord(DATE_FINDER_VERSION, 0, found = FoundDates(found.toList()))))

/**
 * This Read view with [dates] behind it, on the day [today] answers. The [pages] are the server's
 * when [complete], else those the device has.
 */
internal fun dateContext(
    pages: List<MailMessage>,
    dates: MailDates,
    today: () -> LocalDate = { DateScene.today },
    zen: () -> Boolean = { false },
    toasts: ToastState = ToastState(),
    loads: ((MailMessage) -> Flow<MessageContent>)? = null,
    events: DateEvents = DateEvents(dates),
    files: ReadFiles? = null,
    launch: (suspend () -> Unit) -> Unit = {},
    complete: Boolean = true,
    invites: Invites? = null,
    content: (MailMessage) -> MessageContent = ReadViewFixtures::content,
): ReadContext =
    ReadViewFixtures.read(
        pages,
        own = OwnAddresses(mapOf("acc" to listOf(ReadViewFixtures.alex.address))),
        toasts = toasts,
        launch = launch,
    ) {
        loadContent = loads ?: { flowOf(content(it)) }
        this.pages = ConversationMessages { ConversationPages(pages, complete) }
        services =
            ReadServices(
                services.newsletters,
                services.headers,
                services.edits,
                services.person,
                files ?: services.files,
                services.categories,
                services.sender,
                invites = invites,
                events = events,
            )
        display = ReadDisplay(display.showQuotes, zen, display.setZen, today)
    }

/** This Read view with [dates] behind it too, keeping the services it has. */
internal fun ReadContext.withDates(dates: MailDates): ReadContext =
    ReadContext(
        loads,
        folders,
        privacy,
        ReadServices(
            services.newsletters,
            services.headers,
            services.edits,
            services.person,
            services.files,
            services.categories,
            services.sender,
            invites = services.invites,
            events = DateEvents(dates),
        ),
        effects,
        display,
        replies,
    )

/**
 * [message]'s Read view in [palette], with its [actions], dates written day first, and the app's toasts
 * above its action bar. The toasts stay once the view is no longer [open].
 */
@Composable
internal fun DatedScreen(
    message: MailMessage,
    context: ReadContext,
    palette: OtusPalette = OtusPalette.Otus,
    open: Boolean = true,
    actions: MessageActions = ReadViewFixtures.actions(),
) {
    DatedTheme(palette) {
        CompositionLocalProvider(LocalBottomClearance provides remember { BottomClearance() }) {
            ProvideTextStyle(panelTextStyle()) {
                Box(Modifier.fillMaxSize()) {
                    if (open) {
                        MessageScreen(message, actions, null, context, setOf("in"), onClose = {})
                    }
                    ToastHost(context.effects.toasts, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}

/** [content] in [palette], with dates written day first as the designs have them. */
@Composable
internal fun DatedTheme(
    palette: OtusPalette,
    content: @Composable () -> Unit,
) {
    OtusTheme(palette) {
        CompositionLocalProvider(
            LocalDateFormatter provides DateFormatter(DateFormatPreference.DayMonthYearDots),
            content = content,
        )
    }
}

/** Shows [DatedScreen] below a status bar, with text at [fontScale] of its size, read from [direction]. */
internal fun AndroidComposeTestRule<*, MainActivity>.showDated(
    message: MailMessage,
    context: ReadContext,
    palette: OtusPalette = OtusPalette.Otus,
    fontScale: Float = 1f,
    direction: LayoutDirection = LayoutDirection.Ltr,
    actions: MessageActions = ReadViewFixtures.actions(),
) {
    show {
        val density = Density(LocalDensity.current.density, fontScale)
        CompositionLocalProvider(LocalDensity provides density, LocalLayoutDirection provides direction) {
            DatedScreen(message, context, palette, actions = actions)
        }
    }
    withStatusBar()
}

/** Taps [text] and waits for the toast [says], with the clock held so that its time does not run out. */
internal fun AndroidComposeTestRule<*, MainActivity>.tapExpectingToast(
    text: String,
    says: String,
    toasts: ToastState,
) {
    waitForNode(hasText(text))
    mainClock.autoAdvance = false
    onNodeWithText(text).performClick()
    waitFor {
        mainClock.advanceTimeByFrame()
        toasts.messages.any { it.text == says }
    }
    mainClock.autoAdvance = true
}

private const val REPLY = "Re: Rechnung 1042"
private const val BILL =
    "Guten Tag\n\nIm Anhang finden Sie Ihre Rechnung für Januar.\n\nBetrag: CHF 84.60\n" +
        "Zahlbar bis 29. Januar 2027\n\nFreundliche Grüsse\nWasserwerk Birkental"
private const val TICKET =
    "Hallo Alex\n\nDanke für deine Bestellung. Hier ist dein Ticket:\n\nNachtfalter, live\n" +
        "Freitag, 12. März 2027, 20:00 Uhr\nHalle Zwölf, Birkental\n\nZeig am Eingang einfach den Code im Anhang."
private const val EXTENDED =
    "Hallo Alex\n\nKein Problem, wir geben dir gern zwei Wochen mehr. Die Rechnung ist neu zahlbar bis " +
        "12. Februar 2027.\n\nLiebe Grüsse\nJana Holm"
private const val ASKED = "Hallo Jana\n\nKann ich die Rechnung etwas später zahlen?\n\nGruss\nAlex"
private const val INVOICED = "Hallo Alex\n\nIm Anhang die Rechnung 1042, zahlbar bis 29. Januar 2027.\n\nJana"
