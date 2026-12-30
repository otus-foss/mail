package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher

/** A row offering the swipe labeled [label], which it also offers to accessibility services. */
internal fun offers(label: String) =
    SemanticsMatcher("offers $label") { node ->
        node.config
            .getOrNull(SemanticsActions.CustomActions)
            .orEmpty()
            .any { it.label == label }
    }
