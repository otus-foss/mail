package com.otusfoss.mail.feature.mailsettings.presentation

import com.otusfoss.mail.core.settings.domain.KeepMail
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.domain.StorageUse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class StorageStateTest {
    private val behavior = MailBehaviorState()

    @Test
    fun aFailedCountKeepsTheLastSizes() =
        runTest {
            var counted: Map<String, StorageUse>? = mapOf("ada" to StorageUse(5, 1))
            val state = StorageState(behavior, { counted }, {}, this)
            assertEquals(emptyMap(), state.use)
            state.refresh()
            counted = null

            state.refresh()

            assertEquals(mapOf("ada" to StorageUse(5, 1)), state.use)
        }

    @Test
    fun theSizesFollowATrim() =
        runTest {
            var bytes = 100L
            val state = StorageState(behavior, { mapOf("ada" to StorageUse(bytes, 0)) }, { bytes = 10 }, this)
            state.keep("ada", KeepMail.Month)

            state.trimNow()
            runCurrent()

            assertEquals(KeepMail.Month, state.keptFor("ada"))
            assertEquals(mapOf("ada" to StorageUse(10, 0)), state.use)
        }
}
