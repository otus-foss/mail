package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A recreated screen, such as a rotated one, comes back with the viewer on the same file. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FileViewerRecreationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val files = ScreenFiles()
    private val context = viewerContext(files)

    private fun launch() =
        launchContent {
            OtusTheme {
                MessageScreen(ReadViewFixtures.threadRow, ReadViewFixtures.actions(), context, onClose = {})
            }
        }

    @Test
    fun aRecreatedScreenReadsTheViewedFileAgain() {
        launch().use { scenario ->
            compose.openFile(PLAN)
            compose.waitFor { files.pages.open == listOf(PLAN) }

            scenario.recreate()

            compose.waitForNode(hasContentDescription("Page 1 of 3"))
            compose.waitForNode(hasContentDescription(OPEN_IN_APP))
            compose.waitFor { files.pages.opened == listOf(PLAN, PLAN) }
            assertEquals(listOf(PLAN), files.pages.open)
        }
    }

    @Test
    fun aFileThatIsGoneByThenSaysSo() {
        launch().use { scenario ->
            compose.openFile(PLAN)
            compose.waitFor { files.pages.open == listOf(PLAN) }
            files.pages.readable = false

            scenario.recreate()

            compose.waitForShown("Can't show this file")
        }
    }
}
