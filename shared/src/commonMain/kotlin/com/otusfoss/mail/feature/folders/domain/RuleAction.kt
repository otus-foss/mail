package com.otusfoss.mail.feature.folders.domain

import com.otusfoss.mail.feature.folders.domain.RuleAction.Combines.Every
import com.otusfoss.mail.feature.folders.domain.RuleAction.Combines.FirstMatch
import com.otusfoss.mail.feature.folders.domain.RulePhase.Arrival
import com.otusfoss.mail.feature.folders.domain.RulePhase.Phone
import kotlin.time.Duration

/**
 * What a v3 rule does. Arrival actions compile to Sieve; phone actions run on the device before
 * mail shows. See Core decision 0021.
 */
sealed interface RuleAction {
    val phase: RulePhase

    /** What happens when several rules give this kind of action to one message. */
    val combines: Combines

    enum class Combines {
        /** The first matching rule in order decides. */
        FirstMatch,

        /** Every matching rule applies. */
        Every,
    }

    /** Files the mail and ends the arrival rules, so the first filing rule wins. */
    data class FileInto(
        val folderId: String,
    ) : RuleAction {
        override val phase: RulePhase get() = Arrival
        override val combines: Combines get() = FirstMatch
    }

    /** Files a copy and keeps the mail in the Inbox too (RFC 3894). */
    data class AlsoFile(
        val folderId: String,
    ) : RuleAction {
        override val phase: RulePhase get() = Arrival
        override val combines: Combines get() = Every
    }

    /** Sets `$junk` and files into the account's `junk` folder, which trains the server's filter. */
    data object Spam : RuleAction {
        override val phase: RulePhase get() = Arrival
        override val combines: Combines get() = FirstMatch
    }

    data object MarkRead : RuleAction {
        override val phase: RulePhase get() = Arrival
        override val combines: Combines get() = Every
    }

    data object Flag : RuleAction {
        override val phase: RulePhase get() = Arrival
        override val combines: Combines get() = Every
    }

    /** Adds a keyword (RFC 8621, section 4.1.1), which apps may show as a label. */
    data class Label(
        val keyword: String,
    ) : RuleAction {
        override val phase: RulePhase get() = Arrival
        override val combines: Combines get() = Every
    }

    /** Sends a copy to [address] and keeps the mail. */
    data class Forward(
        val address: String,
    ) : RuleAction {
        override val phase: RulePhase get() = Arrival
        override val combines: Combines get() = Every
    }

    data class Notify(
        val level: NotifyLevel,
    ) : RuleAction {
        override val phase: RulePhase get() = Phone
        override val combines: Combines get() = FirstMatch
    }

    data class PutInCategory(
        val path: CategoryPath,
    ) : RuleAction {
        override val phase: RulePhase get() = Phone
        override val combines: Combines get() = FirstMatch
    }

    /** How long the mail needs the user: a set time, or until a date found by an extract field. */
    sealed interface RelevantFor : RuleAction {
        override val phase: RulePhase get() = Phone
        override val combines: Combines get() = FirstMatch

        data class Lasting(
            val duration: Duration,
        ) : RelevantFor

        data class UntilField(
            val field: String,
        ) : RelevantFor
    }

    /** Shows only the named groups of [pattern], such as `(?<hash>[0-9a-f]{7})`. */
    data class Extract(
        val pattern: String,
    ) : RuleAction {
        override val phase: RulePhase get() = Phone
        override val combines: Combines get() = FirstMatch
    }

    data object MuteThread : RuleAction {
        override val phase: RulePhase get() = Phone
        override val combines: Combines get() = Every
    }
}

/** Android keeps one notification channel per level, not per folder. */
enum class NotifyLevel(
    val storageValue: String,
) {
    Normal("normal"),
    Quiet("quiet"),
    Off("off"),
    Priority("priority"),
}
