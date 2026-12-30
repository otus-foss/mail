package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.messages.domain.EmailChangeStore
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Marks and moves of a removed account, which must not reach the account if it is added again. */
class RemovedAccountChangesTest {
    @Test
    fun aChangeQueuedWhileTheAccountIsRemovedGoesWithIt() =
        runTest {
            val saved = InMemoryLoginStore().apply { save(ADA_LOGIN, "secret") }
            val changes = InMemoryStringMapStore()
            val store =
                object : LoginStore by saved {
                    override fun remove(id: String) {
                        // A mark made offline after the removal began, before the login is deleted.
                        changes.write(mapOf(id to """{"m1": {"keywords/${'$'}seen": true}}"""))
                        saved.remove(id)
                    }
                }
            val waiting = WaitingStores(changes = DeviceStore(changes, EmailChangeStore))
            val services = MailServices(store, stores = MailDeviceStores(waiting = waiting))
            services.accounts.remove(ADA_LOGIN.id)
            assertEquals(emptyMap(), changes.saved)
        }

    @Test
    fun aRemovalEndsARefreshThatHangsAndStillSendsTheMarkThatWaitedForIt() =
        runTest {
            val server = FakeMailServer(INBOX, EMAIL)
            var hanging = false
            val scheduler = StandardTestDispatcher(testScheduler)
            val api: suspend (String) -> String = {
                if (hanging && "Email/set" !in it) awaitCancellation() else server.answer(it)
            }
            val services =
                MailServices(
                    adaLogins(),
                    io = scheduler,
                    createClient = { JmapClient(stalwartLike(STALWART_SESSION, emptyMap(), api, scheduler)) },
                )
            val message =
                services.mail
                    .messages(MailScope.Inbox, MailQuery())
                    .messages
                    .single()
            hanging = true
            val refresh = launch { services.mail.messages(MailScope.Inbox, MailQuery()) }
            testScheduler.runCurrent()
            val mark = launch { services.writer.mark(listOf(message), MessageFlag.Read, on = true) }
            testScheduler.runCurrent()

            services.accounts.remove(ADA_LOGIN.id)

            assertEquals(1, server.calls("Email/set").size, "The mark goes out before the login does")
            assertTrue(refresh.isCancelled)
            mark.join()
        }

    private companion object {
        const val INBOX = """{"id": "a", "name": "Inbox", "role": "inbox"}"""
        const val EMAIL = """{"id": "m1", "threadId": "t-m1", "subject": "Hi", "mailboxIds": {"a": true},
            "keywords": {}, "receivedAt": "2026-10-18T10:00:00Z"}"""
    }
}
