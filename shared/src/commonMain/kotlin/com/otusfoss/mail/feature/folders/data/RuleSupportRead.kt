package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleSupport

/** Rules need Sieve with `fileinto`; other extensions only unlock more conditions and filing by id. */
internal fun ruleAvailability(account: MailAccount): RuleAvailability {
    val capability =
        account.capability(JmapCapability.SIEVE, SieveCapability.serializer())
            ?: return RuleAvailability.RulesUnavailable
    val support =
        RuleSupport(
            capability.sieveExtensions.toSet(),
            capability.maxSizeScript,
            capability.maxNumberRedirects?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt(),
        )
    return if ("fileinto" in support.extensions) {
        RuleAvailability.Available(support)
    } else {
        RuleAvailability.RulesUnavailable
    }
}
