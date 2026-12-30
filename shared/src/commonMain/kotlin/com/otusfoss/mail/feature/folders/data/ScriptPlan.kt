package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.RuleSupport

/**
 * Which script holds the Otus block and what it says now. [target] is null when the account has
 * no script yet and saving creates "Otus Mail". [text] is the target's current Sieve, which a save
 * keeps outside the block; it is empty when the old rules script becomes just the block.
 */
internal data class ScriptPlan(
    val target: SieveScriptObject?,
    val text: String,
    val rules: Map<String, List<FolderRule>>,
    val hasBlock: Boolean,
    val changedElsewhere: Boolean = false,
    val migrated: Boolean = false,
    /** A newer Otus Mail wrote the block; this version must not replace it. */
    val newer: Boolean = false,
    /** The v3 rules when the block holds them; null for a v2 block or old script, whose [rules] migrate. */
    val stored: StoredRules? = null,
    /** The block runs Stalwart's `managed` script first, so its vacation reply and rules keep running. */
    val includesManaged: Boolean = false,
) {
    /** The new script: [block] at its end and [require] at its top, everything else as it was. */
    fun withBlock(
        block: String,
        require: String?,
    ): String = spliceBlock(text, block, require)
}

/**
 * Plans where the rules live among [scripts], reading a script's Sieve with [read] only when
 * needed. Null when Stalwart's reserved vacation script is the active one: it cannot be edited
 * through `SieveScript/set`, so the vacation reply must be turned off before rules can run.
 *
 * Stalwart 1.2 and later keep the vacation reply and their own mail rules in a script named
 * `managed`. When it is the active one and the server has `include` (RFC 6609), the block goes
 * into "Otus Mail" instead and runs `managed` first. Stalwart counts an included `managed` as
 * running, so it keeps the vacation reply on and never takes the active slot back. Once a block
 * includes it, every later save keeps the include.
 *
 * The block goes into the active script. Without one, it goes into "Otus Mail", which is created
 * when missing. An account that still runs the old "Otus Mail" script (`# otus-rules-v1`) has its
 * rules converted. When that script kept another one running through `include`, the block moves
 * to the end of that kept script, which becomes the active one; otherwise "Otus Mail" becomes just
 * the block. An old script that is not the one running holds rules that were off, so they stay.
 */
internal suspend fun planScript(
    scripts: List<SieveScriptObject>,
    support: RuleSupport,
    read: suspend (SieveScriptObject) -> String,
): ScriptPlan? {
    val active = scripts.firstOrNull { it.isActive }
    val runsManaged = active?.isManaged == true
    val base = active?.takeUnless { runsManaged } ?: scripts.firstOrNull { it.name == RULES_SCRIPT }
    return when {
        active?.isVacation == true -> {
            null
        }

        runsManaged && !support.canInclude -> {
            null
        }

        base == null -> {
            ScriptPlan(null, "", emptyMap(), hasBlock = false, includesManaged = runsManaged)
        }

        else -> {
            planFor(base, scripts, support, read, runsManaged).let { plan ->
                plan.copy(
                    includesManaged =
                        runsManaged || (support.canInclude && (plan.includesManaged || plan.includedManaged)),
                )
            }
        }
    }
}

/** The block already runs `managed`, from a save while it was the active script or as the reply was turned on. */
internal val ScriptPlan.includedManaged: Boolean
    get() = blockText(text)?.lineSequence()?.any { it.trimEnd() == MANAGED_INCLUDE } == true

/** [sieve] with `managed` run first when the plan includes it. */
internal fun ScriptPlan.withManaged(sieve: ArrivalSieve): ArrivalSieve =
    if (includesManaged) {
        sieve.copy(
            lines = listOf(MANAGED_INCLUDE) + sieve.lines,
            extensions = (sieve.extensions + "include").distinct().sorted(),
        )
    } else {
        sieve
    }

