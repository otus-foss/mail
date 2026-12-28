package com.otusfoss.mail.live

import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.PushKeys
import com.otusfoss.core.jmap.PushSubscriptionGetMethod
import com.otusfoss.core.jmap.push.PushEndpoint
import com.otusfoss.core.jmap.push.PushStatus
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.feature.notifications.domain.MailPush
import org.junit.Assume.assumeTrue
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals

class LivePushTest {
    /**
     * Stalwart refuses an endpoint on this machine, and Apache James refuses the Web Push keys
     * Mail sends, so what runs here is the refusal. Creating a subscription and delivering a push
     * are not covered.
     */
    @Test
    fun reportsARefusedPushSubscriptionAndLeavesNothingBehind() =
        live { server ->
            val session = OtherClient(server, server.user).connection
            assumeTrue("${server.name} has no push subscriptions", supportsPush(session))
            val mail = LiveMail.signedIn(server)
            val device = unique("device")
            val push = mail.services.pushSubscriptions(InMemoryStringMapStore(), { device }, MailPush.Changes)

            push.setEndpoint(mail.loginId, PushEndpoint("https://127.0.0.1:9/push", pushKeys()))
            push.sync()
            assertEquals(PushStatus.Refused, push.status()[mail.loginId])
            assertEquals(0, subscriptions(server, device))

            push.forget(mail.loginId)
            assertEquals(null, push.status()[mail.loginId])
        }

    private suspend fun supportsPush(connection: JmapConnection): Boolean =
        try {
            connection.call(PushSubscriptionGetMethod())
            true
        } catch (expected: JmapException.MethodError) {
            false
        }

    private suspend fun subscriptions(
        server: LiveServer,
        device: String,
    ): Int =
        OtherClient(server, server.user)
            .connection
            .call(PushSubscriptionGetMethod())
            .list
            .count { it.deviceClientId == device }

    private fun pushKeys(): PushKeys {
        val generator = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        val point = (generator.generateKeyPair().public as ECPublicKey).w
        val encoded = byteArrayOf(4) + point.affineX.fixed() + point.affineY.fixed()
        val auth = ByteArray(16).also(SecureRandom()::nextBytes)
        val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        return PushKeys(base64.encode(encoded), base64.encode(auth))
    }

    /** The coordinate in the 32 bytes an uncompressed P-256 point uses. */
    private fun java.math.BigInteger.fixed(): ByteArray {
        val bytes = toByteArray().takeLast(32)
        return ByteArray(32 - bytes.size) + bytes.toByteArray()
    }
}
