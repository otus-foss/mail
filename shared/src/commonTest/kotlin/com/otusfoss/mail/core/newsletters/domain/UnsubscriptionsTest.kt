package com.otusfoss.mail.core.newsletters.domain

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.storage.DeviceStore
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class UnsubscriptionsTest {
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private val clock =
        object : Clock {
            override fun now() = now
        }
    private val saved = InMemoryStringMapStore()
    private val key = SubscriptionKey.of("ada", null, "news@shop.example.org")

    private fun unsubscriptions() = Unsubscriptions(DeviceStore(saved, UnsubscribedStore), clock)

    @Test
    fun aConfirmedUnsubscribeSurvivesARestart() {
        unsubscriptions().confirmed(key)
        assertTrue(unsubscriptions().left.value.covers(key, now - 1.days))
    }

    @Test
    fun aRequestThatNeverWentOutIsForgottenAtARestart() {
        val first = unsubscriptions()
        first.requesting(key)
        assertTrue(first.left.value.covers(key, now))
        assertFalse(unsubscriptions().left.value.covers(key, now))
        first.cancelled(key)
        assertFalse(first.left.value.covers(key, now))
    }

    @Test
    fun mailAfterTheGracePeriodMeansSubscribedAgain() {
        val kept = unsubscriptions().apply { confirmed(key) }
        assertTrue(kept.left.value.covers(key, now + UNSUBSCRIBE_GRACE))
        assertFalse(kept.left.value.covers(key, now + UNSUBSCRIBE_GRACE + 1.days))
    }

    @Test
    fun anotherAccountsSameNewsletterStaysSubscribed() {
        val kept = unsubscriptions().apply { confirmed(key) }
        assertFalse(kept.left.value.covers(key.copy(accountId = "bob"), now))
    }
}
