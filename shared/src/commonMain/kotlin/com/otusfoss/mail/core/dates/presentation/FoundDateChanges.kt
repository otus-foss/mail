package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate

/**
 * Emits when mail read ahead changes which dates are coming from [day] on, or takes some back from the
 * older mail of its conversation. A choice of the user's changes them too and stays quiet here, since a
 * list follows [rowChoices] at once.
 */
internal fun MailDates.foundChangesFrom(day: LocalDate): Flow<Unit> =
    flow {
        var chosen = rowChoices
        snapshotFlow {
            val coming = datesFrom(day)
            val named = namedSince(coming.keys)
            Triple(coming to named, if (coming.isEmpty()) emptyMap() else withdrawing, rowChoices)
        }.drop(1)
            .collect { (_, _, choices) ->
                if (choices == chosen) emit(Unit)
                chosen = choices
            }
    }
