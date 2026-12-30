package com.otusfoss.mail.core.files

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import platform.Foundation.NSURL
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIPresentationController
import platform.UIKit.UIViewController
import platform.UIKit.presentationController
import platform.darwin.NSObject
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

/**
 * One system picker that exports a copy of the file at [path], and its answer, given once however the
 * picker goes away. Used on the main thread only.
 */
internal class ExportPicker(
    path: String,
) : NSObject(),
    UIDocumentPickerDelegateProtocol,
    UIAdaptivePresentationControllerDelegateProtocol {
    private val picker =
        UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(path)), asCopy = true)
    private var waiting: CancellableContinuation<SaveOutcome>? = null

    /** Whether it is on screen and not on its way out. */
    val isShown: Boolean get() = picker.presentingViewController != null && !picker.isBeingDismissed()

    /** Shows the picker over [presenter] and waits for the user, then for the picker to leave. */
    suspend fun show(presenter: UIViewController): SaveOutcome {
        val outcome =
            suspendCancellableCoroutine { continuation ->
                waiting = continuation
                picker.delegate = this
                picker.presentationController?.delegate = this
                presenter.presentViewController(picker, animated = true, completion = null)
                if (picker.presentingViewController == null) answer(SaveOutcome.Failed)
            }
        // "Save all" asks for the next file at once, and UIKit presents nothing while this one leaves.
        withTimeoutOrNull(DISMISS_TIMEOUT) {
            while (picker.presentingViewController != null) delay(DISMISS_POLL)
        }
        return outcome
    }

    fun answer(outcome: SaveOutcome) {
        waiting?.takeIf { it.isActive }?.resume(outcome)
        waiting = null
    }

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) = answer(SaveOutcome.ChosenPlace)

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = answer(SaveOutcome.Canceled)

    /** A swipe down, which does not always reach [documentPickerWasCancelled]. */
    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) =
        answer(SaveOutcome.Canceled)
}

private val DISMISS_POLL = 50.milliseconds
private val DISMISS_TIMEOUT = 2000.milliseconds
