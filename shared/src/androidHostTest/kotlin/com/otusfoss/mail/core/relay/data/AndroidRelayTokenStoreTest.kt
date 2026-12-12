package com.otusfoss.mail.core.relay.data

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import com.otusfoss.mail.core.relay.domain.RelayToken
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The relay token through the device's preferences, with an AES key standing in for the Keystore's. */
@RunWith(RobolectricTestRunner::class)
class AndroidRelayTokenStoreTest {
    private val preferences =
        RuntimeEnvironment.getApplication().getSharedPreferences("relay_token_test", Context.MODE_PRIVATE)
    private val keys = FakeKeys()
    private val origin = "https://relay.example.org"
    private val token = RelayToken("s3cret-token", origin)

    private fun store(keys: TokenKeys = this.keys) = AndroidRelayTokenStore(preferences, KeystoreTokenCipher(keys))

    @Test
    fun aSavedTokenSurvivesReopeningTheStore() {
        assertNull(store().read(origin))
        assertTrue(store().write(token))
        assertEquals(token, store().read(origin))
        assertTrue(store().write(RelayToken("next", origin)))
        assertEquals(RelayToken("next", origin), store().read(origin))
    }

    @Test
    fun aTokenOpensOnlyForTheRelayItWasSavedFor() {
        store().write(token)
        listOf("https://other.example.net", "https://relay.example.org:8443", "").forEach {
            assertNull(store().read(it), it)
        }
        // Saving another relay's token replaces the first.
        store().write(RelayToken("other", "https://other.example.net"))
        assertNull(store().read(origin))
        assertEquals("other", store().read("https://other.example.net")?.value)
    }

    @Test
    fun thePreferencesHoldOnlySealedText() {
        store().write(token)
        val saved = preferences.all.values.map { it.toString() }
        assertEquals(1, saved.size)
        assertFalse(saved.any { "s3cret" in it })
    }

    @Test
    fun theSameTokenSealsDifferentlyEachTime() {
        store().write(token)
        val first = preferences.all.values.single()
        store().write(token)
        assertNotEquals(first, preferences.all.values.single())
    }

    @Test
    fun clearingForgetsTheToken() {
        store().write(token)
        assertTrue(store().clear())
        assertNull(store().read(origin))
        assertTrue(preferences.all.isEmpty())
    }

    @Test
    fun aTokenSealedByALostKeyReadsAsMissing() {
        store().write(token)
        assertNull(store(FakeKeys()).read(origin))
    }

    @Test
    fun aDamagedValueReadsAsMissing() {
        listOf("", "plain", "not base64:!!", "AAAA:AAAA").forEach { damaged ->
            preferences.edit().putString("token", damaged).commit()
            assertNull(store().read(origin), damaged)
        }
    }

    @Test
    fun aKeystoreThatRefusesSavesNothingAndKeepsTheEarlierToken() {
        store().write(token)
        val sealed = preferences.all
        val failures =
            listOf(
                KeyStoreException("locked"),
                ProviderException("busy"),
                IllegalStateException("no user"),
                IOException("io"),
            )
        failures.forEach { failure ->
            val refusing = store(FakeKeys(failing = { failure }))
            assertFalse(refusing.write(RelayToken("next", origin)), failure.toString())
            assertNull(refusing.read(origin))
            assertEquals(sealed, preferences.all)
        }
        assertEquals(token, store().read(origin))
    }

    @Test
    fun aKeyLostForGoodIsReplacedOnceWhenSaving() {
        val losses =
            listOf(KeyPermanentlyInvalidatedException("lock screen removed"), UnrecoverableKeyException("gone"))
        losses.forEach { lost ->
            val recovering = FakeKeys(failing = { lost.takeIf { forgotten == 0 } })
            assertTrue(store(recovering).write(token), lost.toString())
            assertEquals(1, recovering.forgotten)
            assertEquals(token, store(recovering).read(origin))
        }
    }

    @Test
    fun aKeyThatStaysLostSavesNothing() {
        val lost = FakeKeys(failing = { InvalidKeyException("still gone") })
        assertFalse(store(lost).write(token))
        assertEquals(1, lost.forgotten)
        assertTrue(preferences.all.isEmpty())
    }
}

/** An AES key standing in for the Keystore's. [failing] names what the Keystore throws now, or null to answer. */
private class FakeKeys(
    private val failing: FakeKeys.() -> Exception? = { null },
) : TokenKeys {
    private var key = aesKey()
    var forgotten = 0
        private set

    override fun key(): SecretKey {
        failing()?.let { throw it }
        return key
    }

    override fun forget() {
        forgotten++
        key = aesKey()
    }

    private fun aesKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
}
