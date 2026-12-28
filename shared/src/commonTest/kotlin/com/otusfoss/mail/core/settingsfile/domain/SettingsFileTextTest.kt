package com.otusfoss.mail.core.settingsfile.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class SettingsFileTextTest {
    private val file =
        SettingsFile(
            accounts = listOf(FileAccount("1", "ada@example.org", mapOf("1" to listOf("Clients", "2024")))),
            sections = mapOf("reading" to JsonObject(mapOf("show_quotes" to JsonPrimitive(true)))),
        )

    private fun problemOf(text: String) = assertIs<SettingsFileRead.Refused>(readSettingsFile(text)).problem

    private fun withVersion(version: String) =
        """{"format": "otus-mail-settings", "version": $version, "accounts": [], "sections": {}}"""

    @Test
    fun anExportedFileReadsBack() {
        assertEquals(SettingsFileRead.Valid(file), readSettingsFile(file.encoded()))
        assertEquals(
            SettingsFileRead.Valid(file),
            readSettingsFile("\uFEFF" + file.encoded()),
            "with a byte order mark",
        )
    }

    @Test
    fun unknownFieldsAndSectionsAreIgnored() {
        val text =
            """{"format": "otus-mail-settings", "version": 1, "app": "later", "accounts": [],
                "sections": {"saved_views": {"x": 1}}}"""
        val read = assertIs<SettingsFileRead.Valid>(readSettingsFile(text)).file
        assertEquals(setOf("saved_views"), read.sections.keys)
        assertEquals(emptyList(), emptyList<SettingsPart>().foundIn(read))
    }

    @Test
    fun otherFilesAreNotSettings() {
        listOf("", "Hello", "[]", "3", "{}", """{"format": "something-else", "version": 1}""")
            .forEach { assertEquals(SettingsFileProblem.NotSettings, problemOf(it), it) }
    }

    @Test
    fun aCutOffOrWrongFileIsDamaged() {
        assertEquals(SettingsFileProblem.Damaged, problemOf(file.encoded().dropLast(20)))
        assertEquals(SettingsFileProblem.Damaged, problemOf(withVersion("\"1\"")))
        assertEquals(SettingsFileProblem.Damaged, problemOf(withVersion("0")))
        assertEquals(SettingsFileProblem.Damaged, problemOf("""{"format": "otus-mail-settings", "version": 1}"""))
        assertEquals(SettingsFileProblem.Damaged, problemOf(withVersion("1").replace("[]", "7")))
        val twice = file.copy(accounts = file.accounts + FileAccount("1", "grace@example.org"))
        assertEquals(SettingsFileProblem.Damaged, problemOf(twice.encoded()))
    }

    @Test
    fun anExportCutOffAnywhereIsDamaged() {
        val text = file.encoded()
        listOf(text.length / 4, text.length / 2, text.length - 1)
            .forEach { assertEquals(SettingsFileProblem.Damaged, problemOf(text.take(it)), "the first $it characters") }
    }

    @Test
    fun theKeysMayComeInAnyOrder() {
        val text = """{"sections": {}, "version": 1, "accounts": [], "format": "otus-mail-settings"}"""
        assertIs<SettingsFileRead.Valid>(readSettingsFile(text))
    }

    @Test
    fun aLaterFormatIsNewerEvenWhenItsFieldsChanged() {
        assertEquals(SettingsFileProblem.Newer, problemOf(withVersion("2").replace("[]", "7")))
    }

    @Test
    fun sizeDepthAndCountsAreLimited() {
        assertEquals(SettingsFileProblem.TooLarge, problemOf(" ".repeat(MAX_SETTINGS_FILE_BYTES + 1)))
        val many = List(10_001) { "1" }.joinToString(",", "[", "]")
        assertEquals(SettingsFileProblem.TooLarge, problemOf(withVersion("1").replace("[]", many)))
        val deep = "[".repeat(40) + "]".repeat(40)
        assertEquals(SettingsFileProblem.Damaged, problemOf(withVersion("1").replace("[]", deep)))
    }
}
