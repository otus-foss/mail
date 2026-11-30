package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.RelayHttp
import com.otusfoss.mail.core.relay.domain.RelayAuth
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant

internal val testRelay = RelayEndpoint("relay.example", auth = RelayAuth.PrivacyPass)

/** Small numbers, so tests reach the threshold and batch limits quickly. */
internal val testPolicy = TokenPolicy(refillBelow = 3, batchSize = 5)

/** A pool on virtual time: its refills and work run on the test's scheduler. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.testTokens(
    issuer: RelayHttp,
    store: DeviceStore<String, RelayTokenRecord>,
    mirror: suspend (RelayEndpoint) -> Set<String>? = { null },
): PrivacyPassTokens =
    PrivacyPassTokens(
        issuer,
        store,
        backgroundScope,
        mirror,
        clock = testClock(),
        random = Random(1),
        policy = testPolicy,
        dispatcher = StandardTestDispatcher(testScheduler),
    )

/** A clock that follows the test's virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.testClock(): Clock =
    object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(1_800_000_000_000 + testScheduler.currentTime)
    }

/** The tokens saved for [pool], spendable or not. */
internal fun DeviceStore<String, RelayTokenRecord>.tokenCount(pool: String = "relay.example"): Int =
    read()[pool]?.tokenCount ?: 0
