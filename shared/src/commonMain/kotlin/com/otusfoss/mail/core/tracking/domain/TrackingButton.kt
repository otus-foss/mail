package com.otusfoss.mail.core.tracking.domain

/** Accept only links we could have built ourselves. The normal sender and number checks still apply. */
internal fun trackingButton(
    address: String,
    label: String,
): Parcel? {
    if (address.length > TRACKING_URL_LIMIT || label.length > LABEL_LIMIT || !ACTION.matches(label)) return null
    val link = address.replace("&amp;", "&")
    return NUMBER.find(link)?.groupValues?.get(1)?.let { number ->
        Parcel(number, link = link).takeIf {
            Carrier.entries.any { carrier -> carrier.url(number) == link && carrier.url("") != link }
        }
    }
}

internal const val TRACKING_URL_LIMIT = 256
private const val LABEL_LIMIT = 64
private val NUMBER = Regex("""[=/#]([a-zA-Z0-9]{8,30})(?:/details)?$""")
private val ACTION =
    Regex(
        """(?:track(?: (?:my |your |this )?(?:shipment|order|parcel|delivery|package))?|tracking|""" +
            """(?:sendung|paket|lieferung) (?:jetzt )?verfolgen|sendungsverfolgung|paketverfolgung|""" +
            """suivre (?:mon |votre |le )?(?:colis|envoi)|suivi de colis|traccia (?:la spedizione|il pacco)|""" +
            """seguir (?:el |mi )?(?:envío|paquete)|volg (?:je |mijn )?pakket|track & trace|""" +
            """śledź przesyłkę|查看物流|物流追踪|查询物流|追踪包裹)""",
        RegexOption.IGNORE_CASE,
    )
