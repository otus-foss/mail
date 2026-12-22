package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate

/**
 * Emits when mail read ahead changes which dates are coming from [day] on. A choice of the user's
 * changes them too and stays quiet here, since a list follows [rowChoices] at once.
 */
internal fun MailDates.foundChangesFrom(day: LocalDate): Flow<Unit> =
    flow {
        var chosen = rowChoices
        snapshotFlow { datesFrom(day) to rowChoices }
            .drop(1)
            .collect { (_, choices) ->
                if (choices == chosen) emit(Unit)
                chosen = choices
            }
    }
