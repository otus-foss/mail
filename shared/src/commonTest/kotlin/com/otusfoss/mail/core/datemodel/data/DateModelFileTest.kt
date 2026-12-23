package com.otusfoss.mail.core.datemodel.data

import com.otusfoss.mail.core.datemodel.TINY_MODEL
import com.otusfoss.mail.core.datemodel.modelFile
import com.otusfoss.mail.core.datemodel.tinyModel
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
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
                    "short" to { respond(TINY_MODEL.copyOf(500)) },
                    "nothing" to { respond(ByteReadChannel.Empty) },
                    "not there" to { respond("Not found", HttpStatusCode.NotFound) },
                    "an error page as long as the model" to
                        { respond(ByteArray(TINY_MODEL.size), HttpStatusCode.InternalServerError) },
                )

            answers.forEach { (name, answer) ->
                assertFailsWith<IllegalStateException>(name) { modelFile(folder, answer = answer).download {} }
                assertEquals(emptyList(), folder.entries(), name)
            }
        }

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
