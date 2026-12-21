package com.otusfoss.mail.feature.folders.domain

import com.otusfoss.mail.feature.folders.domain.RulePhase.Arrival
import com.otusfoss.mail.feature.folders.domain.RulePhase.Phone
import kotlinx.datetime.DayOfWeek

/**
 * What a v3 rule tests: a tree of [AllOf], [AnyOf], and [Not] over leaf tests. Each leaf says in
 * which [RulePhase]s it can run, so a rule can only be saved where all of its leaves run. See Core
 * decision 0021.
 */
sealed interface Condition {
    data class AllOf(
        val conditions: List<Condition>,
    ) : Condition

    data class AnyOf(
        val conditions: List<Condition>,
    ) : Condition

    data class Not(
        val condition: Condition,
    ) : Condition

    /** A test of one fact about a message. */
    sealed interface Leaf : Condition {
        /** Where this test can run: Sieve when mail arrives, the device, or both. */
        val phases: Set<RulePhase>
    }

    data class Address(
        val field: AddressField,
        val match: AddressMatch,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = BOTH
    }

    /**
     * The subject, or any other header by [name], such as `X-GitHub-Reason`. The phone reads only
     * the subject, so other headers run in Sieve.
     */
    data class Header(
        val name: String,
        val match: TextMatch,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = if (isSubject) BOTH else ARRIVAL
    }

    /** Mail from one mailing list, by the id in its `List-Id` header (RFC 2919). */
    data class MailingList(
        val listId: String,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = BOTH
    }

    /** The body only runs in Sieve: on the device it often arrives after the row shows. */
    data class Body(
        val match: TextMatch,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = ARRIVAL
    }

    /**
     * An attachment whose media type or file name matches. Like [Size] and [When], it runs in
     * Sieve: the phone's new-mail check does not fetch what it needs.
     */
    data class Attachment(
        val type: TextMatch? = null,
        val name: TextMatch? = null,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = ARRIVAL
    }

    data class Size(
        val over: Boolean,
        val bytes: Long,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = ARRIVAL
    }

    /** Arrival on [days] (every day when empty), within [range], or [outside] it. */
    data class When(
        val days: Set<DayOfWeek>,
        val range: TimeRange? = null,
        val outside: Boolean = false,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = ARRIVAL
    }

    /** The server's spam score, from [minScore] on its 0 to 10 scale (RFC 5235). */
    data class SpamScore(
        val minScore: Int,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = ARRIVAL
    }

    /** Mail in a folder, after arrival rules filed it. Folder notification levels use this. */
    data class InFolder(
        val folderId: String,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = PHONE
    }

    /**
     * A sender in any of the user's address books on the server. Sieve checks it with `extlists`
     * (RFC 6134), which Stalwart answers from the JMAP address books.
     */
    data object KnownSender : Leaf {
        override val phases: Set<RulePhase> get() = ARRIVAL
    }

    data class InCategory(
        val path: CategoryPath,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = PHONE
    }

    data class HasRelevance(
        val relevance: Relevance,
    ) : Leaf {
        override val phases: Set<RulePhase> get() = PHONE
    }
}

/**
 * How a text matches. [value] is plain text, a wildcard pattern (`*` and `?`) for
 * [MatchKind.Wildcard], or a pattern in the portable regex subset for [MatchKind.Regex].
 */
data class TextMatch(
    val kind: MatchKind,
    val value: String,
)

enum class MatchKind { Is, Contains, StartsWith, Wildcard, Regex }

/** Whether a message still needs the user. Weighted categories set it; see Core decision 0021. */
enum class Relevance(
    val storageValue: String,
) {
    RelevantNow("now"),
    Expected("expected"),
    Done("done"),
}

/** A category by stable ids, at most two levels, such as `transactions/subscription`. */
data class CategoryPath(
    val group: String,
    val subgroup: String? = null,
)

/** How many levels a condition tree has. A leaf is one level; [MAX_CONDITION_DEPTH] is the limit. */
val Condition.depth: Int
    get() =
        when (this) {
            is Condition.AllOf -> 1 + (conditions.maxOfOrNull { it.depth } ?: 0)
            is Condition.AnyOf -> 1 + (conditions.maxOfOrNull { it.depth } ?: 0)
            is Condition.Not -> 1 + condition.depth
            is Condition.Leaf -> 1
        }

/** Every leaf in the tree. */
val Condition.leaves: List<Condition.Leaf>
    get() =
        when (this) {
            is Condition.AllOf -> conditions.flatMap { it.leaves }
            is Condition.AnyOf -> conditions.flatMap { it.leaves }
            is Condition.Not -> condition.leaves
            is Condition.Leaf -> listOf(this)
        }

/** Groups and their leaves, so three levels of groups over a leaf make four. */
const val MAX_CONDITION_DEPTH = 4

private val BOTH = setOf(Arrival, Phone)
private val ARRIVAL = setOf(Arrival)
private val PHONE = setOf(Phone)

/** Whether this tests the subject line, which rules treat apart from other headers. */
internal val Condition.Header.isSubject: Boolean get() = name.equals(SUBJECT, ignoreCase = true)

/** The header [Condition.Header] names for the subject line. */
internal const val SUBJECT = "subject"
