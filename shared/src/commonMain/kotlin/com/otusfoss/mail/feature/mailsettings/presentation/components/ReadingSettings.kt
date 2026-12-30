package com.otusfoss.mail.feature.mailsettings.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_download
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.resources.symbol_forum
import com.otusfoss.core.designsystem.resources.symbol_mark_email_read
import com.otusfoss.core.designsystem.resources.symbol_psychology
import com.otusfoss.core.designsystem.resources.symbol_text_fields
import com.otusfoss.core.designsystem.resources.symbol_tune
import com.otusfoss.core.designsystem.shared.feedback.components.InfoText
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.settings.presentation.components.ChoiceRowSpec
import com.otusfoss.core.settings.presentation.components.SettingRowSpec
import com.otusfoss.core.settings.presentation.components.ToggleRowSpec
import com.otusfoss.core.settings.presentation.components.waitingOn
import com.otusfoss.mail.core.datemodel.domain.DATE_MODEL
import com.otusfoss.mail.core.datemodel.presentation.DateModelStatus
import com.otusfoss.mail.core.messages.domain.BodyPrefetch
import com.otusfoss.mail.core.settings.domain.HighlightAmount
import com.otusfoss.mail.core.settings.domain.HighlightLength
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.text.sizeText

/**
 * The Mail behavior page's Reading rows: marking mail read, quoted text, downloading mail ahead,
 * finding the dates in it, also with the date model, the default calendar, and what stays on the
 * device.
 */
internal fun readingRows(
    state: MailBehaviorState,
    sources: ReadingSources,
): List<SettingRowSpec> {
    val read = state.behavior.read
    return listOfNotNull(
        ToggleRowSpec(
            "Mark as read when opened",
            read.markReadOnOpen,
            { on -> state.updateRead { it.copy(markReadOnOpen = on) } },
            Res.drawable.symbol_mark_email_read,
        ),
        ToggleRowSpec(
            "Show quoted text",
            read.showQuotes,
            { on -> state.updateRead { it.copy(showQuotes = on) } },
            Res.drawable.symbol_forum,
            info = InfoText("Show quoted text", "Swipe through the conversation to read earlier messages."),
        ),
        ToggleRowSpec(
            "Show outdated details",
            read.showChanges,
            { on -> state.updateRead { it.copy(showChanges = on) } },
            Res.drawable.symbol_event,
            description = "Tap a crossed-out time or location to see the update",
        ),
        ChoiceRowSpec(
            HIGHLIGHT_TITLE,
            read.highlights.length.title,
            { HighlightSheet(state, it) },
            HighlightLength.entries.map { it.title },
            Res.drawable.symbol_text_fields,
        ),
        ChoiceRowSpec(
            AMOUNT_TITLE,
            read.highlights.amount.title,
            { AmountSheet(state, it) },
            HighlightAmount.entries.map { it.title },
            Res.drawable.symbol_tune,
        ).takeUnless { read.highlights.length == HighlightLength.Off },
        ChoiceRowSpec(
            PREFETCH_TITLE,
            read.prefetch.title,
            { PrefetchSheet(state, it) },
            BodyPrefetch.entries.map { it.title },
            Res.drawable.symbol_download,
            description = "New mail opens without waiting",
            keywords = listOf("Prefetch", "Mobile data", "Offline"),
        ),
        ToggleRowSpec(
            "Find dates in mail",
            read.findDates,
            { on -> state.updateRead { it.copy(findDates = on) } },
            Res.drawable.symbol_event,
            description = "Due dates, tickets, and expiring codes, found on this device",
            keywords = listOf("Deadlines", "Bills", "Reminders"),
        ),
        ToggleRowSpec(
            "Find more dates",
            read.dateModel,
            { on -> state.updateRead { it.copy(dateModel = on) } },
            Res.drawable.symbol_psychology,
            description = sources.dateModel.description(wanted = read.dateModel),
            keywords = listOf("AI", "Language model", "Appointments", "Invitations"),
        ).waitingOn(MORE_DATES_UNAVAILABLE.takeUnless { read.findDates }),
    ) + sources.calendars.inReading + sources.storage
}

/** What the model reads, what it costs before the user has it, and how its download stands. */
private fun DateModelStatus.description(wanted: Boolean): String =
    when {
        !wanted -> "$READS_PEOPLE. Downloads ${sizeText(DATE_MODEL.bytes.toLong())}"
        this is DateModelStatus.Downloading -> "Downloading, $percent%"
        this == DateModelStatus.Unfinished -> "Download didn't finish. Otus tries again later on Wi-Fi"
        else -> READS_PEOPLE
    }

private const val READS_PEOPLE = "Reads what people write, on this device"
private const val MORE_DATES_UNAVAILABLE = "Turn on Find dates in mail to use this"

@Composable
private fun PrefetchSheet(
    state: MailBehaviorState,
    onDismiss: () -> Unit,
) {
    ChoiceSheet(
        PREFETCH_TITLE,
        ChoiceOptions(BodyPrefetch.entries, state.behavior.read.prefetch, ReadBehavior().prefetch),
        row = { ChoiceRow(it.title) },
        onSelect = { choice -> state.updateRead { it.copy(prefetch = choice) } },
        onDismiss = onDismiss,
    )
}

private val BodyPrefetch.title: String
    get() =
        when (this) {
            BodyPrefetch.Always -> "Always"
            BodyPrefetch.Unmetered -> "On Wi-Fi only"
            BodyPrefetch.Never -> "Never"
        }

@Composable
private fun HighlightSheet(
    state: MailBehaviorState,
    onDismiss: () -> Unit,
) {
    ChoiceSheet(
        HIGHLIGHT_TITLE,
        ChoiceOptions(HighlightLength.entries, state.behavior.read.highlights.length),
        row = { choice ->
            val words = choice.minimumWords
            ChoiceRow(choice.title, if (words == null || words == 0) null else "$words+ words")
        },
        onSelect = { choice -> state.updateRead { it.copy(highlights = it.highlights.copy(length = choice)) } },
        onDismiss = onDismiss,
    )
}

private val HighlightLength.title: String
    get() =
        when (this) {
            HighlightLength.Off -> "Off"
            HighlightLength.All -> "All emails"
            HighlightLength.MediumAndLong -> "Medium and long emails"
            HighlightLength.Long -> "Long emails"
            HighlightLength.VeryLong -> "Very long emails"
        }

@Composable
private fun AmountSheet(
    state: MailBehaviorState,
    onDismiss: () -> Unit,
) {
    ChoiceSheet(
        AMOUNT_TITLE,
        ChoiceOptions(HighlightAmount.entries, state.behavior.read.highlights.amount),
        row = { ChoiceRow(it.title) },
        onSelect = { choice -> state.updateRead { it.copy(highlights = it.highlights.copy(amount = choice)) } },
        onDismiss = onDismiss,
    )
}

private val HighlightAmount.title: String
    get() =
        when (this) {
            HighlightAmount.Less -> "Less"
            HighlightAmount.Balanced -> "Balanced"
            HighlightAmount.More -> "More"
        }

private const val AMOUNT_TITLE = "Highlight amount"
private const val HIGHLIGHT_TITLE = "Highlight key phrases"
private const val PREFETCH_TITLE = "Download mail ahead"
