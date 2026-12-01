package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.designsystem.mail.read.elements.LocalImageState
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmQuestion
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.remoteimages.domain.CachedImage
import com.otusfoss.mail.core.remoteimages.domain.ImageState
import com.otusfoss.mail.core.remoteimages.domain.ImageType
import com.otusfoss.mail.core.remoteimages.domain.MessageImages
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.remoteimages.domain.RemoteImageCache
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.feature.read.domain.ConversationMessages
import com.otusfoss.mail.feature.read.domain.KnownPeople
import com.otusfoss.mail.feature.read.presentation.NewsletterSteps
import com.otusfoss.mail.feature.read.presentation.PageBody
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.ReadEffects
import com.otusfoss.mail.feature.read.presentation.ReadFiles
import com.otusfoss.mail.feature.read.presentation.ReadFolders
import com.otusfoss.mail.feature.read.presentation.ReadLoads
import com.otusfoss.mail.feature.read.presentation.ReadPrivacy
import com.otusfoss.mail.feature.read.presentation.ReadRelay
import com.otusfoss.mail.feature.read.presentation.ReadReplies
import com.otusfoss.mail.feature.read.presentation.ReadSender
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.ReadState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Read view's images on the relay route: shown from the device, loaded only when the user asks. */
class RelayImagesTest {
    private val toasts = ToastState()
    private val images = RecordingImages()
    private val cache = RecordingCache()
    private val work = mutableListOf<suspend () -> Unit>()
    private val asked = mutableListOf<Pair<ConfirmQuestion, () -> Unit>>()
    private val page =
        MailMessage(
            "ada/e1",
            MailSender("Grace", "grace@example.org"),
            "Plans",
            "",
            ReceivedAt("2026-10-01", "09:00"),
            MailLocation("Inbox", "Ada", accountId = "login-1", mailboxId = "a", mailboxIds = setOf("a")),
            emailId = "e1",
        )
    private val html = "<img src=\"$QUEUED\"><img src=\"$CACHED\"><img src=\"$FAILED\">"
    private val body = PageBody.Loaded(MessageContent("", false, MessageHtml(html, remoteContent = true)))
    private val states = mapOf(QUEUED to ImageState.Queued, CACHED to ImageState.Cached, FAILED to ImageState.Failed)
    private val state = ReadState(page)
    private val inbox = MessageFolder("a", listOf("Inbox"), role = MailboxRole.Inbox)

    private fun look(
        setting: RemoteImages,
        route: ImageRoute = ImageRoute.OtusRelay,
        relay: ReadRelay = ReadRelay(images, cache),
    ) = ReadPageLook(context(setting, route, relay), state, page, emptySet(), mapOf("a" to inbox), { question, run ->
        asked += question to run
    })

    @Test
    fun aShownPageUsesTheDeviceCopiesAndNeverLoads() =
        runTest {
            val shown = look(RemoteImages.Always).images(page, body, states)
            assertFalse(shown.load, "The web view never loads remote images on the relay route")
            val local = shown.local!!
            assertEquals(LocalImageState.Queued, local.states[QUEUED])
            assertEquals(LocalImageState.Cached, local.states[CACHED])
            assertEquals(LocalImageState.Failed, local.states[FAILED])
            val image = local.read(CACHED)!!
            assertEquals("image/png", image.mediaType)
            assertContentEquals(PNG, image.bytes)
            assertEquals(listOf("login-1" to CACHED), cache.reads)
            assertEquals(emptyList(), images.loads)
            assertEquals(emptyList(), images.observed, "Building the page only reads the states it was given")
        }

    @Test
    fun thePageWaitsForTheStatesOnce() {
        val waiting = look(RemoteImages.Always).images(page, body, states = null)
        assertTrue(waiting.waiting)
        assertNull(waiting.local)
    }

    @Test
    fun withoutACacheNothingCountsAsCached() {
        val local = look(RemoteImages.Always, relay = ReadRelay(images)).images(page, body, states).local!!
        assertEquals(LocalImageState.NotQueued, local.states[CACHED])
    }

