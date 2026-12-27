package com.otusfoss.mail.core.messages.presentation.components

import com.otusfoss.core.designsystem.shared.actionbar.components.BarContext
import com.otusfoss.core.designsystem.shared.actionbar.components.BarToken
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.BarButton
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.isOwn
import com.otusfoss.mail.core.messages.domain.original
import com.otusfoss.mail.core.messages.domain.otherPeople
import com.otusfoss.mail.core.messages.domain.replyRecipients
import com.otusfoss.mail.core.messages.domain.shownName

/**
 * Who [primary] writes to, shown beside it: the sender for Reply, everyone for Reply all, and the
 * message's recipients for Follow up. None of them is one of the user's [own] addresses. A reply
 * that goes to another address than the sender's shows that address instead.
 */
internal fun replyContext(
    message: MailMessage,
    primary: BarButton,
    own: OwnAddresses,
): BarContext? {
    val everyone = message.otherPeople(own)
    val all = primary == MailAction.ReplyAll
    return when {
        primary == MailAction.FollowUp -> {
            peopleContext(message.others(own, message.to + message.cc))
        }

        primary != MailAction.Reply && !all -> {
            null
        }

        else -> {
            message.elsewhereContext(all, own)
                ?: if (all && everyone.size > 1) peopleContext(everyone) else personContext(message.sender)
        }
    }
}

/**
 * The first address a reply goes to that isn't the sender's, and how many more get it. The address
 * stands for itself, because its name is whatever the mail claims. Null while there is none.
 */
private fun MailMessage.elsewhereContext(
    all: Boolean,
    own: OwnAddresses,
): BarContext? {
    val original = original()
    val fromSelf = isOwn(own, sender)
    val recipients = { replyAll: Boolean -> original.replyRecipients(replyAll, fromSelf) { isOwn(own, it) } }
    val senderKey = EmailAddressKey(sender.address)
    val first = recipients(false).to.firstOrNull { EmailAddressKey(it.address) != senderKey } ?: return null
    val more = recipients(all).run { to.size + cc.size } - 1
    val avatar = chipAvatar(null, "", first.address)
    val token = if (more > 0) BarToken.People(avatar, more + 1) else BarToken.Person(avatar)
    val spoken = "to ${first.address}" + if (more > 0) " and $more more" else ""
    // The domain tells the most about where a reply goes.
    return BarContext(first.address, token, spoken, keepsEnd = true)
}

private fun peopleContext(people: List<MailSender>): BarContext? =
    when (people.size) {
        0 -> null
        1 -> personContext(people.single())
        else -> groupContext(people)
    }

/** Several [people], as the first two avatars and how many there are. */
internal fun groupContext(people: List<MailSender>): BarContext {
    val count = "${people.size} people"
    val avatars = BarToken.People(people[0].chipAvatar, people.size, people[1].chipAvatar)
    return BarContext(count, avatars, "to $count")
}

private fun personContext(person: MailSender): BarContext {
    val name = person.shownName
    return BarContext(name, BarToken.Person(person.chipAvatar), "to $name")
}

/** [people], each address once, without the user's [own] addresses. */
private fun MailMessage.others(
    own: OwnAddresses,
    people: List<MailSender>,
): List<MailSender> =
    people
        .filter { it.address.isNotBlank() && !isOwn(own, it) }
        .distinctBy { EmailAddressKey(it.address) }
