package com.otusfoss.mail.core.files

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.UIKit.UIActivityTypeAssignToContact
import platform.UIKit.UIActivityTypeSaveToCameraRoll
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

/**
 * Hands a file to the system: the share sheet to open it in another app, and the export picker to
 * save a copy where the user chooses. The stored file itself stays in the app.
 */
class IosSavedFiles : SavedFiles {
    /** The export picker that has not answered yet. UIKit holds its delegate only weakly. */
    private var picking: ExportPicker? = null

    /** [bytes] go through a protected temporary file, since the picker exports files. */
    @OptIn(ExperimentalForeignApi::class)
    override suspend fun save(
        name: String,
        type: String,
        bytes: ByteArray,
    ): Boolean {
        val folder = Path(NSTemporaryDirectory(), NSUUID().UUIDString)
        val copy = Path(folder, safeFileName(name))
        return try {
            withContext(Dispatchers.IO) {
                prepareDownloadRoot(folder)
                SystemFileSystem.sink(copy).buffered().use { it.write(bytes) }
            }
            export(copy.toString()) == SaveOutcome.ChosenPlace
        } catch (_: IOException) {
            false
        } finally {
            NSFileManager.defaultManager.removeItemAtPath(folder.toString(), null)
        }
    }

    override suspend fun save(file: StoredFile): SaveOutcome = export(file.path)

    /** iOS has no default app per file type, so the share sheet lists the apps that take the file. */
    @OptIn(ExperimentalForeignApi::class)
    override suspend fun open(file: StoredFile): Boolean =
        withContext(Dispatchers.Main) {
            val presenter = topViewController() ?: return@withContext false
            // A second tap finds the first one's sheet still up.
            if (presenter is UIActivityViewController) return@withContext true
            val sheet = UIActivityViewController(listOf(NSURL.fileURLWithPath(file.path)), null)
            // Both need privacy texts in Info.plist, and iOS stops an app that lacks them.
            sheet.excludedActivityTypes = listOf(UIActivityTypeSaveToCameraRoll, UIActivityTypeAssignToContact)
            // An iPad shows the sheet as a popover, which crashes without a place to point from.
            sheet.popoverPresentationController?.let { popover ->
                popover.sourceView = presenter.view
                popover.sourceRect =
                    presenter.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
                popover.permittedArrowDirections = 0u
            }
            presenter.presentViewController(sheet, animated = true, completion = null)
            sheet.presentingViewController != null
        }

    /** One picker at a time: a second save while it is up is canceled rather than left waiting. */
    private suspend fun export(path: String): SaveOutcome =
        withContext(Dispatchers.Main) {
            picking?.let { previous ->
                if (previous.isShown) return@withContext SaveOutcome.Canceled
                // It may have gone without telling its delegate, and then its caller still waits.
                previous.answer(SaveOutcome.Canceled)
            }
            val presenter = topViewController() ?: return@withContext SaveOutcome.Failed
            val picker = ExportPicker(path)
            picking = picker
            picker.show(presenter)
        }
}

/** The controller on top of the key window, which is the one that can present. */
private fun topViewController(): UIViewController? =
    UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .flatMap { it.windows.filterIsInstance<UIWindow>() }
        .firstOrNull { it.isKeyWindow() }
        ?.rootViewController
        ?.let { root ->
            generateSequence(root) { top -> top.presentedViewController?.takeUnless { it.isBeingDismissed() } }.last()
        }
