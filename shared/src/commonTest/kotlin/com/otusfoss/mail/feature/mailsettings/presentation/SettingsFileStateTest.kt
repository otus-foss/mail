package com.otusfoss.mail.feature.mailsettings.presentation

import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.settings.presentation.AddressPinPart
import com.otusfoss.mail.core.settings.presentation.AddressPinsState
import com.otusfoss.mail.core.settingsfile.domain.FileIds
import com.otusfoss.mail.core.settingsfile.domain.ImportTarget
import com.otusfoss.mail.core.settingsfile.domain.MAX_SETTINGS_FILE_BYTES
import com.otusfoss.mail.core.settingsfile.domain.SettingsChange
import com.otusfoss.mail.core.settingsfile.domain.SettingsFileProblem
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.core.settingsfile.domain.SettingsPart
import com.otusfoss.mail.testing.FileDevice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsFileStateTest {
    private val device = FileDevice("here")
    private val pins = AddressPinsState()
    private val said = mutableListOf<String>()
    private var disk = ""
    private var saves: Boolean? = true
    private var foldersRead = true

    private fun TestScope.state(
        vararg parts: SettingsPart = arrayOf(AddressPinPart(pins)),
        read: suspend () -> ByteArray = { disk.encodeToByteArray() },
    ) = SettingsFileState(
        parts.toList(),
        SettingsFileAccounts({ device.connected }, { device.accounts.takeIf { foldersRead } }),
        SettingsFileDialogs({ listOf(PickedFile("settings.json", "", 0) { read() }) }) { _, bytes ->
            disk = bytes.decodeToString()
            saves
        },
        TestScope(UnconfinedTestDispatcher(testScheduler)),
        said::add,
        EmptyCoroutineContext,
    )

    /** Exports Ada's one pinned address, then unpins it. */
    private fun SettingsFileState.exportPin() {
        val pin = MailScopeChoice.Address(device.ada, "team@example.org")
        pins.toggle(pin)
        export()
        pins.toggle(pin)
    }

    @Test
    fun exportSaysHowItWentAndACancelSaysNothing() =
        runTest {
            state().export()
            saves = false
            state().export()
            saves = null
            state().export()
            assertEquals(listOf("Settings exported", "Couldn't save the file"), said)
        }

    @Test
    fun nothingChangesBeforeTheUserConfirms() =
        runTest {
            val state = state().apply { exportPin() }
            state.pick()
            val preview = assertIs<SettingsImport.Preview>(state.step)
            assertEquals(listOf("Pinned addresses"), preview.contents)
            assertEquals("ada@example.org", state.loginFor("1")?.username)
            assertEquals(emptyList(), pins.pins.pins)
            state.dismiss()
            assertEquals(emptyList(), pins.pins.pins)

            state.pick()
            state.confirm()
            assertNull(state.step)
            assertEquals(mapOf(device.ada to listOf("team@example.org")), pins.pins.byLogin())
            assertEquals("Settings imported", said.last())
        }

    @Test
    fun theUserSendsAnAccountToAnotherOneOrToNone() =
        runTest {
            val state = state().apply { exportPin() }
            state.pick()
            state.assign("1", device.grace)
            state.assign("2", device.grace)
            assertNull(state.loginFor("1"), "one account here takes one account of the file")
            state.assign("1", device.grace)
            state.confirm()
            assertEquals(mapOf(device.grace to listOf("team@example.org")), pins.pins.byLogin())

            state.pick()
            state.assign("1", null)
            state.choose(SettingsImportMode.Replace)
            state.confirm()
            assertEquals(mapOf(device.grace to listOf("team@example.org")), pins.pins.byLogin())
        }

    @Test
    fun aRecreatedScreenShowsTheSameChoices() =
        runTest {
            val state = state().apply { exportPin() }
            state.pick()
            state.assign("1", device.grace)
            state.choose(SettingsImportMode.Replace)
            val restored = state()
            restored.restore(state.draft)
            assertEquals(state.step, restored.step)
            assertEquals(emptyList(), pins.pins.pins)
        }

    @Test
    fun aFileThatCannotBeReadIsRefused() =
        runTest {
            fun problem(read: suspend () -> ByteArray) =
                assertIs<SettingsImport.Refused>(state(read = read).apply { pick() }.step).problem
            assertEquals(SettingsFileProblem.NotSettings, problem { byteArrayOf(-1, -40, 0) })
            assertEquals(SettingsFileProblem.TooLarge, problem { ByteArray(MAX_SETTINGS_FILE_BYTES + 1) })
            assertEquals(SettingsFileProblem.Unreadable, problem { throw UploadException(UploadFailure.Failed) })
        }

    @Test
    fun aFailureUndoesWhatWasAlreadyImported() =
        runTest {
            state(AddressPinPart(pins), Failing).apply { exportPin() }
            val state = state(AddressPinPart(pins), Failing)
            state.pick()
            state.confirm()
            assertEquals(emptyList(), pins.pins.pins)
            assertEquals("Couldn't import settings. Nothing changed.", said.last())
        }

    @Test
    fun foldersTheDeviceCannotReadFailTheExportAndTheImport() =
        runTest {
            val state = state().apply { exportPin() }
            val exported = disk
            foldersRead = false
            state.export()
            assertEquals("Couldn't save the file", said.last())
            assertEquals(exported, disk)

            state.pick()
            state.confirm()
            assertEquals("Couldn't import settings. Nothing changed.", said.last())
            assertEquals(emptyList(), pins.pins.pins)
        }

    /** A store that refuses its write. */
    private object Failing : SettingsPart {
        override val key = "failing"
        override val title = "Failing"

        override fun export(ids: FileIds) = JsonObject(emptyMap())

        override fun changes(
            saved: JsonObject,
            target: ImportTarget,
        ) = listOf(SettingsChange { error("The device is full") })
    }
}
