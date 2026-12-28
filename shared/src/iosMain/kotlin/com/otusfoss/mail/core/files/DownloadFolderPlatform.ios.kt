package com.otusfoss.mail.core.files

import com.otusfoss.core.storage.preparePrivateFolder
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSNumber
import platform.Foundation.timeIntervalSince1970

internal actual fun prepareDownloadRoot(root: Path) = preparePrivateFolder(root.toString())

@OptIn(ExperimentalForeignApi::class)
internal actual fun modifiedAtMillis(file: Path): Long {
    val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(file.toString(), null)
    val modified = attributes?.get(NSFileModificationDate) as? NSDate
    return ((modified?.timeIntervalSince1970 ?: 0.0) * MILLIS_PER_SECOND).toLong()
}

/** A volume that does not say is taken as having room, so downloads still work. */
@OptIn(ExperimentalForeignApi::class)
internal actual fun usableBytes(folder: Path): Long {
    val attributes = NSFileManager.defaultManager.attributesOfFileSystemForPath(folder.toString(), null)
    return (attributes?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: Long.MAX_VALUE
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun markUsed(file: Path) {
    NSFileManager.defaultManager.setAttributes(
        mapOf<Any?, Any?>(NSFileModificationDate to NSDate()),
        file.toString(),
        null,
    )
}

internal actual fun moveFile(
    source: Path,
    destination: Path,
) = SystemFileSystem.atomicMove(source, destination)

internal actual suspend fun <T> reportingDiskFailures(
    failure: (Exception) -> Exception,
    block: suspend () -> T,
): T =
    try {
        block()
    } catch (error: IOException) {
        throw failure(error)
    }

private const val MILLIS_PER_SECOND = 1000.0
