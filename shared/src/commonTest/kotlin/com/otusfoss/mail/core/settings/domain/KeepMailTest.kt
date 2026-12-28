package com.otusfoss.mail.core.settings.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class KeepMailTest {
    private val adaId = "ada@example.org https://mail.example.org/jmap/session"

    @Test
    fun anAccountKeepsNinetyDaysUntilItChooses() {
        assertEquals(KeepMail.Quarter, MailBehavior().keptFor(adaId))
        assertEquals(KeepMail.Year, MailBehavior().keeping(adaId, KeepMail.Year).keptFor(adaId))
    }

    @Test
    fun choosingTheDefaultAgainSavesNothing() {
        val back = MailBehavior().keeping(adaId, KeepMail.Month).keeping(adaId, KeepMail.Quarter)

        assertEquals(emptyMap(), back.keepMail)
    }

    @Test
    fun aRemovedAccountDropsOnlyItsChoice() {
        val behavior = MailBehavior().keeping("ada", KeepMail.Month).keeping("bob", KeepMail.Year)

        assertEquals(mapOf("bob" to KeepMail.Year), behavior.withoutAccount("ada").keepMail)
    }

    @Test
    fun aRemovedAccountTakesItsFolderPillsAndTheAddressesLastWrittenFrom() {
        val kept = InboxPill.Folder("bob", "1")
        val behavior =
            MailBehavior(
                list = ListBehavior(listOf(InboxPill.Folder("ada", "1"), InboxPill.Filter.Unread, kept)),
                write = WriteBehavior(recentFrom = listOf("ada@example.org")),
            )

        val after = behavior.withoutAccount("ada")

        assertEquals(listOf(InboxPill.Filter.Unread, kept), after.list.pills)
        assertEquals(emptyList(), after.write.recentFrom)
    }

    @Test
    fun choicesSurviveTheirSavedLinesWithSpacesInTheLoginId() {
        val choices = mapOf(adaId to KeepMail.Everything, "bob" to KeepMail.Month)

        assertEquals(choices, KeepMail.decode(KeepMail.encode(choices)))
    }

    @Test
    fun aLineNoBuildWroteIsDropped() {
        assertEquals(mapOf("bob" to KeepMail.Year), KeepMail.decode(listOf("decade ada", "year bob", "month")))
    }
}
