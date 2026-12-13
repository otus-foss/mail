package com.otusfoss.mail.core.tracking.domain

/** Only the parcel number may leave Mail. Some printed barcodes also contain a postcode or a service code. */
internal fun String.parcelNumber(hint: Carrier?): String? =
    when (hint) {
        Carrier.Dpd -> dpdNumber()
        Carrier.FedEx -> FEDEX_ASTRA.part(this) ?: FEDEX_1D.part(this) ?: FEDEX_GROUND.part(this) ?: this
        Carrier.Usps -> USPS_ROUTING.part(this) ?: this
        Carrier.DeutschePost -> REGISTERED_LETTER.part(this) ?: this
        else -> this
    }

private fun Regex.part(barcode: String): String? = matchEntire(barcode)?.groupValues?.get(1)

private fun String.dpdNumber(): String? {
    val number = DPD_LABEL.part(this) ?: DPD_PRINTED.part(this) ?: return this
    // DPD prints an ISO 7064 MOD 37,36 character after either the number or the full routing code.
    val product =
        dropLast(1).fold(RADIX) { previous, digit ->
            val sum = (previous + digit.digitToInt() - 1) % RADIX + 1
            sum * 2 % (RADIX + 1)
        }
    return number.takeIf { last().digitToInt(RADIX) == (RADIX + 1 - product) % RADIX }
}

private const val RADIX = 36
private val DPD_LABEL = Regex("[0-9]{7}([0-9]{14})[0-9]{6}[A-Z0-9]")
private val DPD_PRINTED = Regex("([0-9]{14})[A-Z0-9]")
private val FEDEX_ASTRA = Regex("3[0-9]{15}([0-9]{12})[0-9]{4}")
private val FEDEX_1D = Regex("(?:[0-8][0-9]{19}|96[0-9]{18})00([0-9]{12})")
private val FEDEX_GROUND = Regex("96[0-9]{5}([0-9]{15})")
private val USPS_ROUTING = Regex("420[0-9]{5}(?:[0-9]{4})?(9[1-5][0-9]{20})")
private val REGISTERED_LETTER = Regex("(R[A-Z][0-9]{9}DE)[0-9]{3}")
