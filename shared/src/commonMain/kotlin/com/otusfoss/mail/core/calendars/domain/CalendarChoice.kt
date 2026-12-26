package com.otusfoss.mail.core.calendars.domain

/** A calendar of the user as pickers name it. [color] is a CSS color. */
data class CalendarChoice(
    val id: String,
    val name: String,
    val color: String?,
)
