package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.messages.domain.MailAttachment
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The file viewer on a phone, in each theme. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class FileViewerScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val files = ScreenFiles()
    private val toasts = ToastState()

    private fun open(
        name: String,
        base: ThemeBase = ThemeBase.Otus,
        attachments: List<MailAttachment> = ReadViewFixtures.attachments,
        fontScale: Float = 1f,
    ) {
        val context = viewerContext(files, toasts, attachments)
        compose.showDated(ReadViewFixtures.threadRow, context, palette(base), fontScale)
        compose.openFile(name)
        // The toast that offers to keep the file has had its time.
        toasts.messages.forEach { message -> message.group?.let(toasts::dismiss) }
        compose.settlePages()
    }

    @Test fun pdf() = shot("viewer_pdf", ThemeBase.Otus, PLAN)

    @Test fun pdfInLight() = shot("viewer_pdf_light", ThemeBase.Light, PLAN)

    @Test fun pdfInBlack() = shot("viewer_pdf_black", ThemeBase.Black, PLAN)

    @Test fun image() = shot("viewer_image", ThemeBase.Otus, PICTURE)

    @Test fun imageInLight() = shot("viewer_image_light", ThemeBase.Light, PICTURE)

    @Test fun imageInBlack() = shot("viewer_image_black", ThemeBase.Black, PICTURE)

    @Test
    fun aFileThatCannotBeShown() {
        files.pages.readable = false
        shot("viewer_error", ThemeBase.Otus, PLAN)
    }

    @Test
    @Config(qualifiers = "w844dp-h390dp-land-xxhdpi")
    fun onItsSide() = shot("viewer_landscape", ThemeBase.Otus, PLAN)

    @Test
    fun aLongNameFadesAtLargeText() {
        val name = "Workshop tickets for the autumn colour exhibition, row B.pdf"
        val long = MailAttachment(name, "application/pdf", 245_760, "long")
        open(name, attachments = listOf(long) + ReadViewFixtures.attachments.drop(1), fontScale = 2f)
        compose.screenshot("read/viewer_long_name_large")
    }

    @Test
    fun theToastFloatsAboveTheBar() {
        val context = viewerContext(files, toasts)
        compose.showDated(ReadViewFixtures.threadRow, context, OtusPalette.Otus)
        compose.openFileUnderItsToast(PLAN)
        compose.screenshot("read/viewer_toast")
    }

    private fun shot(
        name: String,
        base: ThemeBase,
        file: String,
    ) {
        open(file, base)
        compose.screenshot("read/$name")
    }
}
