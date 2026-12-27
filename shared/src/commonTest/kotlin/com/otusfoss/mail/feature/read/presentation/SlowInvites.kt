package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.feature.read.domain.Invite
import com.otusfoss.mail.feature.read.domain.InviteAnswer
import com.otusfoss.mail.feature.read.domain.InviteFile
import com.otusfoss.mail.feature.read.domain.Invites
import kotlinx.coroutines.CompletableDeferred

/** Finds [invite], and saves each change once [settle] says how it went. */
internal class SlowInvites(
    invite: Invite,
) : Invites {
    val sent = mutableListOf<String>()
    var found: Invite? = invite
    var finds = 0
    private var outcome = CompletableDeferred<Boolean>()

    fun settle(saved: Boolean) {
        val current = outcome
        outcome = CompletableDeferred()
        current.complete(saved)
    }

    override suspend fun find(source: InviteFile) = found.also { finds++ }

    override suspend fun save(
        source: InviteFile,
        calendarId: String?,
        answer: InviteAnswer?,
        seen: Invite?,
    ) = send("$calendarId $answer")

    override suspend fun move(
        source: InviteFile,
        calendarId: String,
    ) = send("move $calendarId")

    override suspend fun remove(
        source: InviteFile,
        seen: Invite?,
    ) = send("remove")

    private suspend fun send(what: String): Boolean {
        sent += what
        return outcome.await()
    }
}
