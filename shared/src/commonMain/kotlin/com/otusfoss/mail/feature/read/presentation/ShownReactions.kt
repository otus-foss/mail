package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.MessageReaction
import com.otusfoss.mail.core.messages.domain.shownName

/** The emoji the header's pill shows, each once, at most [PILL_EMOJI]. */
internal val List<MessageReaction>.pillEmoji: List<String>
    get() = map { it.emoji }.take(PILL_EMOJI)

/** Beside the emoji: the name of the one person who reacted, or how many did. */
internal val List<MessageReaction>.pillLabel: String
    get() {
        val people = flatMap { it.people }.distinctBy { EmailAddressKey(it.address) }
        return people.singleOrNull()?.shownName ?: people.size.toString()
    }

/** What screen readers hear for the pill, such as "Ada and Grace reacted with 👍. Radia reacted with 🎉". */
internal val List<MessageReaction>.spoken: String
    get() = joinToString(". ") { "${it.names} reacted with ${it.emoji}" }

/** Each emoji with everyone who sent it, a line each, for the message details. */
internal val List<MessageReaction>.listed: String
    get() =
        joinToString(
            "\n",
        ) { reaction -> "${reaction.emoji} ${reaction.people.joinToString(", ") { it.shownName }}" }

private val MessageReaction.names: String
    get() {
        val first = people.firstOrNull()?.shownName.orEmpty()
        return when (people.size) {
            0, 1 -> first
            2 -> "$first and ${people[1].shownName}"
            else -> "$first and ${people.size - 1} others"
        }
    }

private const val PILL_EMOJI = 3
