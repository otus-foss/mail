package com.otusfoss.mail.core.tracking.domain

/** The browser always gets an address from here. A sender cannot choose its host, path or parameters. */
internal enum class Carrier(
    val label: String,
    private val trackingPage: String,
    domains: String,
    aliases: String = label,
) {
    SwissPost(
        "Swiss Post",
        "www.post.ch/swisspost-tracking?formattedParcelCodes=",
        "post.ch swisspost.ch",
        "Swiss Post|Schweizerische Post|Schweizer Post|Die Post|La Poste Suisse|Posta Svizzera",
    ),
    Planzer(
        "Planzer Paket",
        "www.planzer-paket.ch/de/empfangen/",
        "planzer.ch planzer-paket.ch planzergroup.com",
        "Planzer",
    ),
    Dhl(
        "DHL",
        "www.dhl.de/de/privatkunden/dhl-sendungsverfolgung.html?piececode=",
        "dhl.de dhl.com deutschepost.de",
        "DHL|Deutsche Post",
    ),
    DhlExpress("DHL Express", "www.dhl.com/global-en/home/tracking.html?tracking-id=", "dhlexpress.com"),
    Ups("UPS", "www.ups.com/track?tracknum=", "ups.com", "UPS|United Parcel Service"),
    FedEx("FedEx", "www.fedex.com/fedextrack/?trknbr=", "fedex.com", "FedEx|Federal Express"),
    Dpd("DPD", "tracking.dpd.de/parcelstatus?query=", "dpd.de dpd.com dpd.ch"),
    Gls("GLS", "gls-group.com/DE/de/paketverfolgung?match=", "gls-group.com gls-germany.com gls-pakete.de"),
    Hermes(
        "Hermes",
        "www.myhermes.de/empfangen/sendungsverfolgung/sendungsinformation/#",
        "myhermes.de hermesworld.com",
    ),
    AustrianPost(
        "Austrian Post",
        "www.post.at/s/sendungsdetails?snr=",
        "post.at",
        "Austrian Post|Österreichische Post",
    ),
    LaPoste("La Poste", "www.laposte.fr/outils/suivre-vos-envois?code=", "laposte.fr", "La Poste|Colissimo"),
    RoyalMail("Royal Mail", "www.royalmail.com/track-your-item#/tracking-results/", "royalmail.com"),
    Usps("USPS", "tools.usps.com/go/TrackConfirmAction?tLabels=", "usps.com", "USPS|United States Postal Service"),
    CanadaPost(
        "Canada Post",
        "www.canadapost-postescanada.ca/track-reperage/en#/details/",
        "canadapost.ca canadapost-postescanada.ca",
    ),
    ChinaPost(
        "China Post",
        "www.ems.com.cn/english/tracking?mailNo=",
        "chinapost.com.cn ems.com.cn",
        "China Post|中国邮政|EMS",
    ),
    Cainiao("Cainiao", "global.cainiao.com/detail.htm?mailNoList=", "cainiao.com", "Cainiao|菜鸟"),
    YunExpress("YunExpress", "www.yuntrack.com/Track/Detail?id=", "yunexpress.com yuntrack.com", "Yun ?Express|云途"),
    FourPx("4PX", "track.4px.com/#/result/0/", "4px.com", "4PX|递四方"),
    Yanwen("Yanwen", "track.yw56.com.cn/en/index?nums=", "yw56.com.cn yanwen.com.cn", "Yanwen|燕文"),
    SfExpress(
        "SF Express",
        "www.sf-international.com/sg/en/support/querySupport/waybill?No=",
        "sf-express.com sf-international.com",
        "SF Express|顺丰",
    ),
    ;

    private val names = Regex("""(?i)(?<![a-z0-9])(?:$aliases)(?![a-z0-9])""")
    private val sites = domains.split(' ')

    fun names(text: String): Boolean = names.containsMatchIn(text)

    fun owns(domain: String): Boolean = sites.any { domain == it || domain.endsWith(".$it") }

    fun url(number: String): String {
        // Planzer publishes a lookup form. Its private delivery control links can also change a delivery.
        val query = if (this == Planzer) "" else number
        return "https://$trackingPage$query"
    }
}

internal fun namedCarrier(text: String): Carrier? {
    val named = Carrier.entries.filterTo(mutableSetOf()) { it.names(text) }
    return when {
        named.size == 1 -> named.single()
        named == setOf(Carrier.Dhl, Carrier.DhlExpress) -> Carrier.DhlExpress
        named == setOf(Carrier.SwissPost, Carrier.LaPoste) -> Carrier.SwissPost
        else -> null
    }
}

internal fun postalCarrier(number: String): Carrier? =
    when (number.takeLast(2)) {
        "CH" -> Carrier.SwissPost
        "CN" -> Carrier.ChinaPost
        "DE" -> Carrier.Dhl
        "GB" -> Carrier.RoyalMail
        "US" -> Carrier.Usps
        "CA" -> Carrier.CanadaPost
        "FR" -> Carrier.LaPoste
        "AT" -> Carrier.AustrianPost
        else -> null
    }

internal fun sendingCarrier(domain: String): Carrier? = Carrier.entries.firstOrNull { it.owns(domain) }

internal fun Carrier.agreesWith(other: Carrier): Boolean =
    this == other || (this == Carrier.Dhl && other == Carrier.DhlExpress)

internal fun linkedCarrier(
    link: String,
    number: String,
): Carrier? {
    val host =
        HTTPS
            .find(link)
            ?.groupValues
            ?.get(1)
            ?.lowercase() ?: return null
    return Carrier.entries.firstOrNull { it.owns(host) && link.contains(number, ignoreCase = true) }
}

private val HTTPS = Regex("""(?i)^https://([a-z0-9.-]+)/""")
