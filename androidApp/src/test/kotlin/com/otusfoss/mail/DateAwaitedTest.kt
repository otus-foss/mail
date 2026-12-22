package com.otusfoss.mail

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.Invites
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A date must not show for a moment on a page whose own strip the body still brings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateAwaitedTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val body = CompletableDeferred<Unit>()
    private val dates = mailDates("bill" to DateScene.due)
    private val date = hasText("Due Fri 29 Jan", substring = true)

    private fun open(
        message: MailMessage,
        content: MessageContent = ReadViewFixtures.content(message),
    ) {
        val context =
            dateContext(listOf(message), dates, loads = {
                flow {
                    body.await()
                    emit(content)
                }
            })
        compose.showDated(message, context)
        compose.waitForIdle()
    }

    private fun arrive() {
        body.complete(Unit)
        compose.waitForIdle()
    }

    private fun invited() = DateScene.bill.copy(attributes = DateScene.bill.attributes.copy(invite = true))

    @Test
    fun aMailWithNoStripOfItsOwnShowsItsDateWhileTheBodyLoads() {
        open(DateScene.bill)

        compose.onNode(date).assertExists()
    }

    @Test
    fun aMailWithAnInviteShowsTheDateOnlyOnceTheBodyHoldsNone() {
        open(invited())
        compose.onNode(date).assertDoesNotExist()

        arrive()

        compose.waitForNode(date)
    }

    @Test
    fun aMailWhoseInviteFileHoldsNoneShowsItsDateOnceThatIsKnown() {
        val answer = CompletableDeferred<Invite?>()
        val invites =
            object : Invites by FakeInvites(InviteFixtures.invite) {
                override suspend fun find(source: InviteFile) = answer.await()
            }
        val mail = InviteFixtures.mail.copy(attributes = InviteFixtures.mail.attributes.copy(invite = true))
        val context =
            InviteFixtures
                .read(invites, CoroutineScope(Dispatchers.Main))
                .withDates(mailDates(mail.emailId to DateScene.due))
        compose.showDated(mail, context)
        compose.waitForIdle()
        compose.onNode(date).assertDoesNotExist()

        answer.complete(null)

        compose.waitForNode(date)
    }

    @Test
    fun aMailWithACodeNeverShowsTheDate() {
        val message = DateScene.bill.copy(subject = "Your sign-in code", preview = "Your sign-in code is 482913.")
        val code = SignInCode("482913", null)
        open(message, ReadViewFixtures.content(message).copy(signInCode = code))
        compose.onNode(date).assertDoesNotExist()

        arrive()

        compose.waitForNode(hasText("482", substring = true))
        compose.onNode(date).assertDoesNotExist()
    }
}
