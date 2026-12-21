package com.otusfoss.mail.feature.read.domain

/** [label], one part of a host name, as a browser sends it: `xn--` and its Punycode when it is not ASCII. */
internal fun asciiLabel(label: String): String =
    if (label.all { it.code < FIRST_NON_ASCII }) label else "xn--" + punycode(codePoints(label))

/** Punycode's encoder, step by step as RFC 3492, section 6.3, writes it. */
private fun punycode(input: List<Int>): String {
    val output = StringBuilder()
    input.filter { it < FIRST_NON_ASCII }.forEach { output.append(it.toChar()) }
    val basic = output.length
    if (basic > 0) output.append('-')
    var code = FIRST_NON_ASCII
    var delta = 0
    var bias = INITIAL_BIAS
    var handled = basic
    while (handled < input.size) {
        val next = input.filter { it >= code }.min()
        delta += (next - code) * (handled + 1)
        code = next
        input.forEach { point ->
            if (point < code) delta++
            if (point == code) {
                output.appendNumber(delta, bias)
                bias = adapted(delta, handled + 1, first = handled == basic)
                delta = 0
                handled++
            }
        }
        delta++
        code++
    }
    return output.toString()
}

private fun StringBuilder.appendNumber(
    delta: Int,
    bias: Int,
) {
    var rest = delta
    var position = BASE
    while (true) {
        val threshold = (position - bias).coerceIn(T_MIN, T_MAX)
        if (rest < threshold) break
        append(digit(threshold + (rest - threshold) % (BASE - threshold)))
        rest = (rest - threshold) / (BASE - threshold)
        position += BASE
    }
    append(digit(rest))
}

private fun adapted(
    delta: Int,
    points: Int,
    first: Boolean,
): Int {
    var rest = if (first) delta / DAMP else delta / 2
    rest += rest / points
    var steps = 0
    while (rest > (BASE - T_MIN) * T_MAX / 2) {
        rest /= BASE - T_MIN
        steps += BASE
    }
    return steps + (BASE - T_MIN + 1) * rest / (rest + SKEW)
}

private fun digit(value: Int): Char = if (value < LETTERS) 'a' + value else '0' + (value - LETTERS)

private fun codePoints(text: String): List<Int> =
    buildList {
        var index = 0
        while (index < text.length) {
            val high = text[index++]
            val low = text.getOrNull(index)
            if (high.isHighSurrogate() && low?.isLowSurrogate() == true) {
                index++
                add(FIRST_PAIRED + ((high.code - Char.MIN_HIGH_SURROGATE.code) shl PAIR_BITS) + low.code - LOW_START)
            } else {
                add(high.code)
            }
        }
    }

private const val FIRST_NON_ASCII = 0x80
private const val FIRST_PAIRED = 0x10000
private const val PAIR_BITS = 10
private const val LOW_START = 0xDC00

private const val BASE = 36
private const val T_MIN = 1
private const val T_MAX = 26
private const val SKEW = 38
private const val DAMP = 700
private const val INITIAL_BIAS = 72
private const val LETTERS = 26
