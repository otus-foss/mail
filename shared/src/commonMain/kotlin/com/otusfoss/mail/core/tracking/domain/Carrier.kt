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
    Quickpac("Quickpac", "quickpac.ch/de/tracking?identcode=", "quickpac.ch myquickpac.ch"),
    Dhl(
        "DHL",
        "www.dhl.de/de/privatkunden/dhl-sendungsverfolgung.html?piececode=",
        "dhl.de dhl.com dhl.ch dhlparcel.ch",
    ),
    DhlExpress("DHL Express", "www.dhl.com/global-en/home/tracking.html?tracking-id=", "dhlexpress.com"),
    DeutschePost(
        "Deutsche Post",
        "www.deutschepost.de/sendung/simpleQuery.html?form.sendungsnummer=",
        "deutschepost.de",
        "Deutsche Post|Internetmarke",
    ),
    Amazon(
        "Amazon Logistics",
        "track.amazon.com/tracking/",
        "track.amazon.com track.amazon.co.uk track.amazon.fr track.amazon.it track.amazon.es",
        "Amazon (?:Logistics|Shipping|Logistik)|AMZL",
    ),
    Ups("UPS", "www.ups.com/track?tracknum=", "ups.com", "UPS|United Parcel Service"),
    FedEx("FedEx", "www.fedex.com/fedextrack/?trknbr=", "fedex.com", "FedEx|Federal Express"),
    Dpd("DPD", "my.dpd.de/redirect.aspx?action=1&parcelno=", "dpd.de dpd.com dpd.ch"),
    Gls("GLS", "gls-group.com/DE/de/paketverfolgung?match=", "gls-group.com gls-germany.com gls-pakete.de"),
    Hermes(
        "Hermes",
        "www.myhermes.de/empfangen/sendungsverfolgung/sendungsinformation/#",
        "myhermes.de hermesworld.com",
    ),
    AustrianPost(
        "Austrian Post",
        "www.post.at/v2/tnt/sendungsdetails?snr=",
        "post.at",
        "Austrian Post|Österreichische Post",
    ),
    LaPoste("La Poste", "www.laposte.fr/outils/suivre-vos-envois?code=", "laposte.fr", "La Poste|Colissimo"),
    Chronopost(
        "Chronopost",
        "www.chronopost.fr/tracking-no-cms/suivi-page?langue=fr&listeNumerosLT=",
        "chronopost.fr",
    ),
    PostNl("PostNL", "www.postnl.nl/tracktrace/?L=EN&B=", "postnl.nl", "Post ?NL"),
    Bpost("bpost", "track.bpost.cloud/btr/web/#/search?lang=en&itemCode=", "bpost.be track.bpost.cloud"),
    Brt("BRT", "services.brt.it/it/process-code?CD=", "brt.it mybrt.it", "BRT(?:code)?|Bartolini"),
    PosteItaliane("Poste Italiane", "www.poste.it/cerca/index.html#/risultati-spedizioni/", "poste.it"),
    Correos(
        "Correos",
        "www.correos.es/es/es/herramientas/localizador/envios/detalle?tracking-number=",
        "correos.es",
        "Correos(?! Express)",
    ),
    InPost("InPost", "inpost.pl/en/find-parcel?number=", "inpost.pl inpost.co.uk"),
    PocztaPolska(
        "Poczta Polska",
        "emonitoring.poczta-polska.pl/?lang=en&numer=",
        "poczta-polska.pl",
    ),
    CzechPost(
        "Česká pošta",
        "www.postaonline.cz/en/trackandtrace/-/zasilka/cislo?parcelNumbers=",
        "ceskaposta.cz postaonline.cz",
        "Česká pošta|Czech Post",
    ),
    Ctt(
        "CTT",
        "appserver.ctt.pt/CustomerArea/PublicArea_Detail?ObjectCodeInput=",
        "ctt.pt",
        "CTT|Correios de Portugal",
    ),
    PostNord("PostNord", "www.postnord.se/en/our-tools/track-and-trace?shipmentId=", "postnord.se postnord.com"),
    Posti("Posti", "www.posti.fi/en/tracking", "posti.fi"),
    AnPost("An Post", "www.anpost.com/Post-Parcels/Track/History?item=", "anpost.com"),
    Evri("Evri", "www.evri.com/track/parcel/", "evri.com"),
    RoyalMail("Royal Mail", "www.royalmail.com/track-your-item#/tracking-results/", "royalmail.com"),
    Usps("USPS", "tools.usps.com/go/TrackConfirmAction?tLabels=", "usps.com", "USPS|United States Postal Service"),
    CanadaPost(
        "Canada Post",
        "www.canadapost-postescanada.ca/track-reperage/en#/details/",
        "canadapost.ca canadapost-postescanada.ca",
    ),
    CaboVerde("Correios de Cabo Verde", "correios.cv/ferramentas/tracking?tracking-ids=", "correios.cv"),
    Socapost("SOCAPOST", "socapost.cf/", "socapost.cf"),
    AustraliaPost(
        "Australia Post",
        "auspost.com.au/mypost/track/details/",
        "auspost.com.au",
        "Australia Post|AusPost",
    ),
    NewZealandPost("NZ Post", "www.nzpost.co.nz/tools/tracking?trackid=", "nzpost.co.nz", "NZ Post|New Zealand Post"),
    JapanPost(
        "Japan Post",
        "trackings.post.japanpost.jp/services/srv/search/?locale=en&requestNo1=",
        "post.japanpost.jp",
        "Japan Post|日本郵便",
    ),
    KoreaPost(
        "Korea Post",
        "ems.epost.go.kr/front.Tracking01Eng.postal",
        "epost.go.kr koreapost.go.kr",
        "Korea Post|우체국",
    ),
    SingPost("SingPost", "www.singpost.com/track-items?tracknumber=", "singpost.com", "SingPost|Singapore Post"),
    HongkongPost(
        "Hongkong Post",
        "webapp.hongkongpost.hk/en/mail_tracking/index.html",
        "hongkongpost.hk",
        "Hong ?Kong Post|香港郵政|香港邮政",
    ),
    ChunghwaPost(
        "Chunghwa Post",
        "postserv.post.gov.tw/pstmail/main_mail.html?targetTxn=EB500100",
        "post.gov.tw",
        "Chunghwa Post|Taiwan Post|中華郵政",
    ),
    ChinaPost(
        "China Post",
        "www.ems.com.cn/english/tracking?mailNo=",
        "chinapost.com.cn ems.com.cn",
        "China Post|中国邮政",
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
    Cne("CNE Express", "www.cne.com/en/track?no=", "cne.com", "CNE(?: Express)?|递一物流"),
    Ubi(
        "UBI Smart Parcel",
        "shipper.ubismartparcel.com/#/ubi?trackingNos=",
        "ubismartparcel.com",
        "UBI(?: Smart Parcel)?|利通智能包裹",
    ),
    SunYou("SunYou", "www.sypost.net/search?orderNo=", "sypost.net sypost.com", "Sun ?You|顺友物流"),
    JtExpress(
        "J&T Express",
        "www.jtexpress.cn/expressSearch.html",
        "jtexpress.cn jtexpress.com",
        "J ?& ?T(?: Express| International)?|极兔速递",
    ),
    SpeedPak(
        "SpeedPAK",
        "www.orangeconnex.com/tracking?language=en&trackingnumber=",
        "orangeconnex.com",
        "SpeedPAK|Orange ?Connex|橙联",
    ),
    ;

    private val names = Regex("""(?<![a-z0-9])(?:$aliases)(?![a-z0-9])""", RegexOption.IGNORE_CASE)
    private val sites = domains.split(' ')

    fun names(text: String): Boolean = names.containsMatchIn(text)

    fun owns(domain: String): Boolean = sites.any { domain == it || domain.endsWith(".$it") }

    // Some carriers offer only a public form or put delivery controls behind their private links.
    fun url(number: String): String =
        when (this) {
            Planzer, JtExpress, Socapost, Posti, KoreaPost, HongkongPost, ChunghwaPost -> "https://$trackingPage"
            Amazon -> "https://${amazonPage(number)}$number"
            Dhl -> "https://${if (number.isDhlEcommerce()) DhlExpress.trackingPage else trackingPage}$number"
            Evri -> "https://$trackingPage$number/details"
            else -> "https://$trackingPage$number"
        }

    private fun amazonPage(number: String): String =
        when (number.take(2)) {
            "UK", "A1" -> "track.amazon.co.uk/tracking/"
            "IT" -> "track.amazon.it/tracking/"
            "ES" -> "track.amazon.es/tracking/"
            "FR" -> "track.amazon.fr/tracking/"
            else -> trackingPage
        }
}

internal fun namedCarriers(text: String): Set<Carrier> {
    val named = Carrier.entries.filterTo(mutableSetOf()) { it.names(text) }
    return when (named) {
        setOf(Carrier.Dhl, Carrier.DhlExpress) -> setOf(Carrier.DhlExpress)
        setOf(Carrier.SwissPost, Carrier.LaPoste) -> setOf(Carrier.SwissPost)
        else -> named
    }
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

internal fun String.isDhlEcommerce(): Boolean = startsWith("GM") || ECOMMERCE.matches(this)

private val ECOMMERCE = Regex("[0-9]{14}")
