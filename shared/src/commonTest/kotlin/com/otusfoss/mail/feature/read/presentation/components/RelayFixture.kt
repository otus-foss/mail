package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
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
import com.otusfoss.mail.feature.read.domain.ConversationPages
import com.otusfoss.mail.feature.read.domain.KnownPeople
import com.otusfoss.mail.feature.read.domain.LinkCheck
import com.otusfoss.mail.feature.read.presentation.CopiedCodes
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

/**
 * A Read view page of three remote images for the relay route's tests, with recording message
 * images and cache, the toasts, and the work launched.
 */
internal class RelayFixture {
    val toasts = ToastState()
    val images = RecordingImages()
    val cache = RecordingCache()
    val work = mutableListOf<suspend () -> Unit>()
    val page =
        MailMessage(
            "ada/e1",
            MailSender("Grace", "grace@example.org"),
            "Plans",
            "",
            ReceivedAt("2026-10-01", "09:00"),
            MailLocation("Inbox", "Ada", accountId = "login-1", mailboxId = "a", mailboxIds = setOf("a")),
            emailId = "e1",
        )
    val key = MessageKey("login-1", "e1")
    val addresses = listOf(QUEUED, CACHED, FAILED)
    val body = PageBody.Loaded(MessageContent("", false, MessageHtml(HTML, remoteContent = true)))
    val state = ReadState(page)
    private val inbox = MessageFolder("a", listOf("Inbox"), role = MailboxRole.Inbox)

    /** The look of the page under [setting] on [route]. */
    fun look(
        setting: RemoteImages,
        route: ImageRoute = ImageRoute.OtusRelay,
        relay: ReadRelay = ReadRelay(images, cache),
    ): ReadPageLook = ReadPageLook(context(setting, route, relay), state, page, emptySet(), mapOf("a" to inbox))

    /** The relay route's look of the page's images under [setting]. */
    fun relay(setting: RemoteImages): RelayLook =
        RelayLook(context(setting, ImageRoute.OtusRelay, ReadRelay(images, cache)), state)

    /** The only toast on screen. */
    val toast: ToastMessage get() = toasts.messages.single()

    /** Runs the work launched, such as a load through the relay. */
    suspend fun runWork() = work.forEach { it() }

    /** The Read view's context with [setting] on [route], and the attachments of [files]. */
    fun context(
        setting: RemoteImages = RemoteImages.Never,
        route: ImageRoute = ImageRoute.Direct,
        relay: ReadRelay = ReadRelay(),
        files: ReadFiles = ReadFiles(downloads = null, saved = null, printer = null),
    ) = ReadContext(
        ReadLoads(
            ConversationMessages { ConversationPages(listOf(it), complete = true) },
            content = { flowOf(null) },
            LinkCheck { null },
        ),
        ReadFolders(of = { emptyList() }, newFolder = null),
        ReadPrivacy({ setting }, { emptyList() }, KnownPeople { emptySet() }, {}, { route }, relay),
        ReadServices(
            newsletters = null,
            headers = null,
            edits = null,
            person = null,
            files = files,
            categories = null,
            sender = ReadSender(blocks = null),
        ),
        ReadEffects(toasts, launch = { work += it }, CopiedCodes()),
        ReadDisplay(showQuotes = { false }),
        ReadReplies(OwnAddresses(emptyMap()), onCompose = {}),
    )

    /** Message images that record every observed message and every load the user asked for. */
    class RecordingImages : MessageImages {
        val observed = mutableListOf<MessageKey>()
        val loads = mutableListOf<Pair<MessageKey, List<String>>>()
        var failure: Exception? = null

        override fun states(message: MessageKey): Flow<Map<String, ImageState>> {
            observed += message
            return emptyFlow()
        }

        override suspend fun loadNow(
            message: MessageKey,
            urls: List<String>,
        ) {
            loads += message to urls
            failure?.let { throw it }
        }
    }

    /** A cache that holds one PNG for every address and records its reads. */
    class RecordingCache : RemoteImageCache {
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

        override suspend fun bytes(loginId: String) = 0L

        override suspend fun restore(loginId: String) = Unit

        override suspend fun forget(loginId: String) = true

        override suspend fun forgetAllBut(savedLogins: suspend () -> Collection<String>?) = true
    }

    companion object {
        const val QUEUED = "https://q.example/a.png"
        const val CACHED = "https://c.example/b.png"
        const val FAILED = "https://f.example/c.png"
        const val HTML = "<img src=\"$QUEUED\"><img src=\"$CACHED\"><img src=\"$FAILED\">"
        val PNG = byteArrayOf(1, 2, 3)
    }
}
