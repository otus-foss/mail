package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NextFolderColorTest {
    private val colors = FolderColor.entries - FolderColor.Default

    @Test
    fun theFirstUnusedColorComesNext() {
        assertEquals(FolderColor.Red, nextFolderColor(emptyList()))
        assertEquals(FolderColor.Yellow, nextFolderColor(listOf("Red", "Orange", "Teal")))
    }

    @Test
    fun onceEveryColorIsUsedTheyRepeatInOrder() {
        val all = colors.map { it.name }
        assertEquals(FolderColor.Red, nextFolderColor(all))
        assertEquals(FolderColor.Orange, nextFolderColor(all + "Red"))
    }

    @Test
    fun unknownNamesAndDefaultAreIgnored() {
        assertEquals(FolderColor.Red, nextFolderColor(listOf("Default", "Mauve")))
    }

    @Test
    fun aNewFolderStartsWithTheNextColorOnlyWhileColorsShow() {
        var shown = true
        val state = FolderColorsState { shown }
        assertEquals("Red", state.newFolderColor("ada", parentId = null))
        shown = false
        assertNull(state.newFolderColor("ada", parentId = null))
    }

    @Test
    fun aNewSubfolderTakesTheNextStepOfItsParentsColor() {
        val clients = MailFolder("ada", "M1", "Clients")
        val state = FolderColorsState(accounts = { listOf(AccountFolders("ada", "Ada", listOf(clients))) })
        assertEquals("Red", state.newFolderColor("ada", parentId = "M1"), "An uncolored parent gives the next color")
        state.setColor(listOf(clients), "Red")
        assertEquals("Red.1", state.newFolderColor("ada", parentId = "M1"))
        state.setColor(listOf(clients), "Red.3")
        assertEquals("Red.3", state.newFolderColor("ada", parentId = "M1"), "The last step repeats")
    }
}
