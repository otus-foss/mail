package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.core.designsystem.mail.read.elements.LocalImages

/**
 * Whether a page's remote images [load]; [onPlaceholder] runs on a placeholder tap and asks to
 * load them, null while they load or the page has none. The placeholders show from the start,
 * also while the rule that may allow the images is still loading, so a page whose images stay
 * blocked loads once. On the relay route the page shows the [local] images from the device
 * instead, and holds back while [waiting] for their states, so it does not load twice.
 */
internal class PageImages(
    val load: Boolean,
    val onPlaceholder: (() -> Unit)?,
    val local: LocalImages? = null,
    val waiting: Boolean = false,
)

/** The group of the toast that asks to show images, so repeated taps keep one toast. */
internal object ImagesPrompt
