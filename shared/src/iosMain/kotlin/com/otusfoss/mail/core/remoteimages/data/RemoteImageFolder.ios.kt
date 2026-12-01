package com.otusfoss.mail.core.remoteimages.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.io.IOException
import kotlinx.io.files.Path
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey

/**
 * Creates [root] when it is missing and, every time, gives the folder the protection class that
 * files made inside take, readable only after the first unlock, and marks it excluded from backups.
 */
@OptIn(ExperimentalForeignApi::class)
internal actual fun prepareRemoteImageRoot(root: Path) {
    val manager = NSFileManager.defaultManager
    val path = root.toString()
    val protection = mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)
    val ready =
        (manager.fileExistsAtPath(path) || manager.createDirectoryAtPath(path, true, protection, null)) &&
            manager.setAttributes(protection, path, null) &&
            NSURL.fileURLWithPath(path).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
    if (!ready) throw IOException("Cannot prepare $root")
}
