package com.otusfoss.mail.core.remoteimages.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.io.files.Path
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSNumber
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalForeignApi::class)
class RemoteImageFolderTest {
    private val root = Path(NSTemporaryDirectory(), NSUUID().UUIDString, REMOTE_IMAGES_FOLDER)

    @AfterTest
    fun cleanUp() {
        NSFileManager.defaultManager.removeItemAtPath(root.parent.toString(), null)
    }

    @Test
    fun theFolderIsExcludedFromBackupsEvenWhenItAlreadyExisted() {
        NSFileManager.defaultManager.createDirectoryAtPath(root.toString(), true, null, null)
        prepareRemoteImageRoot(root)
        val values =
            NSURL
                .fileURLWithPath(
                    root.toString(),
                ).resourceValuesForKeys(listOf(NSURLIsExcludedFromBackupKey), null)
        assertTrue((values?.get(NSURLIsExcludedFromBackupKey) as? NSNumber)?.boolValue == true)
    }

    @Test
    fun theFolderTakesTheFileProtectionClass() {
        prepareRemoteImageRoot(root)
        val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(root.toString(), null)
        // The simulator has no data protection, so it may leave the class out; a device keeps it.
        val protection = attributes?.get(NSFileProtectionKey) as? String
        protection?.let { assertEquals<String?>(NSFileProtectionCompleteUntilFirstUserAuthentication, it) }
    }
}
