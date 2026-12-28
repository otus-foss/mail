package com.otusfoss.mail.core.datemodel.data

import com.otusfoss.mail.core.datemodel.TINY_MODEL
import com.otusfoss.mail.core.datemodel.modelFile
import com.otusfoss.mail.core.datemodel.tinyModel
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.write
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DateModelFileTest {
    private val folder = InMemoryDownloadFolder()

    @Test
    fun theDownloadedModelStaysUntilItIsDeleted() =
        runTest {
            val told = mutableListOf<Int>()
            val file = modelFile(folder)
            assertFalse(file.isHere())

            file.download { told += it }

            assertEquals(100, told.last())
            assertEquals(told.sorted().distinct(), told)
            assertTrue(modelFile(folder).isHere(), "the next start finds it")
            assertEquals(1, file.read()?.version)
            file.delete()
            assertFalse(file.isHere())
            assertNull(file.read())
        }

    @Test
    fun aFileThatIsNotTheOneThisBuildNamesIsNotKept() =
        runTest {
            val changed = TINY_MODEL.copyOf().also { it[it.lastIndex] = 1 }
            val answers =
                mapOf<String, MockRequestHandler>(
                    "changed" to { respond(changed) },
                    "short" to { respond(TINY_MODEL.copyOf(500), headers = lengthOf(500)) },
                    "long" to { respond(TINY_MODEL + 1, headers = lengthOf(TINY_MODEL.size + 1)) },
                    "not there" to { respond("Not found", HttpStatusCode.NotFound) },
                )

            answers.forEach { (name, answer) ->
                assertFailsWith<IllegalStateException>(name) { modelFile(folder, answer = answer).download {} }
                assertEquals(emptyList(), folder.entries(), name)
            }
        }

    @Test
    fun aDownloadThatEndsEarlyOrABusyServerFailsAsTheNetworkDoes() =
        runTest {
            val answers =
                mapOf<String, MockRequestHandler>(
                    "cut" to { respond(TINY_MODEL.copyOf(500), headers = lengthOf(TINY_MODEL.size)) },
                    "nothing" to { respond(ByteReadChannel.Empty) },
                    "down" to { respond("Try again", HttpStatusCode.ServiceUnavailable) },
                    "too many" to { respond("Try again", HttpStatusCode.TooManyRequests) },
                )

            answers.forEach { (name, answer) ->
                assertFailsWith<IOException>(name) { modelFile(folder, answer = answer).download {} }
                assertEquals(emptyList(), folder.entries(), name)
            }
        }

    @Test
    fun aFileThatChangedOnTheDeviceIsNotRead() =
        runTest {
            val changed = TINY_MODEL.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
            folder.write(StoredKey("models", tinyModel().sha256), "date-model.bin") { append -> append(changed) }

            assertFailsWith<IllegalArgumentException> { modelFile(folder).read() }
        }

    private fun lengthOf(bytes: Int) = headersOf(HttpHeaders.ContentLength, "$bytes")

    @Test
    fun aNewModelTakesThePlaceOfTheOneBefore() =
        runTest {
            folder.write(StoredKey("models", "0123"), "date-model.bin") { append -> append(ByteArray(3)) }
            val file = modelFile(folder, tinyModel(version = 2))
            assertFalse(file.isHere(), "the model of an earlier build is another one")

            file.download {}

            assertEquals(listOf(TINY_MODEL.size.toLong()), folder.entries().map { it.bytes })
            assertEquals(2, file.read()?.version)
        }
}
