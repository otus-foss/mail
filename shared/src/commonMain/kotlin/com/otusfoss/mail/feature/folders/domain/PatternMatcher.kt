package com.otusfoss.mail.feature.folders.domain

/**
 * Matches a [RulePattern] on the device in time proportional to the text, with a Pike VM: every
 * possible path advances together, one character at a time, so no pattern can stall it the way a
 * backtracking engine stalls on `(a|a)+b`. Android and iOS run the same code, so they agree.
 */
class PatternMatcher private constructor(
    private val program: List<Op>,
    private val groupNames: List<String?>,
    private val ignoreCase: Boolean,
) {
    /** Whether the pattern occurs anywhere in [text]; null for text too long to check. */
    fun matches(text: String): Boolean? = if (text.length > MAX_INPUT) null else run(text) != null

    /** The named groups of the leftmost match, or null when there is none or the text is too long. */
    fun extract(text: String): Map<String, String>? {
        val slots = if (text.length > MAX_INPUT) null else run(text)
        return slots?.let { found ->
            groupNames
                .withIndex()
                .filter { (index, name) -> name != null && found[2 * index] >= 0 }
                .associate { (index, name) -> name!! to text.substring(found[2 * index], found[2 * index + 1]) }
        }
    }

    private fun run(text: String): IntArray? {
        var current = Step(program.size)
        var found: IntArray? = null
        for (at in 0..text.length) {
            if (found == null) follow(current, Thread(0, IntArray(2 * groupNames.size) { -1 }), at, text.length)
            if (current.threads.isEmpty()) break
            val next = Step(program.size)
            for (thread in current.threads) {
                val op = program[thread.pc]
                if (op == Op.Match) {
                    found = thread.slots
                    break
                }
                if (op is Op.Chars && at < text.length && op.accepts(text[at])) {
                    follow(next, thread.at(thread.pc + 1), at + 1, text.length)
                }
            }
            current = next
        }
        return found
    }

    /**
     * Adds [start] to [step] with every thread it reaches without reading a character, in priority
     * order. Each instruction is visited once per position, so empty loops such as `(a*)*` end.
     */
    private fun follow(
        step: Step,
        start: Thread,
        at: Int,
        length: Int,
    ) {
        val stack = ArrayDeque(listOf(start))
        while (stack.isNotEmpty()) {
            val thread = stack.removeLast()
            if (step.visited[thread.pc]) continue
            step.visited[thread.pc] = true
            when (val op = program[thread.pc]) {
                is Op.Jump -> {
                    stack.addLast(thread.at(op.to))
                }

                is Op.Split -> {
                    stack.addLast(thread.at(op.second))
                    stack.addLast(thread.at(op.first))
                }

                is Op.Save -> {
                    stack.addLast(Thread(thread.pc + 1, thread.slots.copyOf().also { it[op.slot] = at }))
                }

                Op.AtStart -> {
                    if (at == 0) stack.addLast(thread.at(thread.pc + 1))
                }

                Op.AtEnd -> {
                    if (at == length) stack.addLast(thread.at(thread.pc + 1))
                }

                else -> {
                    step.threads.add(thread)
                }
            }
        }
    }

    /** The threads alive at one position, and the instructions already visited there. */
    private class Step(
        size: Int,
    ) {
        val threads = mutableListOf<Thread>()
        val visited = BooleanArray(size)
    }

    private fun Op.Chars.accepts(char: Char): Boolean =
        test(char) || (ignoreCase && char.isAsciiLetter() && test(char.swapAsciiCase()))

    private class Thread(
        val pc: Int,
        val slots: IntArray,
    ) {
        fun at(pc: Int) = Thread(pc, slots)
    }

    companion object {
        /** Longer text is not checked, and the rule's result is unknown. */
        const val MAX_INPUT = 64_000

        /** A matcher for [pattern]. [ignoreCase] folds ASCII letters only. */
        fun of(
            pattern: RulePattern,
            ignoreCase: Boolean = false,
        ): PatternMatcher {
            val names = mutableListOf<String?>()
            val program = buildList { emit(pattern, names) }
            return PatternMatcher(program + Op.Match, names, ignoreCase)
        }
    }
}

internal sealed interface Op {
    class Chars(
        val test: (Char) -> Boolean,
    ) : Op

    class Jump(
        var to: Int,
    ) : Op

    class Split(
        val first: Int,
        var second: Int,
    ) : Op

    class Save(
        val slot: Int,
    ) : Op

    data object AtStart : Op

    data object AtEnd : Op

    data object Match : Op
}

private fun MutableList<Op>.emit(
    pattern: RulePattern,
    names: MutableList<String?>,
) {
    when (pattern) {
        is RulePattern.Literal -> {
            add(Op.Chars { it == pattern.char })
        }

        RulePattern.AnyChar -> {
            add(Op.Chars { it != '\n' })
        }

        is RulePattern.CharSet -> {
            add(Op.Chars { char -> pattern.ranges.any { char in it } != pattern.negated })
        }

        RulePattern.Start -> {
            add(Op.AtStart)
        }

        RulePattern.End -> {
            add(Op.AtEnd)
        }

        is RulePattern.Sequence -> {
            pattern.parts.forEach { emit(it, names) }
        }

        is RulePattern.Either -> {
            either(pattern.choices, names)
        }

        is RulePattern.Repeat -> {
            repeat(pattern, names)
        }

        is RulePattern.Group -> {
            val index = names.size.also { names.add(pattern.name) }
            add(Op.Save(2 * index))
            emit(pattern.pattern, names)
            add(Op.Save(2 * index + 1))
        }
    }
}

private fun MutableList<Op>.either(
    choices: List<RulePattern>,
    names: MutableList<String?>,
) {
    val jumps =
        choices.dropLast(1).map { choice ->
            val split = Op.Split(size + 1, -1).also { add(it) }
            emit(choice, names)
            Op.Jump(-1).also { add(it) }.also { split.second = size }
        }
    emit(choices.last(), names)
    jumps.forEach { it.to = size }
}

private fun MutableList<Op>.repeat(
    repeat: RulePattern.Repeat,
    names: MutableList<String?>,
) {
    repeat(repeat.min) { emit(repeat.pattern, names) }
    val max = repeat.max
    if (max == null) {
        val loop = size
        val split = Op.Split(loop + 1, -1).also { add(it) }
        emit(repeat.pattern, names)
        add(Op.Jump(loop))
        split.second = size
    } else {
        val splits =
            (repeat.min until max).map {
                Op.Split(size + 1, -1).also { split ->
                    add(split)
                    emit(repeat.pattern, names)
                }
            }
        splits.forEach { it.second = size }
    }
}

/** How many instructions [PatternMatcher] compiles this pattern to. */
internal val RulePattern.programSize: Int
    get() =
        when (this) {
            is RulePattern.Sequence -> {
                parts.sumOf { it.programSize }
            }

            is RulePattern.Either -> {
                choices.sumOf { it.programSize + 2 }
            }

            is RulePattern.Repeat -> {
                val inner = pattern.programSize
                min * inner + (max?.let { (it - min) * (inner + 1) } ?: (inner + 2))
            }

            is RulePattern.Group -> {
                pattern.programSize + 2
            }

            else -> {
                1
            }
        }

/** Patterns larger than this are refused, so a match stays fast and small. */
internal const val MAX_PROGRAM = 10_000

private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

private fun Char.swapAsciiCase(): Char = if (this in 'a'..'z') this - CASE_GAP else this + CASE_GAP

private const val CASE_GAP = 'a' - 'A'
