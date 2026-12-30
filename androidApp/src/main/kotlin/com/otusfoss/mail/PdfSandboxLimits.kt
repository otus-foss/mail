package com.otusfoss.mail

import android.graphics.RectF

// What passes between Mail and the PDF sandbox's process. Both sides check it.

/** How many page shapes one binder reply carries, far below its size limit. */
internal const val RATIO_BATCH = 256

/** Whether this is a part of a page, in fractions of it. A number that is not one fails too. */
internal fun RectF.isOnPage(): Boolean =
    floatArrayOf(left, top, right, bottom).all { it in 0f..1f } && left < right && top < bottom
