package com.otusfoss.mail.core.settings.data

import com.otusfoss.core.storage.InMemoryKeyValueStore
import com.otusfoss.mail.core.settings.domain.HighlightAmount
import com.otusfoss.mail.core.settings.domain.HighlightLength
import com.otusfoss.mail.core.settings.domain.PhraseHighlights
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import kotlin.test.Test
import kotlin.test.assertEquals

class PhraseHighlightsTest {
    @Test
    fun missingOrUnknownValuesUseIndependentDefaults() {
        fun read(vararg values: Pair<String, String>) =
            KeyValueMailBehaviorStore(InMemoryKeyValueStore(mapOf(*values))).read().read.highlights

        val defaults = PhraseHighlights(HighlightLength.Off, HighlightAmount.Balanced)
        assertEquals(defaults, ReadBehavior().highlights)
        assertEquals(defaults, read())
        assertEquals(defaults, read(PHRASE_HIGHLIGHTS to "sometimes", HIGHLIGHT_AMOUNT to "later"))
        assertEquals(PhraseHighlights(HighlightLength.All), read(PHRASE_HIGHLIGHTS to "all"))
        assertEquals(defaults.copy(amount = HighlightAmount.More), read(HIGHLIGHT_AMOUNT to "more"))
    }

    @Test
    fun reopeningKeepsBothChoicesEvenWhenOff() {
        val store = InMemoryKeyValueStore()
        val state = MailBehaviorState(KeyValueMailBehaviorStore(store))
        for (amount in HighlightAmount.entries) {
            for (length in HighlightLength.entries.reversed()) {
                val choice = PhraseHighlights(length, amount)
                state.updateRead { it.copy(highlights = choice) }
                assertEquals(choice, KeyValueMailBehaviorStore(store).read().read.highlights)
            }
        }
    }
}
