package com.otusfoss.mail.feature.read.domain

/** Whether [host], from [browserHost], is an IP address, which has no registrable domain. */
internal fun isIpAddress(host: String): Boolean = host.startsWith('[') || endsInNumber(host)

/** Whether the last label of [host] is a number, which makes a browser read all of it as an IPv4 address. */
internal fun endsInNumber(host: String): Boolean {
    val last = host.removeSuffix(".").substringAfterLast('.')
    return last.isNotEmpty() && (last.all { it in '0'..'9' } || HEX_NUMBER.matches(last))
}

/** The four numbers of an IPv4 address, whose last part fills all the bytes the parts before it leave. */
internal fun ipv4(host: String): String? {
    val parts = host.removeSuffix(".").split('.').map(::ipv4Number)
    val numbers = parts.filterNotNull()
    val fits =
        numbers.size == parts.size &&
            numbers.size <= IPV4_BYTES &&
            numbers.dropLast(1).all { it <= BYTE_MAX } &&
            numbers.last() < 1L shl (BYTE_BITS * (IPV4_BYTES - numbers.size + 1))
    return if (fits) dottedQuad(numbers) else null
}

private fun dottedQuad(numbers: List<Long>): String {
    val address =
        numbers.dropLast(1).foldIndexed(numbers.last()) { index, sum, part ->
            sum + (part shl (BYTE_BITS * (IPV4_BYTES - 1 - index)))
        }
    return (IPV4_BYTES - 1 downTo 0).joinToString(".") { "${(address shr (BYTE_BITS * it)) and BYTE_MAX}" }
}

/** A part of an IPv4 address, which `0x` makes hexadecimal and another leading zero octal. */
private fun ipv4Number(part: String): Long? =
    when {
        HEX_NUMBER.matches(part) -> part.drop(2).ifEmpty { "0" }.toLongOrNull(HEX)
        part.any { it !in '0'..'9' } -> null
        part.length > 1 && part.startsWith('0') -> part.toLongOrNull(OCTAL)
        else -> part.toLongOrNull()
    }

private val HEX_NUMBER = Regex("0x[0-9a-f]*")
private const val HEX = 16
private const val OCTAL = 8
private const val IPV4_BYTES = 4
private const val BYTE_BITS = 8
private const val BYTE_MAX = 0xFFL
