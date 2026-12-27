package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.tracking.domain.Shipment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A page's body: still loading, loaded, or failed, when the preview stays with a note. */
sealed interface PageBody {
    data object Loading : PageBody

    data class Loaded(
        val content: MessageContent,
    ) : PageBody

    data object Failed : PageBody
}

/** The Read view's page bodies by message id, and the pages whose remote images the user showed. */
@Stable
class PageBodies {
    private val bodies = mutableStateMapOf<String, PageBody>()
    private val complete = mutableSetOf<String>()

    /** The complete bodies, the one asked for longest ago first. */
    private val recent = mutableListOf<String>()
    private val shipments = mutableStateMapOf<String, Shipment>()
    private val loading = mutableMapOf<String, Mutex>()
    private val imagesShown = mutableStateListOf<String>()

    fun body(message: MailMessage): PageBody = bodies[message.id] ?: PageBody.Loading

    /** The parcel [message]'s body reported, also after the body itself was let go. */
    fun shipment(message: MailMessage): Shipment? = shipments[message.id]

    /**
     * Loads [message]'s body once, showing each version [loadContent] gives, such as the text before
     * its inline images; a failure shows only after the load answered. A load cut short runs again.
     * Whoever asks while it loads waits for it, so a page and the date line fetch it once. Only the
     * [KEPT_BODIES] asked for last stay; an older one loads again when its page shows.
     */
    suspend fun load(
        message: MailMessage,
        loadContent: (MailMessage) -> Flow<MessageContent?>,
    ) {
        loading.getOrPut(message.id) { Mutex() }.withLock {
            if (message.id !in complete) {
                loadContent(message).collect { show(message.id, it) }
                if (bodies[message.id] is PageBody.Loaded) complete += message.id
            }
            keep(message.id)
        }
    }

    private fun show(
        id: String,
        content: MessageContent?,
    ) {
        bodies[id] = content?.let(PageBody::Loaded) ?: PageBody.Failed
        content?.shipment?.let { shipments[id] = it }
    }

    /** Marks the body of [id] as asked for now, and lets go of those beyond [KEPT_BODIES]. */
    private fun keep(id: String) {
        if (id !in complete) return
        recent -= id
        recent += id
        while (recent.size > KEPT_BODIES) {
            val oldest = recent.removeAt(0)
            complete -= oldest
            bodies -= oldest
        }
    }

    /** Remote images the user showed for this message only. */
    fun imagesShown(message: MailMessage): Boolean = message.id in imagesShown

    fun showImages(message: MailMessage) {
        if (message.id !in imagesShown) imagesShown += message.id
    }

    /** Blocks [message]'s remote images again after the user showed them. */
    fun hideImages(message: MailMessage) {
        imagesShown -= message.id
    }
}

/**
 * How many loaded bodies stay, each up to megabytes with its inline images. More than the pages
 * composed at once, whose bodies must not leave under them.
 */
private const val KEPT_BODIES = 8
