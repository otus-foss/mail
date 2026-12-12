package com.otusfoss.mail.core.tracking.domain

/** A known checksum must pass even on authenticated mail and in structured data. */
internal fun checkedCarrier(
    number: String,
    hint: Carrier?,
    trusted: Boolean,
): Carrier? {
    val postal = number.postalCarrier(hint)
    return when {
        PLANZER_NUMBER.matches(number) -> Carrier.Planzer.takeIf { trusted }
        !IDENTIFIER.matches(number) || number.none(Char::isDigit) || number.all { it == number.first() } -> null
        UPS.matches(number) -> Carrier.Ups.takeIf { number.validUps() }
        hint == Carrier.Ups && WAYBILL.matches(number) -> hint.takeIf { number.drop(1).validModTen(UPS_WEIGHTS) }
        postal != null -> postal.takeIf { number.validPostal() }
        number.all(Char::isDigit) -> number.numericCarrier(hint, trusted)
        trusted -> number.uncheckedCarrier(hint)
        else -> null
    }
}

private fun String.uncheckedCarrier(hint: Carrier?): Carrier? =
    if (hint == null) {
        DISTINCT.entries.singleOrNull { it.value.matches(this) }?.key
    } else {
        hint.takeIf { DISTINCT[it]?.matches(this) == true || NAMED[it]?.matches(this) == true }
    }

private fun String.numericCarrier(
    hint: Carrier?,
    trusted: Boolean,
): Carrier? =
    when {
        hint == Carrier.FedEx -> hint.takeIf { validFedEx() }
        hint == Carrier.Usps -> hint.takeIf { validUsps(trusted) }
        hint == Carrier.CanadaPost -> hint.takeIf { length == CANADA_LENGTH && validModTen(GS1_WEIGHTS) }
        hint == Carrier.AustrianPost -> hint.takeIf { AUSTRIAN_PARCEL.matches(this) && validModTen(GS1_WEIGHTS) }
        hint in DHL -> dhlCarrier(trusted)
        trusted -> uncheckedCarrier(hint)
        else -> null
    }

private fun String.dhlCarrier(trusted: Boolean): Carrier? =
    when {
        EXPRESS.matches(this) -> Carrier.DhlExpress.takeIf { validExpress() }
        length == IDENTCODE_LENGTH -> Carrier.Dhl.takeIf { validModTen(IDENTCODE_WEIGHTS) }
        SSCC.matches(this) -> Carrier.Dhl.takeIf { validModTen(GS1_WEIGHTS) }
        trusted && isDhlEcommerce() -> Carrier.Dhl
        else -> null
    }

private fun String.validUps(): Boolean {
    val digits = drop(2).map { if (it.isDigit()) it else ('0' + ((it - 'A' + 2) % DECIMAL)) }
    return digits.joinToString("").validModTen(UPS_WEIGHTS)
}

private fun String.validModTen(weights: String): Boolean {
    val sum = dropLast(1).withIndex().sumOf { (i, c) -> c.digitToInt() * weights[i % 2].digitToInt() }
    return (sum + last().digitToInt()) % DECIMAL == 0
}

private fun String.validFedEx(): Boolean =
    when (length) {
        FEDEX_LENGTH -> validFedExExpress()
        GROUND_LENGTH -> validModTen(GROUND_WEIGHTS)
        SSCC_LENGTH -> startsWith("00") && validModTen(GS1_WEIGHTS)
        else -> false
    }

private fun String.validFedExExpress(): Boolean {
    val sum =
        dropLast(1).reversed().withIndex().sumOf { (i, c) ->
            c.digitToInt() * FEDEX_WEIGHTS[i % FEDEX_WEIGHTS.length].digitToInt()
        }
    return sum % ELEVEN % DECIMAL == last().digitToInt()
}

private fun String.validExpress(): Boolean = dropLast(1).toLong() % EXPRESS_MODULUS == last().digitToInt().toLong()

// Legacy labels can omit the 91 application identifier that the check digit includes.
private fun String.validUsps(trusted: Boolean): Boolean =
    USPS.matches(this) && (
        validModTen(GS1_WEIGHTS) ||
            (trusted && length == LEGACY_LENGTH && "91$this".validModTen(GS1_WEIGHTS))
    )

