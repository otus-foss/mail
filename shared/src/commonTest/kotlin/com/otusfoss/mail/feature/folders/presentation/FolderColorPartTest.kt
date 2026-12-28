package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.core.mailbox.FolderKey
import com.otusfoss.mail.core.settingsfile.domain.SettingsImportMode
import com.otusfoss.mail.feature.folders.domain.FolderColors
import com.otusfoss.mail.testing.FileDevice
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FolderColorPartTest {
    private val old = FileDevice("old")
    private val new = FileDevice("new")

    private fun colored(vararg colors: Pair<FolderKey, String>) =
        FolderColorsState().also { state -> state.update { FolderColors(colors.toMap()) } }

    private fun FileDevice.key(
        login: String,
        folder: String,
    ) = FolderKey(login, folderId(folder))

    private val file =
        old.export(
            FolderColorPart(
                colored(
                    old.key(old.ada, "2024") to "Orange",
                    old.key(old.grace, "Receipts") to "Blue",
                    old.key(old.ada, "Deleted") to "Blue",
                ),
            ),
        )

    @Test
    fun foldersAreFoundByTheirPath() {
        assertEquals(
            listOf(listOf("Clients", "2024")),
            file.accounts
                .first()
                .folders.values
                .toList(),
        )
        val here = colored()
        assertTrue(new.import(file, FolderColorPart(here)))
        assertEquals(
            mapOf(new.key(new.ada, "2024") to "Orange", new.key(new.grace, "Receipts") to "Blue"),
            here.colors.names,
        )
    }

    @Test
    fun aFolderMissingHereLosesItsColor() {
        val bare = FileDevice("new", folders = listOf("Receipts"))
        val here = colored()
        assertTrue(bare.import(file, FolderColorPart(here)))
        assertEquals(mapOf(bare.key(bare.grace, "Receipts") to "Blue"), here.colors.names)
    }

    @Test
    fun replaceDropsOnlyTheColorsOfAccountsTheFileGoesTo() {
        val adas = new.key(new.ada, "Receipts") to "Orange"
        val graces = new.key(new.grace, "Clients") to "Orange"
        val merged = colored(adas, graces)
        assertTrue(new.import(file, FolderColorPart(merged)))
        assertTrue(adas.first in merged.colors.names)

        val replaced = colored(adas, graces)
        val onlyAda = mapOf(file.accounts.first().id to new.ada)
        val part = FolderColorPart(replaced)
        assertTrue(new.import(file, part, mode = SettingsImportMode.Replace, logins = onlyAda))
        assertEquals(mapOf(graces, new.key(new.ada, "2024") to "Orange"), replaced.colors.names)
    }

    @Test
    fun aColorThisVersionDoesNotKnowKeepsTheOneHereOnReplace() {
        val here = colored(new.key(new.ada, "2024") to "Blue")
        val entry = file.sections.getValue("folder_colors")
        val unknown = JsonObject(entry.mapValues { JsonPrimitive("Chartreuse") })
        val newer = file.copy(sections = mapOf("folder_colors" to unknown))
        assertTrue(new.import(newer, FolderColorPart(here), mode = SettingsImportMode.Replace))
        assertEquals(mapOf(new.key(new.ada, "2024") to "Blue"), here.colors.names)
    }
}
