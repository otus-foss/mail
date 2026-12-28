package com.otusfoss.mail

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.core.messages.domain.SignatureImage
import com.otusfoss.mail.core.messages.domain.SignatureParts
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.SignatureEditorState
import com.otusfoss.mail.feature.compose.presentation.SignaturesState
import com.otusfoss.mail.feature.compose.presentation.screens.SignatureEditorScreen
import com.otusfoss.mail.feature.compose.presentation.screens.SignaturesScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.io.encoding.Base64

/** Settings › Signatures, the signature editor, and copying signatures, against fake identities. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class SignatureScreensTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val saved = mutableListOf<Pair<String, Signature>>()

    private val alex =
        identity(
            "this@companya.example",
            "a1",
            Signature(
                SignatureParts("<p>Alex Rivera</p><p>Product lead · Company A</p>", listOf(logo())).html(),
                "Alex Rivera\nProduct lead · Company A",
            ),
        )
    private val sales =
        identity("sales@companya.example", "a1", Signature("<p>Company A Sales</p>", "Company A Sales\n+49 30 1234567"))
    private val support = identity("support@companya.example", "a1")
    private val otus = identity("otus@rubylabs.design", "a2", Signature("<p>Alex</p>", "Alex\nRubylabs"))
    private val hello = identity("hello@rubylabs.design", "a2")

    private var identities = listOf(alex, sales, support, otus, hello)

    private val drafts =
        object : DraftRepository {
            override suspend fun identities(accountId: String) = identities.filter { it.accountId == accountId }

            override suspend fun save(draft: Draft) = Result.success("d1")

            override suspend fun discard(
                accountId: String,
                emailId: String,
            ) = Result.success(Unit)
        }

    private fun show(
        theme: ThemeBase = ThemeBase.Otus,
        content: @Composable (SignaturesState) -> Unit,
    ) {
        compose.show {
            OtusTheme(ThemeChoice(theme).palette) {
                val scope = rememberCoroutineScope()
                val state =
                    androidx.compose.runtime.remember {
                        SignaturesState(drafts, { identity, signature ->
                            saved += identity.id to signature
                            Result.success(Unit)
                        }, null, scope) {
                            listOf(ComposeAccount("a1", "Company A"), ComposeAccount("a2", "Rubylabs"))
                        }
                    }
                content(state)
            }
        }
        compose.waitForIdle()
    }

    private fun showList(theme: ThemeBase) =
        show(theme) { SignaturesScreen(it, inReplies = true, onInRepliesChange = {}, onBack = {}, onEdit = {}) }

    private fun showEditorWithSelectedImage(theme: ThemeBase) {
        show(theme) { state ->
            androidx.compose.runtime.LaunchedEffect(Unit) { state.load() }
            val editor = androidx.compose.runtime.remember { SignatureEditorState(state, alex) }
            SignatureEditorScreen(state, editor, onBack = {}, onCopied = {})
        }
        // The image decodes off the first frame.
        compose.waitFor {
            compose.onAllNodesWithContentDescription("Signature image").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Signature image").performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun theLastOfManyAddressesToCopyToCanBeScrolledToOnASmallPhone() {
        identities = listOf(alex) + (1..11).map { identity("team$it@companya.example", "a1") }
        show { state ->
            androidx.compose.runtime.LaunchedEffect(Unit) { state.load() }
            val editor = androidx.compose.runtime.remember { SignatureEditorState(state, alex) }
            SignatureEditorScreen(state, editor, onBack = {}, onCopied = {})
        }
        compose.onNodeWithContentDescription("Copy signature").performClick()
        compose.onNodeWithText("Copy to").performClick()
        compose.onNodeWithText("team11@companya.example").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theListInLightTheme() {
        showList(ThemeBase.Light)
        compose.screenshot("compose/signatures_list_light")
    }

    @Test
    fun theEditorInLightTheme() {
        showEditorWithSelectedImage(ThemeBase.Light)
        compose.screenshot("compose/signature_editor_light")
    }

    @Test
    fun theListShowsEachAddressWithTheStartOfItsSignature() {
        showList(ThemeBase.Otus)
        compose.onNodeWithText("Add to replies").assertExists()
        compose.onNodeWithText("Alex Rivera · Product lead · Company A").assertExists()
        compose.onNodeWithText("Rubylabs").assertExists()
        compose.screenshot("compose/signatures_list")
    }

    @Test
    fun theEditorShowsTheTextAndASelectedImageWithItsSize() {
        showEditorWithSelectedImage(ThemeBase.Otus)
        compose.onNodeWithText("Medium").assertExists()
        compose.screenshot("compose/signature_editor")
        compose.onNodeWithText("Medium").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Image options").performClick()
        compose.screenshot("compose/signature_image_size")
        compose.onNodeWithText("Remove image").assertExists()
    }

    @Test
    fun copyingFromAnotherAddressReplacesThisSignature() {
        var copied = false
        show { state ->
            androidx.compose.runtime.LaunchedEffect(Unit) { state.load() }
            val editor = androidx.compose.runtime.remember { SignatureEditorState(state, alex) }
            SignatureEditorScreen(state, editor, onBack = {}, onCopied = { copied = true })
        }
        compose.onNodeWithContentDescription("Copy signature").performClick()
        compose.onNodeWithText("Replaces this signature.").assertExists()
        compose.onNode(hasText("Copy") and hasClickAction()).assertIsNotEnabled()
        compose.onNodeWithText("otus@rubylabs.design").performClick()
        compose.screenshot("compose/signature_copy")
        compose.onNode(hasText("Copy") and hasClickAction()).assertIsEnabled().performClick()
        compose.waitFor { copied }
        assertEquals("this@companya.example" to Signature("<p>Alex</p>", "Alex\nRubylabs"), saved.first())
    }

    @Test
    fun copyingToAnotherAddressTakesWhatWasJustWritten() {
        var copied = false
        lateinit var editor: SignatureEditorState
        show { state ->
            androidx.compose.runtime.LaunchedEffect(Unit) { state.load() }
            editor = androidx.compose.runtime.remember { SignatureEditorState(state, alex) }
            SignatureEditorScreen(state, editor, onBack = {}, onCopied = { copied = true })
        }
        compose.runOnUiThread { editor.text.setHtml("<p>Back on Monday</p>") }
        compose.onNodeWithContentDescription("Copy signature").performClick()
        compose.onNodeWithText("Copy to").performClick()
        compose.onNodeWithText("support@companya.example").performClick()
        compose.onNode(hasText("Copy") and hasClickAction()).performClick()
        compose.waitFor { copied && saved.any { it.first == "support@companya.example" } }
        assertEquals("Back on Monday", saved.last { it.first == "support@companya.example" }.second.text)
    }

    private fun identity(
        address: String,
        account: String,
        signature: Signature = Signature(),
    ) = SendIdentity(address, MailSender("Alex Rivera", address, account), signature.text, signature.html)

    /** A 150 × 50 badge, like the boards' Company A logo. */
    private fun logo(): SignatureImage {
        val bitmap = Bitmap.createBitmap(300, 100, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawRoundRect(RectF(0f, 0f, 300f, 100f), 16f, 16f, Paint().apply { color = 0xFFE9EAEB.toInt() })
            drawRoundRect(RectF(30f, 25f, 80f, 75f), 10f, 10f, Paint().apply { color = 0xFF4F6F93.toInt() })
        }
        return SignatureImage("image/png", Base64.encode(bitmap.pngBytes()), 150)
    }
}