internal val PLANZER_NUMBER = Regex("""[0-9]{5}\.[0-9]{10}""")
internal val AMAZON_SHIPPING = Regex("(?:DE|UK|FR|IT|ES|A1|[ACF])[0-9]{10}")
private val IDENTIFIER = Regex("[A-Z0-9]{8,30}")
private val UPS = Regex("1Z[A-Z0-9]{15}[0-9]")
private val WAYBILL = Regex("[AHJKTV][0-9]{10}")
private val SSCC = Regex("(?:00)?[0-9]{18}")
private val AUSTRIAN_PARCEL = Regex("10[0-9]{20}")
private val DHL = setOf(Carrier.Dhl, Carrier.DhlExpress)
private val EXPRESS = Regex("[0-9]{10,11}")
private val USPS = Regex("[0-9]{20}|9[1-5][0-9]{20}|9[2-5][0-9]{24}")
private const val FEDEX_WEIGHTS = "137"
private const val UPS_WEIGHTS = "12"
private const val GS1_WEIGHTS = "31"
private const val GROUND_WEIGHTS = "13"
private const val IDENTCODE_WEIGHTS = "49"
private const val DECIMAL = 10
private const val ELEVEN = 11
private const val EXPRESS_MODULUS = 7
private const val FEDEX_LENGTH = 12
private const val GROUND_LENGTH = 15
private const val CANADA_LENGTH = 16
private const val LEGACY_LENGTH = 20
private const val IDENTCODE_LENGTH = 12
private const val SSCC_LENGTH = 18

// These prefixes can identify the carrier when a verified shop omits its name.
private val DISTINCT =
    mapOf(
        Carrier.SwissPost to Regex("9[789][0-9]{16}"),
        Carrier.Quickpac to Regex("44[0-9]{16}"),
        Carrier.DeutschePost to Regex("A0[A-F0-9]{18}"),
        Carrier.Amazon to Regex("TB[ACM][0-9]{12}"),
        Carrier.PostNl to Regex("3S[A-Z0-9]{11}(?:[A-Z0-9]{2})?"),
        Carrier.Posti to Regex("JJFI[0-9]{17}"),
        Carrier.Bpost to Regex("32(?:32|99)[0-9]{20}|3232[0-9]{14}|JJBEA[0-9]{22}|010[0-9]{27}"),
        Carrier.Dhl to Regex("(?:JJD|JVGL|JD(?!Q)|GM)[A-Z0-9]{8,24}"),
        Carrier.Hermes to Regex("H[0-9]{19}"),
        Carrier.Cainiao to Regex("LP[0-9]{12,20}|CN[A-Z0-9]{10,20}"),
        Carrier.YunExpress to Regex("YT[0-9]{16}"),
        Carrier.FourPx to Regex("4PX[A-Z0-9]{12,20}"),
        Carrier.Yanwen to Regex("[A-Z]{2}[0-9]{9}YP|YW[0-9]{10,18}"),
        Carrier.SfExpress to Regex("SF[0-9]{12,15}"),
        Carrier.Cne to Regex("3A5V[0-9]{9}"),
        Carrier.SunYou to Regex("SY(?:[0-9]{11}|[A-Z]{2}[0-9]{9})"),
        Carrier.JtExpress to Regex("JT[0-9]{13}"),
        Carrier.SpeedPak to Regex("E[SE][0-9]{13}[A-Z0-9]{13}"),
    )

// These ranges overlap other carriers. Require a name, a matching tracking link or the carrier's own domain.
private val NAMED =
    mapOf(
        Carrier.Planzer to Regex("[0-9]{16}"),
        Carrier.Amazon to AMAZON_SHIPPING,
        Carrier.Dpd to Regex("[0-9]{14}"),
        Carrier.Gls to Regex("[A-Z0-9]{8}|[0-9]{11,12}"),
        Carrier.Hermes to Regex("[0-9]{14,16}"),
        Carrier.LaPoste to Regex("[A-Z0-9][A-Z][0-9]{11}|[0-9]{14}"),
        Carrier.Chronopost to Regex("[A-Z0-9]{15}"),
        Carrier.Brt to Regex("[0-9]{12}|[0-9]{14,15}|[0-9]{19}"),
        Carrier.PosteItaliane to Regex("[0-9]{12}|2I[A-Z0-9]{12}"),
        Carrier.Correos to Regex("P[A-Z][A-Z0-9]{21}"),
        Carrier.InPost to Regex("[0-9]{24}"),
        Carrier.Evri to Regex("[A-Z0-9]{8}[0-9]{8}"),
        Carrier.Ubi to Regex("AU[0-9]{13}|[0-9]{2,4}[A-Z]{1,3}[0-9]{18}|JDQ[0-9]{18}"),
    )
