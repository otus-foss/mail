package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.core.storage.StringMapStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal class ApplePushStorage(
    private val host: ApplePushPlatform,
) : StringMapStore {
    override fun read(): Map<String, String> =
        host.read("subscriptions")?.let { Json.decodeFromString(it) } ?: emptyMap()

    override fun write(values: Map<String, String>) {
        check(host.write("subscriptions", Json.encodeToString(values)))
    }

    fun registrations(): Map<String, AppleRegistration> =
        host.read("routes")?.let { Json.decodeFromString(it) } ?: emptyMap()

    /** The logins whose route the bridge does not count yet, so it rings nothing. */
    fun unconfirmed(): Set<String> = registrations().filterValues { !it.confirmed }.keys

    fun save(registrations: Map<String, AppleRegistration>) {
        check(host.write("routes", Json.encodeToString(registrations)))
    }
}

@Serializable
internal data class AppleRegistration(
    val route: ApplePushRoute,
    val keyId: String,
    val keys: String,
    val token: String,
    /** Whether the bridge got the secret back that it pushed to this device. */
    val confirmed: Boolean = false,
)
