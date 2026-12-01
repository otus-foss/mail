package com.otusfoss.mail.core.relay.data

import android.content.Context
import com.otusfoss.mail.core.relay.domain.RelayToken
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.security.KeyStoreException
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
    private val key = aesKey()
    private val token = RelayToken("s3cret-token")

    private fun store(loadKey: () -> SecretKey = { key }) =
        AndroidRelayTokenStore(preferences, KeystoreTokenCipher("test", loadKey))

    @Test
    fun aSavedTokenSurvivesReopeningTheStore() {
        assertNull(store().read())
        assertTrue(store().write(token))
        assertEquals(token, store().read())
        assertTrue(store().write(RelayToken("next")))
        assertEquals(RelayToken("next"), store().read())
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
        store().clear()
        assertNull(store().read())
        assertTrue(preferences.all.isEmpty())
    }

    @Test
    fun aTokenSealedByALostKeyReadsAsMissing() {
        store().write(token)
        assertNull(store { aesKey() }.read())
    }

    @Test
    fun aDamagedValueReadsAsMissing() {
        listOf("", "plain", "not base64:!!", "AAAA:AAAA").forEach { damaged ->
            preferences.edit().putString("token", damaged).commit()
            assertNull(store().read(), damaged)
        }
    }

    @Test
    fun aKeystoreThatRefusesSavesNothingAndKeepsTheEarlierToken() {
        store().write(token)
        val sealed = preferences.all
        val refusing = store { throw KeyStoreException("locked") }
        assertFalse(refusing.write(RelayToken("next")))
        assertNull(refusing.read())
        assertEquals(sealed, preferences.all)
        assertEquals(token, store().read())
    }

    private fun aesKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
}
