package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.PushKeys
import com.otusfoss.core.jmap.PushMessage
import com.otusfoss.core.jmap.push.PushEndpoint
import com.otusfoss.core.jmap.push.PushStatus
import com.otusfoss.core.jmap.push.PushSubscriptions
import com.otusfoss.mail.feature.notifications.domain.MailPush
import com.otusfoss.mail.feature.notifications.domain.PushDeliveryStatus
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

internal class ApplePushSession<S : PushServices>(
    private val host: ApplePushPlatform,
    baseUrl: String,
    http: HttpClient,
    createServices: () -> S,
) {
    private val storage = ApplePushStorage(host)
    val bridge = baseUrl.takeIf { it.isNotBlank() }?.let { ApplePushBridge(it, http) }
    val services: S by lazy(createServices)
    private val subscriptions: PushSubscriptions by lazy {
        val saved = host.read("install")
        val secret = saved ?: host.createIdentifier()
        if (saved == null) check(host.write("install", secret))
        val deviceIds = { login: String -> deviceClientId("ios-", secret, login) }
        services.pushSubscriptions(storage, deviceIds, MailPush.Deliveries) { login ->
            val registration = storage.registrations()[login]
            if (registration != null) checkNotNull(bridge).active(registration.route, value = false)
        }
    }
    private val lock = Mutex()

    /** The logins of the last sync that left none waiting for verification; null while one waits. */
    private var settledLogins: List<String>? = null
    var results = emptyMap<String, PushDeliveryStatus>()
    var registrationError = false
    var token: String? = null
    var enabled: Boolean
        get() = host.read("enabled") == "true"
        set(value) {
            check(host.write("enabled", value.toString()))
        }

    suspend fun forget(loginId: String) {
        lock.withLock { remove(loginId) }
    }

    private suspend fun remove(loginId: String) {
        val registration = storage.registrations()[loginId]
        if (registration != null) {
            // Revocation must succeed before deleting the local capability used to stop alerts.
            try {
                bridge?.delete(registration.route)
            } catch (_: ApplePushRouteExpired) {
                // Already revoked.
            }
            host.removeKey(registration.keyId)
            storage.save(storage.registrations() - loginId)
        }
        subscriptions.forget(loginId)
        results = results - loginId
    }

    /** [replaceUnconfirmed] registers again where the bridge's push was late or lost. */
    suspend fun syncSafely(replaceUnconfirmed: Boolean = false): Boolean = guarded { sync(replaceUnconfirmed) }

    /** Answers the bridge's silent push. A route this device did not register is left alone. */
    suspend fun confirm(
        routeId: String,
        confirmation: String,
    ): Boolean =
        guarded {
            val (login, registration) =
                storage.registrations().entries.find { it.value.route.id == routeId && !it.value.confirmed }
                    ?: return@guarded
            checkNotNull(bridge).confirm(registration.route, confirmation)
            storage.save(storage.registrations() + (login to registration.copy(confirmed = true)))
            sync()
        }

    /**
     * The foreground check: syncs only while a login waits for verification, after a failed sync, or
     * when the logins changed. A settled device sends the bridge nothing until the next sync.
     */
    suspend fun checkSafely(): Boolean =
        guarded {
            if (services.notificationLogins().map { it.id } != settledLogins) sync()
        }

    private suspend fun guarded(work: suspend () -> Unit): Boolean =
        lock.withLock {
            try {
                work()
                true
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                settledLogins = null
                results = services.logins().associate { it.id to PushDeliveryStatus.Unavailable }
                false
            }
        }

    private suspend fun sync(replaceUnconfirmed: Boolean = false) {
        settledLogins = null
        val push = subscriptions
        val client = bridge ?: return
        val logins = services.notificationLogins().map { it.id }
        storage
            .registrations()
            .keys
            .filter { !enabled || it !in logins }
            .forEach { remove(it) }
        val deviceToken = (token ?: host.read("token")).takeIf { enabled && !registrationError }
        if (deviceToken != null) {
            if (replaceUnconfirmed) storage.unconfirmed().forEach { succeeds { remove(it) } }
            syncLogins(logins, deviceToken, client, push)
        }
        // Turning pushes on, a new device token, or the next foreground activation syncs again.
        val waiting = deviceToken != null && results.values.any { it in RETRIED }
        settledLogins = logins.takeUnless { waiting }
    }

    private suspend fun syncLogins(
        logins: List<String>,
        deviceToken: String,
        client: ApplePushBridge,
        push: PushSubscriptions,
    ) {
        val unconnected = logins.filterNot { login -> succeeds { connect(login, deviceToken, client, push) } }
        push.sync()
        val unreceived =
            storage
                .registrations()
                .filterNot { (login, registration) -> succeeds { host.receive(login, registration, client, push) } }
                .keys
        push.sync()
        val statuses = push.status()
        val unrenewed =
            storage
                .registrations()
                .filterNot { (login, registration) ->
                    succeeds { client.active(registration.route, statuses[login] == PushStatus.Active) }
                }.keys
        val failed = unconnected + unreceived + unrenewed
        val unconfirmed = storage.unconfirmed()
        results =
            logins.associateWith { login ->
                val delivery = statuses[login].delivery
                when {
                    login in failed -> PushDeliveryStatus.Unavailable
                    login in unconfirmed && delivery == PushDeliveryStatus.Active -> PushDeliveryStatus.Connecting
                    else -> delivery
                }
            }
    }

    private suspend fun connect(
        login: String,
        deviceToken: String,
        client: ApplePushBridge,
        push: PushSubscriptions,
    ) {
        val old = storage.registrations()[login]
        if (old != null && old.token != deviceToken) remove(login)
        val registration = storage.registrations()[login] ?: register(login, deviceToken, client)
        try {
            client.pending(registration.route)
            push.setEndpoint(
                login,
                PushEndpoint(
                    client.endpoint(registration.route),
                    Json.decodeFromString<PushKeys>(registration.keys),
                ),
            )
        } catch (_: ApplePushRouteExpired) {
            storage.save(storage.registrations() - login)
            host.removeKey(registration.keyId)
            push.clearEndpoint(login)
        }
    }

    private suspend fun register(
        login: String,
        deviceToken: String,
        client: ApplePushBridge,
    ): AppleRegistration {
        val keyId = host.createIdentifier()
        val keys = checkNotNull(host.createKey(keyId)) { "Push keys unavailable" }
        var saved = false
        try {
            val route = client.register(deviceToken, keyId)
            val registration = AppleRegistration(route, keyId, keys, deviceToken)
            storage.save(storage.registrations() + (login to registration))
            saved = true
            return registration
        } finally {
            if (!saved) host.removeKey(keyId)
        }
    }
}

