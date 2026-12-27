package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity

/**
 * What the From identity puts into Bcc (RFC 8621, section 6), apart from what the user adds. A new From
 * takes back what the last one filled in, and an address the user removed stays away while From stays.
 * [requested] is the Bcc the draft started with.
 */
internal class IdentityBcc(
    private val requested: List<MailSender>,
) {
    private var from: Pair<String, EmailAddressKey>? = null
    private var offered = emptyList<MailSender>()

    /** What From filled in that the draft still holds. */
    var filled = emptyList<MailSender>()
        private set

    /** The Bcc a draft holds before the user writes anything into it. */
    val unwritten: List<MailSender> get() = (requested + filled).distinct()

    /** The Bcc line [bcc] once [identity] is From. */
    fun fill(
        bcc: List<MailSender>,
        identity: SendIdentity,
    ): List<MailSender> {
        val chosen = identity.accountId to EmailAddressKey(identity.sender.address)
        val same = chosen == from
        val stays = filled.filter { same && it in identity.bcc }
        val kept = bcc - (filled - stays.toSet()).toSet()
        val held = kept.map { EmailAddressKey(it.address) }.toSet()
        val added = identity.bcc.filter { (!same || it !in offered) && EmailAddressKey(it.address) !in held }
        from = chosen
        offered = identity.bcc
        filled = stays + added
        return kept + added
    }

    /** Forgets what the user took out of [bcc], so that typed again it counts as theirs. */
    fun keep(bcc: List<MailSender>) {
        filled = filled.filter { it in bcc }
    }
}

/** Puts [identity]'s Bcc in place of what the last From filled in, which is not the user's writing. */
internal fun ComposeState.fillBcc(identity: SendIdentity) {
    val filling = identityBcc ?: return
    val bcc = filling.fill(draft.bcc, identity)
    unwritten = unwritten.copy(bcc = filling.unwritten)
    if (bcc != draft.bcc) edit { it.copy(bcc = bcc) }
}
