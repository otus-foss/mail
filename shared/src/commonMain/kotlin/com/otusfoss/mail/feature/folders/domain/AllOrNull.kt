package com.otusfoss.mail.feature.folders.domain

/** Every element, or null when any of them is null, so one unreadable part refuses the whole list. */
internal fun <T : Any> List<T?>.allOrNull(): List<T>? = takeIf { null !in it }?.filterNotNull()