private suspend fun planFor(
    base: SieveScriptObject,
    scripts: List<SieveScriptObject>,
    support: RuleSupport,
    read: suspend (SieveScriptObject) -> String,
    runsManaged: Boolean,
): ScriptPlan {
    val text = read(base)
    // Turning on the vacation reply makes `managed` the active script in place of the old one.
    val legacy = readLegacyRules(text)?.takeIf { base.name == RULES_SCRIPT && (base.isActive || runsManaged) }
    val kept =
        legacy?.let { old ->
            scripts.firstOrNull {
                it.name == old.keep && it.id != base.id && !it.isVacation &&
                    !it.isManaged
            }
        }
    return when {
        findBlock(text) != null -> {
            blockPlan(base, text, support)
        }

        legacy == null -> {
            ScriptPlan(base, text, emptyMap(), hasBlock = false)
        }

        // The old script ran `managed` through `include`; the block keeps running it.
        kept == null -> {
            ScriptPlan(
                base,
                "",
                legacy.rules,
                hasBlock = false,
                migrated = true,
                includesManaged = legacy.keepsManaged,
            )
        }

        else -> {
            migrationInto(kept, read(kept), legacy, support)
        }
    }
}

/** A kept script that already holds a block was migrated before; its block wins. */
private fun migrationInto(
    kept: SieveScriptObject,
    text: String,
    legacy: LegacyRules,
    support: RuleSupport,
): ScriptPlan =
    if (findBlock(text) != null) {
        blockPlan(kept, text, support)
    } else {
        ScriptPlan(kept, text, legacy.rules, hasBlock = false, migrated = true)
    }

private fun blockPlan(
    script: SieveScriptObject,
    text: String,
    support: RuleSupport,
): ScriptPlan {
    val block = blockText(text).orEmpty()
    if (RULES_PREFIX in block) {
        val v3 = decodeRulesBlock(block)
        return ScriptPlan(
            script,
            text,
            emptyMap(),
            hasBlock = true,
            changedElsewhere = v3?.changedElsewhere ?: true,
            stored = v3?.rules ?: StoredRules(emptyList()),
        )
    }
    val read = decodeBlock(block, support)
    val rules = read.block.folders.associate { it.id to it.rules }
    return ScriptPlan(
        script,
        text,
        rules,
        hasBlock = true,
        changedElsewhere = read.changedElsewhere,
        newer = read.newer,
    )
}

/** The user's or Otus's own script that runs now, not one the server builds from the vacation reply. */
internal val List<SieveScriptObject>.runningRules: SieveScriptObject?
    get() = firstOrNull { it.isActive }?.takeUnless { it.isManaged || it.isVacation }

/** Whether a script among [scripts] can run the vacation reply too, so both stay on. */
internal fun RuleSupport.runsBesideReply(scripts: List<SieveScriptObject>): Boolean =
    canInclude && scripts.none { it.isVacation }

/** Stalwart before 1.2 turns its vacation reply into a script with this name, which no other script can run. */
private val SieveScriptObject.isVacation: Boolean
    get() = name.equals(VACATION_SCRIPT, ignoreCase = true)

internal const val VACATION_SCRIPT = "vacation"

/** Stalwart 1.2 and later reserve this name for the script they build from the vacation reply and `x:MailRule`s. */
private val SieveScriptObject.isManaged: Boolean
    get() = name.equals(MANAGED_SCRIPT, ignoreCase = true)

internal const val MANAGED_SCRIPT = "managed"

private val LegacyRules.keepsManaged: Boolean
    get() = keep.equals(MANAGED_SCRIPT, ignoreCase = true)

/**
 * `:once` skips it when the user's own Sieve already ran it (RFC 6609, section 3.1), and
 * `:optional` keeps the rules running if the server ever drops the script.
 */
internal const val MANAGED_INCLUDE = "include :personal :once :optional \"$MANAGED_SCRIPT\";"
