package com.otusfoss.mail.feature.mailsettings.presentation

import com.otusfoss.mail.core.settings.domain.ImageRoute

/** What Load images through offers. An own relay's address is typed after it is picked. */
enum class ImageRouteChoice { Direct, OtusRelay, OwnRelay }

val ImageRoute.choice: ImageRouteChoice
    get() =
        when (this) {
            ImageRoute.Direct -> ImageRouteChoice.Direct
            ImageRoute.OtusRelay -> ImageRouteChoice.OtusRelay
            is ImageRoute.OwnRelay -> ImageRouteChoice.OwnRelay
        }
