package com.otusfoss.mail

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule

/** Replaces the activity's UI with [content], on the UI thread. */
internal fun AndroidComposeTestRule<*, out ComponentActivity>.show(content: @Composable () -> Unit) =
    runOnUiThread { activity.setContent(content = content) }
