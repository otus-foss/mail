package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleSupport

/** Rules need Sieve with `fileinto`; other extensions only unlock more conditions and filing by id. */
internal fun ruleAvailability(account: MailAccount): RuleAvailability =
    ruleSupport(account)
        ?.takeIf { "fileinto" in it.extensions }
        ?.let(RuleAvailability::Available)
        ?: RuleAvailability.RulesUnavailable

/** What the server's Sieve can do for [account]; null without Sieve. */
internal fun ruleSupport(account: MailAccount): RuleSupport? =
    account.capability(JmapCapability.SIEVE, SieveCapability.serializer())?.let {
        RuleSupport(
            it.sieveExtensions.toSet(),
            it.maxSizeScript,
            it.maxNumberRedirects?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt(),
        )
    }
