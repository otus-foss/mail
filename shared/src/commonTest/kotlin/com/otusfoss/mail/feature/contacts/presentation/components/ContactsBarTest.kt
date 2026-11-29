package com.otusfoss.mail.feature.contacts.presentation.components

import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_download
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import kotlin.test.Test
import kotlin.test.assertEquals

class ContactsBarTest {
    @Test
    fun moreOptionsShowsNoButtonForAnEmptyMenu() {
        assertEquals(emptyList(), moreOptions(emptyList()))
    }

    @Test
    fun moreOptionsPutsEveryActionInOneMenu() {
        val import = UiAction("Import from a vCard file", Res.drawable.symbol_download) {}
        assertEquals(listOf(import), moreOptions(listOf(import)).single().menu)
    }
}
