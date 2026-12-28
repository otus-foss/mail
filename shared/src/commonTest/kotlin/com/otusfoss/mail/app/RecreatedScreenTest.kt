package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.JmapAccountDraft
import com.otusfoss.core.accounts.presentation.ConnectStatus
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.core.settings.domain.MailTemplate
import com.otusfoss.mail.core.settings.domain.TemplateStore
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** A rotated screen gets new states while the saves, sign-ins, and removals of the old one still run. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecreatedScreenTest {
    private val signatureSent = CompletableDeferred<Unit>()
    private val forgetting = CompletableDeferred<Unit>()
    private val forgotten = CompletableDeferred<Unit>()
    private val templates = InMemoryStringMapStore()
    private val logins = adaLogins()
    private val cache =
        object : MailCache by InMemoryMailCache() {
            override suspend fun forget(loginId: String) {
                forgetting.complete(Unit)
                forgotten.await()
            }
        }
    private val services =
        MailServices(
            logins,
            stores = MailDeviceStores(cache = cache, templates = DeviceStore(templates, TemplateStore)),
            main = Dispatchers.Unconfined,
            createClient = {
                JmapClient(
                    stalwartLike(SUBMISSION_SESSION) { body ->
                        if ("Identity/set" in body) signatureSent.complete(Unit)
                        awaitCancellation()
                    },
                )
            },
        )

    @BeforeTest
    fun setMain() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun resetMain() {
        services.work.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun aSignatureSavedAsTheScreenGoesStillReachesTheServer() =
        runTest {
            val gone = screenScope()
            val identity = SendIdentity("1", MailSender("Ada", "ada@example.org", "ada"))

            screen(gone).compose.signatures.save(identity, Signature(text = "Kind regards"))
            gone.cancel()

            withContext(Dispatchers.Default) { withTimeout(10.seconds) { signatureSent.await() } }
        }

    @Test
    fun anUndoLeftOnTheOldScreenKeepsWhatTheNewOneSaves() =
        runTest {
            val old = screen(screenScope())
            old.templates.save(template("a", "Welcome"))
            old.templates.save(template("b", "Invoice"))
            val undo = requireNotNull(old.templates.delete("a"))
            val recreated = screen(screenScope())

            undo()
            recreated.templates.save(template("b", "Invoice, revised"))

            assertEquals(
                listOf("Welcome", "Invoice, revised"),
                TemplateStore.TEMPLATES.of(templates.read())?.map { it.name },
            )
        }

    @Test
    fun aConfirmedRemovalFinishesThoughItsScreenGoes() =
        runTest {
            val gone = screenScope()
            screen(gone).accounts.remove("ada")
            forgetting.await()
            val next = screen(screenScope())

            gone.cancel()
            forgotten.complete(Unit)

            await { logins.logins().isEmpty() && next.accounts.accounts.isEmpty() }
        }

    @Test
    fun aSignInStartedBeforeARotationStillRunsAfterIt() =
        runTest {
            val gone = screenScope()
            screen(gone).accounts.connect(
                JmapAccountDraft("https://mail.example.org/.well-known/jmap", "ada@example.org", "secret"),
            )
            gone.cancel()

            assertEquals(ConnectStatus.Connecting, screen(screenScope()).accounts.status)
        }

    private suspend fun await(state: () -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(10.seconds) { while (!state()) delay(10) } }

    private fun template(
        id: String,
        name: String,
    ) = MailTemplate(id, name, "", "Hello")

    private fun screenScope() = CoroutineScope(Job() + Dispatchers.Unconfined)

    private fun screen(scope: CoroutineScope) =
        MailStates(services, SharedSettings(), scope, MailBehaviorState(), { MailScopeChoice.All }, {}) {
            error("no dates")
        }
}
