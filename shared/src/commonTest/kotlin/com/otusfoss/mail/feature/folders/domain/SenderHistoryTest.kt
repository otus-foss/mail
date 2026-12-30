package com.otusfoss.mail.feature.folders.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SenderHistoryTest {
    @Test
    fun theEligibleFolderHoldingMostOfTheSendersMailIsSuggested() {
        val history = listOf(setOf("inbox"), setOf("receipts"), setOf("clients"), setOf("receipts", "inbox"))
        assertEquals("receipts", suggestedFolder(history, eligible = setOf("receipts", "clients"), current = "inbox"))
    }

    @Test
    fun aTieGoesToTheFolderOfTheNewerMessage() {
        val history = listOf(setOf("clients"), setOf("receipts"), setOf("receipts"), setOf("clients"))
        assertEquals("clients", suggestedFolder(history, eligible = setOf("receipts", "clients"), current = "inbox"))
    }

    @Test
    fun foldersThatAreNotEligibleNeverCount() {
        val history = listOf(setOf("inbox"), setOf("inbox"), setOf("trash"))
        assertNull(suggestedFolder(history, eligible = setOf("receipts"), current = "inbox"))
        assertNull(suggestedFolder(emptyList(), eligible = setOf("receipts"), current = "inbox"))
    }

    @Test
    fun oneFiledMessageIsNoHabit() {
        val history = listOf(setOf("inbox"), setOf("receipts"), setOf("inbox"))
        assertNull(suggestedFolder(history, eligible = setOf("receipts"), current = "inbox"))
    }

    @Test
    fun aFolderWithFewOfTheFiledMessagesIsNotSuggested() {
        val history = List(8) { setOf("archive") } + List(2) { setOf("receipts") }
        assertNull(suggestedFolder(history, eligible = setOf("receipts"), current = "inbox"))
    }

    @Test
    fun mailStillInTheMessagesOwnFolderDoesNotCountAgainstAHabit() {
        val history = List(8) { setOf("inbox") } + List(3) { setOf("receipts") }
        assertEquals("receipts", suggestedFolder(history, eligible = setOf("receipts"), current = "inbox"))
    }
}
