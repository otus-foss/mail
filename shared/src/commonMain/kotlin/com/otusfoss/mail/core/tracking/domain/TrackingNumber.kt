package com.otusfoss.mail.core.tracking.domain

/** A known checksum must pass even on authenticated mail and in structured data. */
internal fun checkedCarrier(
    number: String,
    hint: Carrier?,
    trusted: Boolean,
): Carrier? {
    val postal = if (POSTAL.matches(number)) postalCarrier(number) else null
    return when {
        PLANZER_NUMBER.matches(number) -> Carrier.Planzer.takeIf { trusted }
        !IDENTIFIER.matches(number) || number.none(Char::isDigit) || number.all { it == number.first() } -> null
        UPS.matches(number) -> Carrier.Ups.takeIf { number.validUps() }
        postal != null -> postal.takeIf { number.validPostal() }
        number.all(Char::isDigit) -> number.numericCarrier(hint, trusted)
        trusted -> number.uncheckedCarrier(hint)
        else -> null
    }
}

private fun String.uncheckedCarrier(hint: Carrier?): Carrier? =
    UNCHECKED.entries
        .singleOrNull { (carrier, format) ->
            (hint == carrier || (hint == null && carrier != Carrier.Gls)) && format.matches(this)
        }?.key

private fun String.numericCarrier(
    hint: Carrier?,
    trusted: Boolean,
): Carrier? =
    when {
        hint == Carrier.FedEx -> hint.takeIf { length == FEDEX_LENGTH && validFedEx() }
        hint == Carrier.Usps -> hint.takeIf { USPS.matches(this) && validModTen(GS1_WEIGHTS) }
        hint in DHL -> dhlCarrier()
        !trusted -> null
        SWISS.matches(this) && (hint == null || hint == Carrier.SwissPost) -> Carrier.SwissPost
        else -> hint?.takeIf { UNCHECKED[it]?.matches(this) == true }
    }

private fun String.dhlCarrier(): Carrier? =
    when {
        EXPRESS.matches(this) -> Carrier.DhlExpress.takeIf { validExpress() }
        length == IDENTCODE_LENGTH -> Carrier.Dhl.takeIf { validModTen(IDENTCODE_WEIGHTS) }
        isSscc() -> Carrier.Dhl.takeIf { validModTen(GS1_WEIGHTS) }
        else -> null
    }

private fun String.isSscc(): Boolean = length == SSCC_LENGTH || (startsWith("00") && length == SSCC_LENGTH + 2)

private fun String.validUps(): Boolean {
    val digits = drop(2).map { if (it.isDigit()) it else ('0' + ((it - 'A' + 2) % DECIMAL)) }
    return digits.joinToString("").validModTen(UPS_WEIGHTS)
}

private fun String.validModTen(weights: String): Boolean {
    val sum = dropLast(1).withIndex().sumOf { (i, c) -> c.digitToInt() * weights[i % 2].digitToInt() }
    return (sum + last().digitToInt()) % DECIMAL == 0
}

private fun String.validPostal(): Boolean {
    val sum = POSTAL_WEIGHTS.mapIndexed { i, weight -> this[i + 2].digitToInt() * weight.digitToInt() }.sum()
    val digit =
        when (val remainder = ELEVEN - sum % ELEVEN) {
            ELEVEN -> POSTAL_ZERO
            DECIMAL -> 0
            else -> remainder
        }
    return this[POSTAL_WEIGHTS.length + 2].digitToInt() == digit
}

private fun String.validFedEx(): Boolean {
    val sum =
        dropLast(1).reversed().withIndex().sumOf { (i, c) ->
            c.digitToInt() * FEDEX_WEIGHTS[i % FEDEX_WEIGHTS.length].digitToInt()
        }
    return sum % ELEVEN % DECIMAL == last().digitToInt()
}

private fun String.validExpress(): Boolean = dropLast(1).toLong() % EXPRESS_MODULUS == last().digitToInt().toLong()

internal val PLANZER_NUMBER = Regex("""[0-9]{5}\.[0-9]{10}""")
private val IDENTIFIER = Regex("[A-Z0-9]{8,30}")
private val UPS = Regex("1Z[A-Z0-9]{15}[0-9]")
private val POSTAL = Regex("[A-Z]{2}[0-9]{9}[A-Z]{2}")
private val SWISS = Regex("99[0-9]{16}")
private val DHL = setOf(Carrier.Dhl, Carrier.DhlExpress)
private val EXPRESS = Regex("[0-9]{10,11}")
private val USPS = Regex("[0-9]{20}(?:[0-9]{2})?")
private const val POSTAL_WEIGHTS = "86423597"
private const val FEDEX_WEIGHTS = "137"
private const val UPS_WEIGHTS = "12"
private const val GS1_WEIGHTS = "31"
private const val IDENTCODE_WEIGHTS = "49"
private const val POSTAL_ZERO = 5
private const val DECIMAL = 10
private const val ELEVEN = 11
private const val EXPRESS_MODULUS = 7
private const val FEDEX_LENGTH = 12
private const val IDENTCODE_LENGTH = 12
private const val SSCC_LENGTH = 18

private val UNCHECKED =
    mapOf(
        Carrier.Planzer to Regex("[0-9]{16}"),
        Carrier.Dhl to Regex("(?:JJD|JVGL|JD|GM)[A-Z0-9]{8,24}"),
        Carrier.Dpd to Regex("[0-9]{14}"),
        Carrier.Gls to Regex("[A-Z0-9]{8}|[0-9]{11,12}"),
        Carrier.Hermes to Regex("H[0-9]{19}|[0-9]{14,16}"),
        Carrier.Cainiao to Regex("LP[0-9]{12,20}|CN[A-Z0-9]{10,20}"),
        Carrier.YunExpress to Regex("YT[0-9]{16}"),
        Carrier.FourPx to Regex("4PX[A-Z0-9]{12,20}"),
        Carrier.Yanwen to Regex("[A-Z]{2}[0-9]{9}YP|YW[0-9]{10,18}"),
        Carrier.SfExpress to Regex("SF[0-9]{12,15}"),
    )
