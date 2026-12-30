package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.avatar.AvatarCacheConfig
import com.otusfoss.core.avatar.AvatarCacheKey
import com.otusfoss.core.avatar.AvatarImageLoader
import com.otusfoss.core.avatar.AvatarRequest
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.JmapContactAvatarSource
import com.otusfoss.core.avatar.StoredAvatar
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.testing.ADA_LOGIN
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.io.encoding.Base64
import kotlin.time.Duration

/** A device with Mail on a virtual clock. With [searchesAll] it looks up every sender on the server. */
internal class AvatarDevice(
    test: TestScope,
    val server: FakeCardSearch,
    logins: List<JmapLogin> = listOf(ADA_LOGIN),
    private val searchesAll: Boolean = false,
) {
    private val dispatcher: CoroutineDispatcher = StandardTestDispatcher(test.testScheduler)
    private val store = InMemoryLoginStore().apply { logins.forEach { save(it, "secret") } }
    private val cache = InMemoryMailCache()
    private val files = MemoryAvatars()
    private var now = 1_800_000_000_000L
    private lateinit var connections: JmapConnections
    private lateinit var service: AvatarService
    lateinit var contacts: SyncedContactAvatars
        private set

    init {
        openAgain(Duration.ZERO)
    }

    /** A new process on what the device kept. */
    fun openAgain(after: Duration) {
        pass(after)
        connections = server.connections(store, dispatcher)
        val search = JmapContactAvatarSource(connections, AvatarImageLoader { null })
        contacts = SyncedContactAvatars(connections, cache, search, { now }, EmptyCoroutineContext)
        service =
            AvatarService(
                if (searchesAll) search else contacts,
                cacheConfig = AvatarCacheConfig(store = files, nowMillis = { now }),
            )
    }

    fun pass(time: Duration) {
        now += time.inWholeMilliseconds
    }

    suspend fun syncContacts() = JmapContactRepository(connections, cache).load()

    suspend fun photo(email: String) = photos(listOf(email)).single()

    /** The photo of each sender, all looked up at once as for a list. */
    suspend fun photos(
        emails: List<String>,
        login: String = ADA_LOGIN.id,
    ): List<String?> =
        coroutineScope {
            emails
                .map {
                    async {
                        service
                            .resolve(AvatarRequest(login, it))
                            .image
                            ?.bytes
                            ?.let(Base64::encode)
                    }
                }.awaitAll()
        }

    suspend fun requestsFor(work: suspend AvatarDevice.() -> Unit): Int {
        val before = server.requests.size
        work()
        return server.requests.size - before
    }
}

private class MemoryAvatars : AvatarStore {
    private val kept = mutableMapOf<AvatarCacheKey, StoredAvatar>()

    override suspend fun read(key: AvatarCacheKey) = kept[key]

    override suspend fun write(
        key: AvatarCacheKey,
        entry: StoredAvatar,
    ) {
        kept[key] = entry
    }

    override suspend fun clear() = kept.clear()

    override suspend fun removeAccount(account: String) {
        kept.keys.removeAll { it.account == account }
    }
}