    @Test
    fun aFailedImageLoadsThroughTheRelayOnlyAfterTheWarning() =
        runTest {
            val look = look(RemoteImages.Always)
            look.images(page, body, mapOf(CACHED to ImageState.Cached, FAILED to ImageState.Failed)).onPlaceholder!!()
            val toast = toasts.messages.single()
            assertEquals("Some images couldn't be downloaded", toast.text)
            toast.action!!.onClick()
            assertEquals(emptyList(), images.loads, "Nothing loads before the warning is confirmed")
            val (question, confirm) = asked.single()
            assertEquals("Load through relay", question.label)
            assertTrue("sender can see when" in question.message)
            confirm()
            work.forEach { it() }
            assertEquals(listOf(MessageKey("login-1", "e1") to listOf(QUEUED, CACHED, FAILED)), images.loads)
        }

    @Test
    fun queuedImagesSayTheyAreDownloadingWithoutALoad() {
        look(RemoteImages.Always).images(page, body, states).onPlaceholder!!()
        val toast = toasts.messages.single()
        assertEquals("Images are downloading in the background", toast.text)
        assertNull(toast.action)
    }

    @Test
    fun aBlockedMessageShowsThroughTheRelayNeverTheWebView() =
        runTest {
            val look = look(RemoteImages.Never)
            val blocked = look.images(page, body, states = null)
            assertFalse(blocked.load)
            assertNull(blocked.local)
            blocked.onPlaceholder!!()
            toasts.messages
                .single()
                .action!!
                .onClick()
            assertFalse(state.bodies.imagesShown(page), "Showing waits for the warning")
            asked.single().second()
            work.forEach { it() }
            assertTrue(state.bodies.imagesShown(page))
            assertEquals(listOf(MessageKey("login-1", "e1") to listOf(QUEUED, CACHED, FAILED)), images.loads)
            val shown = look.images(page, body, states)
            assertFalse(shown.load)
            assertEquals(LocalImageState.Cached, shown.local!!.states[CACHED])
        }

    @Test
    fun theDirectRouteIsUnchanged() {
        val look = look(RemoteImages.Always, route = ImageRoute.Direct)
        val shown = look.images(page, body, states)
        assertTrue(shown.load)
        assertNull(shown.local)
        assertNull(shown.onPlaceholder)
        val blocked = look(RemoteImages.Never, route = ImageRoute.Direct).images(page, body)
        blocked.onPlaceholder!!()
        toasts.messages
            .single()
            .action!!
            .onClick()
        assertTrue(state.bodies.imagesShown(page))
        assertEquals(emptyList(), asked)
        assertEquals(emptyList(), images.loads)
    }

    private fun context(
        setting: RemoteImages,
        route: ImageRoute,
        relay: ReadRelay,
    ) = ReadContext(
        ReadLoads(ConversationMessages { listOf(it) }, content = { flowOf(null) }),
        ReadFolders(of = { emptyList() }, cameFrom = { emptySet() }, newFolder = null),
        ReadPrivacy({ setting }, { emptyList() }, KnownPeople { emptySet() }, {}, { route }, relay),
        ReadServices(null, null, null, null, ReadFiles(null, null, null), null, ReadSender(null)),
        ReadEffects(toasts, launch = { work += it }, NewsletterSteps()),
        ReadDisplay(showQuotes = { false }, zen = { false }, setZen = {}),
        ReadReplies(OwnAddresses(emptyMap()), onCompose = {}),
    )

    /** Message images that record every observed message and every load the user asked for. */
    private class RecordingImages : MessageImages {
        val observed = mutableListOf<MessageKey>()
        val loads = mutableListOf<Pair<MessageKey, List<String>>>()

        override fun states(message: MessageKey): Flow<Map<String, ImageState>> {
            observed += message
            return emptyFlow()
        }

        override suspend fun loadNow(
            message: MessageKey,
            urls: List<String>,
        ) {
            loads += message to urls
        }
    }

    /** A cache that holds one PNG for every address and records its reads. */
    private class RecordingCache : RemoteImageCache {
        val reads = mutableListOf<Pair<String, String>>()

        override suspend fun read(
            loginId: String,
            url: String,
        ): CachedImage {
            reads += loginId to url
            return CachedImage(PNG, ImageType.Png)
        }

        override suspend fun contains(
            loginId: String,
            url: String,
        ) = true

        override suspend fun write(
            loginId: String,
            url: String,
            image: CachedImage,
        ) = false

        override suspend fun forget(loginId: String) = Unit
    }

    private companion object {
        const val QUEUED = "https://q.example/a.png"
        const val CACHED = "https://c.example/b.png"
        const val FAILED = "https://f.example/c.png"
        val PNG = byteArrayOf(1, 2, 3)
    }
}
