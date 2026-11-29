package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope

private val savesAnything =
    object : SaverScope {
        override fun canBeSaved(value: Any) = true
    }

/** [value] saved and then restored, as when the screen comes back; null when either step gave nothing. */
internal fun <T, S : Any> Saver<T, S>.roundTrip(value: T): T? = with(savesAnything) { save(value) }?.let(::restore)
