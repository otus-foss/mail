package com.otusfoss.mail.core.messages.domain

/** One [emoji] the [people] reacted to a message with, each person once, earliest first. */
data class MessageReaction(
    val emoji: String,
    val people: List<MailSender>,
)
