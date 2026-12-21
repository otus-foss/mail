package com.otusfoss.mail.core.tracking.domain

/** The last two letters of an S10 number identify the issuer, even after a handover abroad. */
internal fun String.postalCarrier(hint: Carrier?): Carrier? {
    if (!POSTAL.matches(this)) return null
    val issuer = POSTAL_CARRIERS[takeLast(2)]
    return when {
        issuer == Carrier.Dhl && hint == Carrier.DeutschePost -> hint
        issuer == Carrier.LaPoste && hint == Carrier.Chronopost -> hint
        else -> issuer
    }
}

internal fun String.validPostal(): Boolean {
    val sum = POSTAL_WEIGHTS.mapIndexed { i, weight -> this[i + 2].digitToInt() * weight.digitToInt() }.sum()
    val digit =
        when (val remainder = MODULUS - sum % MODULUS) {
            MODULUS -> POSTAL_ZERO
            POSTAL_TEN -> 0
            else -> remainder
        }
    return this[POSTAL_WEIGHTS.length + 2].digitToInt() == digit
}

private const val MODULUS = 11
private const val POSTAL_TEN = 10
private const val POSTAL_ZERO = 5
private const val POSTAL_WEIGHTS = "86423597"
private val POSTAL = Regex("[A-Z]{2}[0-9]{9}[A-Z]{2}")
private val POSTAL_CARRIERS =
    mapOf(
        "AT" to Carrier.AustrianPost,
        "AU" to Carrier.AustraliaPost,
        "BE" to Carrier.Bpost,
        "CA" to Carrier.CanadaPost,
        "CF" to Carrier.Socapost,
        "CH" to Carrier.SwissPost,
        "CN" to Carrier.ChinaPost,
        "CV" to Carrier.CaboVerde,
        "CZ" to Carrier.CzechPost,
        "DE" to Carrier.Dhl,
        "ES" to Carrier.Correos,
        "FI" to Carrier.Posti,
        "FR" to Carrier.LaPoste,
        "GB" to Carrier.RoyalMail,
        "HK" to Carrier.HongkongPost,
        "IE" to Carrier.AnPost,
        "IT" to Carrier.PosteItaliane,
        "JP" to Carrier.JapanPost,
        "KR" to Carrier.KoreaPost,
        "NL" to Carrier.PostNl,
        "NZ" to Carrier.NewZealandPost,
        "PL" to Carrier.PocztaPolska,
        "PT" to Carrier.Ctt,
        "SE" to Carrier.PostNord,
        "SG" to Carrier.SingPost,
        "TW" to Carrier.ChunghwaPost,
        "US" to Carrier.Usps,
    )
