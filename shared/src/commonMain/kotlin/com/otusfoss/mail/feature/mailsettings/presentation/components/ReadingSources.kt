package com.otusfoss.mail.feature.mailsettings.presentation.components

import com.otusfoss.core.settings.presentation.components.SettingRowSpec
import com.otusfoss.mail.core.datemodel.presentation.DateModelStatus

/**
 * What the Reading rows take from elsewhere in Mail: where the optional [dateModel] stands, and
 * [storage], the row that opens the Storage page.
 */
class ReadingSources(
    val dateModel: DateModelStatus,
    val storage: SettingRowSpec,
)
