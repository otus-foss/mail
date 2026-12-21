package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.splitGroups
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** The v3 rules the plan holds, or the v2 block's or old script's rules turned into them. */
internal fun ScriptPlan.storedRules(folders: List<MailFolder>): StoredRules =
    (stored ?: StoredRules(RuleBlock(rules.inFolderOrder(folders)).toMailRules().map { it.toStored() }))
        .let { set ->
            set.copy(
                rules =
                    set.rules.flatMap { stored ->
                        stored.rule?.splitGroups()?.map { it.toStored() }
                            ?: listOf(stored)
                    },
            )
        }

internal fun ScriptPlan.mailRules(folders: List<MailFolder>): List<MailRule> =
    storedRules(folders).rules.mapNotNull { it.rule }

/**
 * These rules with [rules] in place of the ones this version reads. Rules it cannot read stay as
 * they are. A rule that is gone leaves a tombstone for [TOMBSTONE_DAYS] days, so an account that
 * missed the delete cannot bring it back.
 */
internal fun StoredRules.edited(
    rules: List<MailRule>,
    today: LocalDate,
): StoredRules {
    val ids = rules.map { it.id }.toSet()
    val removed =
        this.rules
            .mapNotNull { it.rule }
            .filter { it.id !in ids }
            .map { Tombstone(it.id, it.rev + 1, today) }
    val oldest = today.minus(DatePeriod(days = TOMBSTONE_DAYS))
    return copy(
        rules = this.rules.filter { it.rule == null } + rules.sortedBy { it.order }.map { it.toStored() },
        tombstones = (tombstones + removed).filter { it.id !in ids && it.deleted >= oldest },
    )
}

/** The `require` line, with its CRLF, for [extensions]; null when there are none. */
internal fun requireLine(extensions: List<String>): String? =
    extensions.takeIf { it.isNotEmpty() }?.let { "require ${sieveList(it)}; $REQUIRE_MARK$CRLF" }

internal fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

private const val TOMBSTONE_DAYS = 90
