package com.otusfoss.mail

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.otusfoss.core.designsystem.shared.pages.components.BottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.PhotoCleaning
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.ComposeOrigin
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.OutgoingDraft
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.ref.WeakReference

/**
 * The Write page with files attached: a photo shown in the message, a file uploaded, and one too
 * large for the server.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class ComposeAttachmentScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val photo = png(PHOTO_WIDTH, PHOTO_HEIGHT)

    /** Why the server refuses each type of file, if it does. */
    private val failures = mutableMapOf("video/quicktime" to UploadFailure.TooLarge)

    private val files =
        listOf(
            PickedFile("Whiteboard.png", "image/png", photo.size.toLong()) { photo },
            PickedFile("Quarterly plan.pdf", PDF, 1_572_864) { ByteArray(0) },
            PickedFile("Site walkthrough.mov", "video/quicktime", 734_003_200) { ByteArray(0) },
        )

    @Test
    fun anImageShowsInTheMessageAndCanBecomeAFile() {
        open(files)
        attach("Whiteboard.png")
        compose.onNodeWithText("1.5 MB").assertExists()
        compose.onNodeWithText("File is too large").assertExists()
        compose.onNodeWithText("Whiteboard.png").assertDoesNotExist()
        compose.onNodeWithContentDescription("Whiteboard.png").performClick()
        compose.onNodeWithText("Full").assertIsSelected()
        compose.screenshot("compose/attachment_inline")

        val handle = compose.onNodeWithContentDescription("Resize image")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(-DRAG_TO_LARGE, 0f))
        }
        // The pill under the handle and the bar's segment both name the snapped size.
        compose.onAllNodesWithText("Large").assertCountEquals(2)
        handle.performTouchInput { up() }

        // No shot here: the image under the open options renders with shading that differs from run to run.
        compose.onNodeWithContentDescription("Image options").performClick()
        compose.onNodeWithText("Send as file").performClick()
        compose.onNodeWithText("Whiteboard.png").assertExists()
        compose.screenshot("compose/attachments")
    }

    @Test
    fun aShownPhotoKeepsNoneOfItsFileBytes() {
        val reads = mutableListOf<WeakReference<ByteArray>>()
        val read = { photo.copyOf().also { reads += WeakReference(it) } }
        open(listOf(PickedFile("Whiteboard.png", "image/png", photo.size.toLong()) { read() }))
        attach("Whiteboard.png")
        // Fails by timing out while the shown photo still holds what was read for it.
        compose.waitUntil(DECODE_MILLIS) {
            System.gc()
            reads.all { it.get() == null }
        }
        compose.onNodeWithContentDescription("Whiteboard.png").assertExists()
    }

    @Test
    fun anImageKeepsTheDescriptionWrittenForIt() {
        open(files.take(1))
        attach("Whiteboard.png")
        compose.onNodeWithContentDescription("Whiteboard.png").performClick()
        describe()
        compose.onNodeWithContentDescription("Description").performTextReplacement("Whiteboard with the floor plan")
        compose.screenshot("compose/image_description")
        compose.onNodeWithText("Save").performClick()
        describe()
        compose.onNodeWithText("Whiteboard with the floor plan").assertExists()
    }

    private fun describe() {
        compose.onNodeWithContentDescription("Image options").performClick()
        compose.onNodeWithText("Description").performClick()
    }

    @Test
    fun aTallImageShowsTheGuideLabelsUnderIt() {
        val tall = png(PHOTO_HEIGHT, PHOTO_WIDTH * 3)
        open(listOf(PickedFile("Screenshot.png", "image/png", tall.size.toLong()) { tall }))
        attach("Screenshot.png")
        compose.onNodeWithContentDescription("Screenshot.png").performClick()
        // Scroll until the handle at the image's bottom shows, which takes its top out of view.
        compose.onNodeWithContentDescription("Resize image").performScrollTo()
        // The handle now sits at the screen's edge, under the bar; lift it above the bar.
        compose.onNodeWithContentDescription("Screenshot.png").performTouchInput {
            swipeUp(startY = centerY, endY = centerY - ABOVE_THE_BAR)
        }
        val handle = compose.onNodeWithContentDescription("Resize image")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(-DRAG_TO_LARGE, 0f))
        }
        compose.screenshot("compose/attachment_drag_tall")
        handle.performTouchInput { up() }
    }

    @Test
    fun aFailedUploadTriesAgainWhenItsChipIsTapped() {
        failures[PDF] = UploadFailure.Failed
        open(files.drop(1))
        compose.onNodeWithContentDescription("Attach").performClick()
        compose.onNodeWithText("Couldn't upload").assertExists()
        compose.screenshot("compose/attachment_failed")
        failures -= PDF
        compose.onNodeWithContentDescription("Quarterly plan.pdf, Couldn't upload").performClick()
        compose.onNodeWithContentDescription("Quarterly plan.pdf, 1.5 MB").assertExists()
        compose.onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test
    fun aPhotoAttachesWithoutItsDetailsUnlessTheUserKeepsThem() {
        open(files.take(1), PhotoCleaning.Ask)
        compose.onNodeWithContentDescription("Attach").performClick()
        compose.onNodeWithText("Attach this photo").assertExists()
        compose.screenshot("compose/photo_cleaning_sheet")
        compose.onNodeWithText("Remove details").performClick()
        compose.waitUntil(DECODE_MILLIS) {
            compose
                .onAllNodes(hasContentDescription("photo-", substring = true))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithContentDescription("Whiteboard.png").assertDoesNotExist()
    }

    /** Attaches the picked files and waits for the image [name], which decodes off the first frames. */
    private fun attach(name: String) {
        compose.onNodeWithContentDescription("Attach").performClick()
        compose.waitUntil(DECODE_MILLIS) {
            compose.onAllNodesWithContentDescription(name).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun open(
        files: List<PickedFile>,
        cleaning: PhotoCleaning = PhotoCleaning.Never,
    ) {
        compose.show {
            OtusTheme {
                val scope = rememberCoroutineScope()
                val state =
                    remember {
                        ComposeState(
                            ComposeServices(
                                TwoAccountDrafts(),
                                { _, _ -> emptyList() },
                                uploads = { account, _, type ->
                                    failures[type]?.let { Result.failure(UploadException(it)) }
                                        ?: Result.success(AttachmentBlob(account, "b1"))
                                },
                                files = { files },
                            ),
                            scope,
                            ComposeRequest.New(),
                            ComposeOrigin(
                                "a1",
                                listOf(ComposeAccount("a1", "Company A")),
                                emptyList(),
                                photoCleaning = { cleaning },
                            ),
                            saveDelayMillis = 60_000,
                        )
                    }
                CompositionLocalProvider(LocalBottomClearance provides remember { BottomClearance() }) {
                    ComposeScreen(state, ActionBehavior(), emptyList(), NoExits, TemplatesState()) {}
                }
            }
        }
    }

    private fun png(
        width: Int,
        height: Int,
    ): ByteArray =
        Bitmap
            .createBitmap(width, height, Bitmap.Config.ARGB_8888)
            .apply { eraseColor(PHOTO_COLOR) }
            .pngBytes()

    private companion object {
        const val PDF = "application/pdf"
        const val PHOTO_WIDTH = 640
        const val PHOTO_HEIGHT = 400
        const val PHOTO_COLOR = 0xFF4F7A9A.toInt()

        const val DECODE_MILLIS = 5_000L

        /** Pixels the page moves up so content at the screen's bottom clears the bar. */
        const val ABOVE_THE_BAR = 500f

        /** Pixels left from full width to Large on this screen. */
        const val DRAG_TO_LARGE = 150f
    }
}
