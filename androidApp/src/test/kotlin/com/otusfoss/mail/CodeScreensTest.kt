package com.otusfoss.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.components.ConversationRow
import com.otusfoss.mail.feature.inbox.presentation.conversationRow
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The code line in each of its states and a list with codes, in each theme, for review. */
@RunWith(RobolectricTestRunner::class)
class CodeScreensTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val scene by lazy { CodeScene(compose) }
    private val themes = listOf(ThemeBase.Otus, ThemeBase.Light, ThemeBase.Black)

    private fun capture(
        name: String,
        theme: ThemeBase = scene.theme,
    ) = compose.screenshot("codes/${name}_${theme.name.lowercase()}")

    private fun lines(
        name: String,
        at: String,
    ) = themes.forEach { base ->
        scene.theme = base
        scene.open(at)
        capture(name)
    }

    @Test
    fun aCodeThatStillWorks() = lines("line_valid", at = "2026-12-22T14:25:00Z")

    @Test
    fun aCodeThatEndsOnScreen() =
        themes.forEach { base ->
            scene.theme = base
            scene.open("2026-12-22T14:25:00Z")
            scene.tick("2026-12-22T14:40:00Z")
            capture("line_expired")
        }

    @Test
    fun aMailOpenedAfterItsCodeEnded() = lines("word_expired", at = "2026-12-22T14:40:00Z")

    @Test
    fun aCodeThatNamesNoTime() {
        scene.lifetime = null
        lines("line_no_lifetime", at = "2026-12-22T14:25:00Z")
    }

    @Test
    fun aCopiedCode() {
        scene.open()
        compose.onNodeWithText("Copy").performClick()
        capture("line_copied")
    }

    @Test
    fun aCodeThatEndsAnotherDay() {
        scene.lifetime = (2 * 24 * 60).minutes
        scene.open()
        capture("line_other_day")
    }

    @Test
    fun aRightToLeftLine() {
        scene.direction = LayoutDirection.Rtl
        scene.open()
        compose.screenshot("codes/line_rtl")
    }

    @Test
    fun aList() =
        themes.forEach { base ->
            showList(base, LayoutDirection.Ltr)
            capture("list", base)
        }

    @Test
    fun aRightToLeftList() {
        showList(ThemeBase.Otus, LayoutDirection.Rtl)
        compose.screenshot("codes/list_rtl")
    }

    /** A code that still works, one that ended this morning, and a parcel, at 14:25 on 22 December. */
    private fun showList(
        theme: ThemeBase,
        direction: LayoutDirection,
    ) {
        val clock = MailClock({ Instant.parse("2026-12-22T14:25:00Z") }, { TimeZone.UTC }).apply { read() }
        val bank =
            ReadViewFixtures.digest.copy(
                id = "valid",
                emailId = "valid",
                sender = MailSender("Birken Bank", "noreply@birkenbank.example"),
                subject = "Your sign-in code",
                preview = "Your sign-in code is 482 913.",
                received = ReceivedAt("2026-12-22", "14:22"),
                arrived = Instant.parse("2026-12-22T14:22:00Z"),
                attributes = MailAttributes(unread = true),
            )
        val cloud =
            bank.copy(
                id = "ended",
                emailId = "ended",
                sender = MailSender("Otus Cloud", "noreply@cloud.example.org"),
                subject = "Confirm your address",
                preview = "Your confirmation code is 190 644.",
                received = ReceivedAt("2026-12-22", "09:15"),
                arrived = Instant.parse("2026-12-22T09:15:00Z"),
                attributes = MailAttributes(hasAttachment = true),
            )
        val parcel =
            bank.copy(
                id = "parcel",
                emailId = "parcel",
                sender = MailSender("Die Schweizerische Post", "pakete@post.ch", brandDomain = "post.ch"),
                subject = "Ihr Paket ist in Zustellung",
                preview = "Sendungsnummer: 99.35.123456.12345678. Ihre Post",
                received = ReceivedAt("2026-12-22", "08:40"),
                attributes = MailAttributes(),
            )
        val mail = listOf(bank, cloud, parcel)
        val look = RowLook(codeEnds = CodeEnds({ true }) { 10.minutes })
        val formatter = DateFormatter(DateFormatPreference.DayMonthYearDots, "en_US")
        val models = mail.associate { it.id to conversationRow(it, look, formatter, clock.today, mixed = false) }
        compose.show {
            CompositionLocalProvider(LocalMailClock provides clock, LocalLayoutDirection provides direction) {
                OtusTheme(palette(theme)) {
                    ProvideTextStyle(panelTextStyle()) {
                        Box(Modifier.fillMaxSize().background(OtusColors.bgRegular)) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                mail.forEach { ConversationRow(it, models.getValue(it.id)) {} }
                            }
                        }
                    }
                }
            }
        }
        compose.withStatusBar()
    }
}
