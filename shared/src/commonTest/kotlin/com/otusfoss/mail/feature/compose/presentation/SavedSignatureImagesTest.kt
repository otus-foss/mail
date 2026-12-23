package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.feature.compose.data.toDraft
import com.otusfoss.mail.testing.DraftServer
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A signed copy opened again goes out with every image its signature shows, and with no other. */
@OptIn(ExperimentalCoroutinesApi::class)
class SavedSignatureImagesTest {
    private val server = DraftServer()
    private val me = MailSender("Ada", "ada@example.org", "ada")
    private val logo = Signature("""<div><img src="data:image/png;base64,iVBORw0KGgo=" width="96" alt=""></div>""")
    private val banner = Signature("""<div><img src="data:image/gif;base64,R0lGODlh" width="96" alt=""></div>""")
    private val alias = SendIdentity("s", me.copy(address = "alias@example.org"), htmlSignature = banner.html)
    private val signed = Draft("ada", from = me, to = listOf(me), body = "Hi", signature = logo)

    /** This draft after a save to the server and a load for Write. */
    private suspend fun Draft.saved(): Draft {
        server.drafts.save(this).getOrThrow()
        return server.stored().toDraft("ada", whole = false).copy(from = from, to = to)
    }

    private fun TestScope.opened(
        draft: Draft,
        drafts: FakeDrafts = FakeDrafts(),
        held: SentMessage? = null,
    ) = opened(ComposeRequest.Resume(draft, ComposeRequest.New("ada"), asSaved = held == null, held = held), drafts)

    private fun TestScope.opened(
        request: ComposeRequest,
        drafts: FakeDrafts = FakeDrafts(),
    ) = ComposeState(
        ComposeServices(drafts, { _, _ -> emptyList() }),
        backgroundScope,
        request,
        ComposeOrigin("ada", listOf(ComposeAccount("ada", "Ada")), listOf(me.address)),
    )

    /** Saves [draft] to the server and checks that its images and its image parts match, one to one. */
    private suspend fun assertComplete(
        draft: Draft,
        blobs: List<String>,
    ) {
        server.drafts.save(draft).getOrThrow()
        val shown = Regex("""src="cid:([^"]+)"""").findAll(server.html).map { it.groupValues[1] }.toSet()
        assertEquals(shown.toList().sorted(), server.parts.mapNotNull { it.cid }.sorted(), server.html)
        assertEquals(blobs, server.parts.map { it.blobId })
    }

    @Test
    fun aReopenedDraftKeepsTheImageWhenIdentitiesFailToLoad() =
        runTest {
            val drafts = FakeDrafts()
            val state = opened(signed.saved(), drafts)
            state.loadIdentities()
            runCurrent()
            state.edit { it.copy(subject = "Lunch") }
            state.close()
            runCurrent()
            assertComplete(drafts.saved.last(), listOf("B1"))
        }

    @Test
    fun aSendBeforeIdentitiesLoadKeepsTheImage() =
        runTest {
            val outgoing = assertNotNull(opened(signed.saved()).handOff())
            assertComplete(outgoing.ready(), listOf("B1"))
        }

    @Test
    fun aCopyFromAnUnknownAddressKeepsTheImage() =
        runTest {
            val state = opened(signed.saved(), FakeDrafts(signed = listOf(alias)))
            state.loadIdentities()
            runCurrent()
            assertComplete(assertNotNull(state.handOff()).ready(), listOf("B1"))
        }

    @Test
    fun anEditedScheduledMailKeepsTheImageThroughUndo() =
        runTest {
            val state = opened(signed.saved(), held = SentMessage("ada", "e9", "s1"))
            assertComplete(assertNotNull(state.handOff()).ready(), listOf("B1"))
            assertComplete(assertNotNull(opened(state.reopening()).handOff()).ready(), listOf("B1"))
        }

    @Test
    fun aKnownIdentitySignsWithItsCurrentImageOnly() =
        runTest {
            val current = SendIdentity("w", me, htmlSignature = banner.html)
            val state = opened(signed.saved(), FakeDrafts(signed = listOf(current)))
            state.loadIdentities()
            runCurrent()
            assertComplete(assertNotNull(state.handOff()).ready(), listOf("B2"))
            assertTrue("image/gif" in server.uploads.last())
        }

    @Test
    fun anotherFromAddressDropsTheOldImage() =
        runTest {
            val state = opened(signed.saved(), FakeDrafts(signed = listOf(alias)))
            state.loadIdentities()
            runCurrent()
            state.chooseFrom(alias)
            assertComplete(assertNotNull(state.handOff()).ready(), listOf("B2"))
        }

    @Test
    fun turningTheSignatureOffDropsTheImage() =
        runTest {
            val state = opened(signed.copy(html = "<b>Hi</b>").saved())
            state.showSignature(on = false)
            assertComplete(assertNotNull(state.handOff()).ready(), emptyList())
        }

    @Test
    fun anImageTheTextShowsTooIsKeptOnce() =
        runTest {
            val state = opened(signed.copy(html = "<p>Hi</p>" + logo.html).saved())
            assertComplete(assertNotNull(state.handOff()).ready(), listOf("B1"))
        }

    @Test
    fun anImageTheTextNoLongerShowsStaysInTheSignature() =
        runTest {
            val state = opened(signed.copy(html = "<p>Hi</p>" + logo.html).saved())
            state.edit { it.copy(html = "<p>Hi</p>", attachments = emptyList()) }
            assertComplete(assertNotNull(state.handOff()).ready(), listOf("B1"))
        }

    @Test
    fun theImageIsNoAttachment() =
        runTest {
            val plan = DraftAttachment("f1", "plan.pdf", "application/pdf", 3, AttachmentBlob("ada", "plan"))
            val reopened = signed.copy(attachments = listOf(plan)).saved()
            assertEquals(listOf("plan.pdf"), opened(reopened).draft.attachments.map { it.name })
            assertComplete(reopened, listOf("B1", "plan"))
        }
}
