package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailSender
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Two mails about one parcel, each with its own date, stay two rows on Upcoming. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpcomingParcelTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val post = MailSender("Die Schweizerische Post", "pakete@post.ch", brandDomain = "post.ch")

    private val subjects = listOf("Ihr Paket ist angekündigt", "Ihr Paket liegt zur Abholung")

    private val list =
        UpcomingScene.coming.let { coming ->
            val rows =
                subjects.zip(coming.rows).map { (subject, row) ->
                    row.copy(
                        sender = post,
                        subject = subject,
                        preview = "Sendungsnummer: 99.35.123456.12345678. Ihre Post",
                        location = row.location.copy(mailboxRole = MailboxRole.Inbox),
                    )
                }
            coming.copy(rows = rows)
        }

    @Test
    fun eachDateKeepsItsRow() {
        compose.showUpcoming(list)

        subjects.forEach { compose.onNodeWithText(it, substring = true).assertIsDisplayed() }
    }
}
