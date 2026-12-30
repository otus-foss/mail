package com.otusfoss.mail.core.datemodel.presentation

import com.otusfoss.mail.core.datemodel.TINY_MODEL
import com.otusfoss.mail.core.datemodel.modelFile
import com.otusfoss.mail.core.datemodel.tinyModel
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.DownloadFolderException
import com.otusfoss.mail.core.files.GrowingFile
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.write
import com.otusfoss.mail.core.remoteimages.data.TestNetwork
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class DateModelKeeperTest {
    private val stored = InMemoryDownloadFolder()
    private val network = TestNetwork()
    private var requests = 0
    private var answer: MockRequestHandler = { respond(TINY_MODEL) }

    /** The keeper of one run of the app. */
    private fun TestScope.started(folder: DownloadFolder = stored): DateModelKeeper {
        val file =
            modelFile(folder) { request ->
                requests++
                answer(request)
            }
        return DateModelKeeper(file, network, backgroundScope)
    }

    /** Waits until this keeper stands at [status], which the download's own threads bring about. */
    private suspend fun DateModelKeeper.reaches(status: DateModelStatus) = waitUntil { this.status == status }

    private suspend fun waitUntil(isSo: () -> Boolean) =
        withContext(Dispatchers.Default) {
            withTimeout(5.seconds) { while (!isSo()) delay(5) }
        }

    @Test
    fun turningItOnBringsTheModelAndTurningItOffDeletesIt() =
        runTest {
            val keeper = started()
            assertNull(keeper.judge())

            keeper.follow(wanted = true, asked = true)
            keeper.reaches(DateModelStatus.Ready)
            assertEquals(1, keeper.version)
            assertNotNull(keeper.judge())

            keeper.follow(wanted = false, asked = true)
            keeper.reaches(DateModelStatus.Off)
            assertNull(keeper.version)
            assertNull(keeper.judge())
            assertEquals(emptyList(), stored.entries())
        }

    @Test
    fun theNextStartFindsTheModelWithoutTheNetwork() =
        runTest {
            started().run {
                follow(wanted = true, asked = true)
                reaches(DateModelStatus.Ready)
            }

            val next = started()
            next.follow(wanted = true, asked = false)
            next.reaches(DateModelStatus.Ready)

            assertEquals(1, requests)
        }

    @Test
    fun onlyTheUsersOwnTapDownloadsOnAMeteredNetwork() =
        runTest {
            network.metered = true
            val left = started()

            left.follow(wanted = true, asked = false)
            left.reaches(DateModelStatus.Unfinished)
            assertEquals(0, requests)
            network.metered = false
            left.retry()
            left.reaches(DateModelStatus.Ready)

            network.metered = true
            left.follow(wanted = false, asked = true)
            left.reaches(DateModelStatus.Off)
            left.follow(wanted = true, asked = true)
            left.reaches(DateModelStatus.Ready)
            assertEquals(2, requests)
        }

    @Test
    fun aDownloadTheNetworkCutGoesOnWhenTheUserComesBack() =
        runTest {
            val keeper = started()
            answer = { throw IOException("No route to host") }
            keeper.follow(wanted = true, asked = true)
            keeper.reaches(DateModelStatus.Unfinished)

            answer = { respond(TINY_MODEL) }
            keeper.retry()

            keeper.reaches(DateModelStatus.Ready)
        }

    @Test
    fun aServerWithoutTheRightFileIsAskedAgainOnlyByTheNextStartOrTheUser() =
        runTest {
            val keeper = started()
            answer = { respond("Not found", HttpStatusCode.NotFound) }
            keeper.follow(wanted = true, asked = true)
            keeper.reaches(DateModelStatus.Unfinished)

            keeper.retry()
            assertEquals(1, requests)
            started().run {
                follow(wanted = true, asked = false)
                reaches(DateModelStatus.Unfinished)
            }
            assertEquals(2, requests)
        }

    @Test
    fun turningItOffDuringTheDownloadLeavesNothing() =
        runTest {
            val asked = CompletableDeferred<Unit>()
            answer = {
                asked.complete(Unit)
                CompletableDeferred<Nothing>().await()
            }
            val keeper = started()
            keeper.follow(wanted = true, asked = true)
            asked.await()
            assertEquals(DateModelStatus.Downloading(0), keeper.status)

            keeper.follow(wanted = false, asked = true)

            keeper.reaches(DateModelStatus.Off)
            assertEquals(emptyList(), stored.entries())
        }

    @Test
    fun theModelLeavesTheMemoryAMinuteAfterItsLastUse() =
        runTest {
            val keeper = started()
            keeper.follow(wanted = true, asked = true)
            keeper.reaches(DateModelStatus.Ready)

            val first = keeper.judge()
            assertNotNull(first)
            assertSame(first, keeper.judge())
            runCurrent()
            advanceTimeBy(2.minutes)

            assertNotSame(first, keeper.judge())
        }

    @Test
    fun turningItOffAndOnAgainInOneGoEndsWithTheModel() =
        runTest {
            val keeper = started()
            keeper.follow(wanted = true, asked = true)
            keeper.reaches(DateModelStatus.Ready)

            keeper.follow(wanted = false, asked = true)
            keeper.follow(wanted = true, asked = true)
            runCurrent()
            keeper.reaches(DateModelStatus.Ready)

            assertNotNull(keeper.judge())
            assertEquals(1, stored.entries().size)
        }

    @Test
    fun aDamagedFileIsDeletedAndDownloadedAgain() =
        runTest {
            stored.write(StoredKey("models", tinyModel().sha256), "date-model.bin") { append -> append(ByteArray(9)) }
            val keeper = started()
            keeper.follow(wanted = true, asked = false)
            keeper.reaches(DateModelStatus.Ready)

            assertNull(keeper.judge())
            keeper.reaches(DateModelStatus.Unfinished)
            assertEquals(emptyList(), stored.entries())
            keeper.retry()

            keeper.reaches(DateModelStatus.Ready)
            assertNotNull(keeper.judge())
        }

    @Test
    fun turningItOffWhileADamagedFileIsReadStaysOff() =
        runTest {
            stored.write(StoredKey("models", tinyModel().sha256), "date-model.bin") { append -> append(ByteArray(9)) }
            val reading = CompletableDeferred<Unit>()
            val goOn = CompletableDeferred<Unit>()
            val slow =
                object : DownloadFolder by stored {
                    override suspend fun read(key: StoredKey): ByteArray? {
                        reading.complete(Unit)
                        goOn.await()
                        return stored.read(key)
                    }
                }
            val keeper = started(slow)
            keeper.follow(wanted = true, asked = false)
            keeper.reaches(DateModelStatus.Ready)
            val judge = backgroundScope.async { keeper.judge() }
            reading.await()

            keeper.follow(wanted = false, asked = true)
            runCurrent()
            goOn.complete(Unit)
            assertNull(judge.await())
            runCurrent()
            keeper.retry()

            keeper.reaches(DateModelStatus.Off)
            assertEquals(0, requests)
        }

    @Test
    fun aFullDiskIsNotTriedAgainEachTimeTheAppComesOnScreen() =
        runTest {
            val full =
                object : DownloadFolder by stored {
                    override suspend fun resume(
                        key: StoredKey,
                        name: String,
                        fill: suspend (GrowingFile) -> Unit,
                    ) = throw DownloadFolderException("The disk is full")
                }
            val keeper = started(full)
            keeper.follow(wanted = true, asked = true)
            keeper.reaches(DateModelStatus.Unfinished)

            keeper.retry()
            // As a turned screen does.
            keeper.follow(wanted = true, asked = false)
            runCurrent()

            assertEquals(DateModelStatus.Unfinished, keeper.status)
            assertEquals(1, requests)
            keeper.follow(wanted = true, asked = true)
            waitUntil { requests == 2 }
        }

    @Test
    fun aFolderThatFailsEndsNothing() =
        runTest {
            val broken =
                object : DownloadFolder by stored {
                    override suspend fun find(key: StoredKey) = fail()

                    override suspend fun deleteGroup(group: String) = fail()

                    private fun fail(): Nothing = throw DownloadFolderException("The disk is full")
                }
            val keeper = started(broken)

            keeper.follow(wanted = true, asked = true)
            keeper.reaches(DateModelStatus.Unfinished)
            keeper.follow(wanted = false, asked = true)
            keeper.reaches(DateModelStatus.Off)
        }
}
