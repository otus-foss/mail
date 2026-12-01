package com.otusfoss.mail.core.remoteimages.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.io.IOException
import kotlinx.io.files.Path
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSFileType
import platform.Foundation.NSFileTypeDirectory
import platform.Foundation.NSNumber
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalForeignApi::class)
class RemoteImageFolderTest {
    private val parent = Path(NSTemporaryDirectory(), NSUUID().UUIDString)
    private val root = Path(parent, REMOTE_IMAGES_FOLDER)
    private val manager = NSFileManager.defaultManager

    @AfterTest
    fun cleanUp() {
        manager.removeItemAtPath(parent.toString(), null)
    }

    @Test
    fun aNewFolderIsAProtectedFolderOutOfBackups() {
        prepareRemoteImageRoot(root)
        assertPrepared()
    }

    @Test
    fun aFolderThatAlreadyExistedIsMarkedToo() {
        manager.createDirectoryAtPath(root.toString(), true, null, null)
        prepareRemoteImageRoot(root)
        assertPrepared()
    }

    @Test
    fun aFileWhereTheFolderBelongsFails() {
        manager.createDirectoryAtPath(parent.toString(), true, null, null)
        manager.createFileAtPath(root.toString(), null, null)
        assertFailsWith<IOException> { prepareRemoteImageRoot(root) }
    }

    private fun assertPrepared() {
        val attributes = manager.attributesOfItemAtPath(root.toString(), null)
        assertEquals<Any?>(NSFileTypeDirectory, attributes?.get(NSFileType))
        val url = NSURL.fileURLWithPath(root.toString())
        val values = url.resourceValuesForKeys(listOf(NSURLIsExcludedFromBackupKey), null)
        assertTrue((values?.get(NSURLIsExcludedFromBackupKey) as? NSNumber)?.boolValue == true)
        // The simulator has no data protection and may leave the class out; a device keeps it.
        val protection = attributes?.get(NSFileProtectionKey)
        if (protection != null) assertEquals<Any?>(NSFileProtectionCompleteUntilFirstUserAuthentication, protection)
    }
}