/** Runs one login's step. A failure marks only that login, so the others still sync and renew their routes. */
private suspend fun succeeds(step: suspend () -> Unit): Boolean =
    try {
        step()
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    }

/** Takes what waits for [login] on the bridge: its verification, or word of new mail. */
private suspend fun ApplePushPlatform.receive(
    login: String,
    registration: AppleRegistration,
    client: ApplePushBridge,
    push: PushSubscriptions,
) {
    client.pending(registration.route).forEach { messageId ->
        val payload = client.message(messageId) ?: return@forEach
        val text = decrypt(registration.keyId, Base64.encode(payload))
        when (val message = text?.let(::readPush)) {
            is PushMessage.Verification -> push.receive(login, message)
            is PushMessage.StateChange -> showDelivery(message)
            else -> Unit
        }
        client.acknowledge(registration.route, messageId)
    }
}

/** Text that is not a push object is acknowledged like an unknown type, or it would block the queue forever. */
private fun readPush(text: String): PushMessage? =
    try {
        PushMessage.decode(text)
    } catch (_: JmapException) {
        null
    }

/** A sync that leaves a login in one of these states runs again at the next foreground check. */
private val RETRIED = setOf(PushDeliveryStatus.Connecting, PushDeliveryStatus.Unavailable)

private fun ApplePushPlatform.showDelivery(message: PushMessage.StateChange) {
    if (message.changed.values.any { "EmailDelivery" in it }) showNewMail()
}
