package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.AvatarRequest
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.core.avatar.avatarEmailKey
import com.otusfoss.core.avatar.generatedAvatar
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.pictured
import com.otusfoss.mail.core.messages.presentation.avatar
import com.otusfoss.mail.core.messages.presentation.avatarRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * The avatars of the people a feed's rows show and of its accounts. Local images come back before a load shows, and
 * network photos follow without blocking mail or showing errors. The local images are looked up one by one on [files],
 * where the service reads them. From the UI thread each lookup would wait for that thread, which is busy while a list
 * opens, before the next one starts.
 */
internal class FeedAvatars(
    private val service: AvatarService?,
    private val files: CoroutineContext = EmptyCoroutineContext,
) {
    // The options the shown avatars were found with.
    private var shownOptions: AvatarOptions? = null

    /** Records that the shown rows' avatars were found with [options]. */
    fun shown(options: AvatarOptions) {
        shownOptions = options
    }

    /**
     * [incoming] with the local images of the people it shows, and the account avatars [shown] already has.
     * Avatars found with other [options], such as website icons since turned off, are not carried over.
     */
    suspend fun restored(
        incoming: List<MailMessage>,
        shown: List<MailMessage>,
        options: AvatarOptions,
    ): List<MailMessage> {
        val avatars = service ?: return incoming
        val kept = shown.takeIf { options == shownOptions }.orEmpty()
        val previous = kept.map { it.pictured }.associate { it.key() to it.avatar }
        val accounts = kept.associate { it.location.accountId to it.location.accountAvatar }
        val restored = mutableMapOf<SenderKey, ResolvedAvatar?>()
        return withContext(files) {
            incoming.map { message ->
                val person = message.pictured
                val key = person.key()
                if (key !in restored) {
                    restored[key] =
                        person
                            .avatarRequest()
                            ?.let { keepIdenticalImage(avatars.cached(it, options), previous[key]) }
                }
                val avatar = restored[key]?.copy(fallback = generatedAvatar(person.name, person.address))
                val location = message.location.copy(accountAvatar = accounts[message.location.accountId])
                message.withPictured(person.copy(avatar = avatar)).copy(location = location)
            }
        }
    }

    /**
     * Resolves the people [messages] show and their accounts, and applies the results with [edit] while
     * [isCurrent] says the load that asked is still the newest. Results that arrive within
     * [AVATAR_BATCH_WINDOW] of each other go in one [edit], so the list changes once for them, and
     * whatever is left applies as soon as every lookup is done.
     */
    suspend fun resolve(
        messages: List<MailMessage>,
        options: AvatarOptions,
        isCurrent: () -> Boolean,
        edit: ((MailMessage) -> MailMessage) -> Unit,
    ) {
        val avatars = service ?: return
        coroutineScope {
            val batch = AvatarBatch(this, isCurrent, edit)
            coroutineScope {
                launch { resolveAccounts(avatars, messages, options, isCurrent, batch::add) }
                resolvePeople(avatars, messages, options, isCurrent, batch::add)
            }
            batch.flush()
        }
    }

    /** Each account's own address resolves like a sender, for the inbox picker. */
    private suspend fun resolveAccounts(
        service: AvatarService,
        messages: List<MailMessage>,
        options: AvatarOptions,
        isCurrent: () -> Boolean,
        edit: ((MailMessage) -> MailMessage) -> Unit,
    ) {
        coroutineScope {
            messages
                .map { it.location }
                .distinctBy { it.accountId }
                .filter { it.accountAddress.isNotBlank() }
                .forEach { account ->
                    launch {
                        val request = AvatarRequest(account.accountId, account.accountAddress, account.account)
                        val resolved = service.resolve(request, options)
                        if (!isCurrent()) return@launch
                        val avatar = keepIdenticalImage(resolved, account.accountAvatar) ?: resolved
                        edit { message -> message.withAccountAvatar(account.accountId, avatar) }
                    }
                }
        }
    }

    private suspend fun resolvePeople(
        service: AvatarService,
        messages: List<MailMessage>,
        options: AvatarOptions,
        isCurrent: () -> Boolean,
        edit: ((MailMessage) -> MailMessage) -> Unit,
    ) {
        coroutineScope {
            messages
                .map { it.pictured }
                .distinctBy { it.key() }
                .forEach { person ->
                    val request = person.avatarRequest() ?: return@forEach
                    launch {
                        val resolved = service.resolve(request, options)
                        if (!isCurrent()) return@launch
                        val avatar = keepIdenticalImage(resolved, person.avatar) ?: resolved
                        edit { message -> message.withAvatarOf(person, avatar) }
                    }
                }
        }
    }
}

/**
 * Collects the edits of avatars that arrive within [AVATAR_BATCH_WINDOW] of the first, and applies
 * them with [apply] in one change, while [isCurrent]. Each change rebuilds every row of the list,
 * so photos and icons that come from the network one by one must not each change it alone. The
 * window's timer runs in [scope], which must run on one thread, as the feed's does.
 */
private class AvatarBatch(
    private val scope: CoroutineScope,
    private val isCurrent: () -> Boolean,
    private val apply: ((MailMessage) -> MailMessage) -> Unit,
) {
    private val pending = mutableListOf<(MailMessage) -> MailMessage>()
    private var timer: Job? = null

    fun add(edit: (MailMessage) -> MailMessage) {
        pending += edit
        // The first edit of a batch starts the window; the ones that arrive in it wait with it.
        if (timer == null) {
            timer =
                scope.launch {
                    delay(AVATAR_BATCH_WINDOW)
                    flush()
                }
        }
    }

    /** Applies the waiting edits at once and closes the window. */
    fun flush() {
        timer?.cancel()
        timer = null
        if (pending.isEmpty()) return
        val edits = pending.toList()
        pending.clear()
        if (isCurrent()) apply { message -> edits.fold(message) { edited, next -> next(edited) } }
    }
}

/** How long avatar results gather before the list changes once for all of them. */
private val AVATAR_BATCH_WINDOW = 200.milliseconds

/** A brand logo shows only for mail that passed DMARC, so a sender's other mail looks up apart. */
private data class SenderKey(
    val accountKey: String,
    val email: String,
    val brandDomain: String?,
)

private fun MailSender.key() = SenderKey(accountKey, avatarEmailKey(address), brandDomain)

/** Disk restoration may allocate new bytes. Keep a displayed image's identity when its content matches. */
private fun keepIdenticalImage(
    current: ResolvedAvatar?,
    previous: ResolvedAvatar?,
): ResolvedAvatar? {
    val image = previous?.image ?: return current
    return if (current?.image?.bytes?.contentEquals(image.bytes) == true) current.copy(image = image) else current
}

private fun MailMessage.withAccountAvatar(
    accountId: String,
    avatar: ResolvedAvatar,
): MailMessage = if (location.accountId == accountId) copy(location = location.copy(accountAvatar = avatar)) else this

private fun MailMessage.withAvatarOf(
    person: MailSender,
    avatar: ResolvedAvatar,
): MailMessage =
    if (pictured.key() == person.key()) {
        withPictured(
            pictured.copy(avatar = avatar.copy(fallback = generatedAvatar(pictured.name, pictured.address))),
        )
    } else {
        this
    }

private fun MailMessage.withPictured(person: MailSender): MailMessage =
    if (awaited == null) copy(sender = person) else copy(awaited = person)
