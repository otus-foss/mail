package com.otusfoss.mail.core.files

import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FileDownloadFolderTest {
    private val root = Path(SystemTemporaryDirectory, "downloads-${Random.nextLong()}").toString()
    private val key = StoredKey("login", "file")

    @Test
    fun aWriteStopsBeforeItTakesTheLastOfTheDisk() =
        runTest {
            val folder = FileDownloadFolder(root, reserveBytes = Long.MAX_VALUE)

            assertFailsWith<DownloadFolderException> { folder.write(key, "a.txt") { it(byteArrayOf(1)) } }
            assertNull(folder.find(key))
            folder.deleteGroup(key.group)
        }
}
