package com.otusfoss.mail.feature.inbox.presentation.actions

import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.MoveOptions
import com.otusfoss.mail.core.messages.presentation.actions.offer
import kotlin.test.Test
import kotlin.test.assertEquals

/** Move offers the folders every selected message can go to, as the first message lists them. */
class MoveOffersTest {
    private fun targets(vararg ids: String) = ids.map { MoveTarget(it, listOf(it)) }

    private fun offered(vararg perMessage: List<MoveTarget>): List<MoveTarget>? {
        var chosen: List<MoveTarget>? = null
        val messages = perMessage.indices.map { offerMessage("$it") }
        val actions = offerActions(targets = { perMessage[it.id.toInt()] })
        val moves = MoveOptions({ _, targets -> chosen = targets })
        ActionSubject(actions, messages, moves = moves).offer(MailAction.Move)?.run?.invoke()
        return chosen
    }

    @Test
    fun onlyFoldersEveryMessageCanGoToAreOfferedInTheFirstOnesOrder() {
        val shared = offered(targets("d", "a", "b", "c"), targets("a", "b", "c", "d"), targets("b", "d", "e"))
        assertEquals(listOf("d", "b"), shared?.map { it.folderId })
    }

    @Test
    fun messagesWithNoFolderInCommonGetNoMove() {
        assertEquals(null, offered(targets("a"), targets("b")))
        assertEquals(null, offered(targets("a"), emptyList()))
    }
}
