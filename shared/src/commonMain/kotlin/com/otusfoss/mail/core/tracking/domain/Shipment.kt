package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.messages.domain.threadSubject
import com.otusfoss.mail.core.messages.domain.withoutForwardPrefixes

/** One shipment reported in this message. The arrival estimate never advances the stage. */
class Shipment internal constructor(
    val carrier: String,
    val number: String,
    val url: String,
    val stage: DeliveryStage?,
    val expectedArrival: String?,
)

internal data class Parcel(
    val number: String,
    val carrier: String? = null,
    val link: String? = null,
    val status: String? = null,
    val arrival: String? = null,
    val nearby: String? = null,
)

/** The server can cut a preview in the middle of a number, so require a visible boundary after it. */
fun MailMessage.previewShipment(
    junk: Set<String> = emptySet(),
    trackForwards: Boolean = false,
): Shipment? {
    if (location.mailboxRole == MailboxRole.Junk || location.mailboxIds.any(junk::contains)) return null
    val texts = listOf(preview.ifBlank { body })
    return findShipment(sender, subject, texts, preview = true, trackForwards = trackForwards)
}

/** A check digit says nothing about who sent the message. Both entry points need a verified sender. */
internal fun findShipment(
    sender: MailSender?,
    subject: String,
    texts: List<String>,
    parcels: List<Parcel> = emptyList(),
    preview: Boolean = false,
    trackForwards: Boolean = false,
): Shipment? {
    val title = if (trackForwards) subject.withoutForwardPrefixes() else subject.trim()
    if (sender?.isVerified != true || threadSubject(title) != title) return null
    val visible = title.labeledNumbers() + texts.flatMap { it.labeledNumbers(preview) }
    val candidates = parcels + visible
    return candidates.distinctBy { it.number.trackingId() }.singleOrNull()?.let { parcel ->
        parcel.shipment(sender.brandDomain.orEmpty().lowercase(), title, visible.firstOrNull()?.nearby)
    }
}

private fun Parcel.shipment(
    domain: String,
    subject: String,
    context: String?,
): Shipment? {
    val id = number.trackingId()
    val origin = Carrier.entries.firstOrNull { it.owns(domain) }
    val shop = SHOPS.any { domain == it || domain.endsWith(".$it") }
    val named = carrier?.let(::namedCarrier) ?: context?.let(::namedCarrier) ?: namedCarrier(subject.take(CONTEXT))
    val linked = link?.let { linkedCarrier(it, id) }
    val trusted = shop || origin != null
    val match = checkedCarrier(id, named ?: linked ?: origin, trusted) ?: return null
    val agreed = listOfNotNull(named, linked, origin).all { it.agreesWith(match) }
    val stage = reportedStage(status, subject.take(STATUS_LIMIT), context)
    return Shipment(match.label, id, match.url(id), stage, arrival).takeIf { agreed }
}

private fun reportedStage(
    status: String?,
    subject: String,
    context: String?,
): DeliveryStage? {
    val stages = listOfNotNull(status, subject, context).mapNotNull(::deliveryStage).distinct()
    return stages.singleOrNull()
}

private fun Carrier.agreesWith(other: Carrier): Boolean =
    this == other || (this == Carrier.Dhl && other == Carrier.DhlExpress)

private fun linkedCarrier(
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

private fun String.hasEnoughDigits(): Boolean {
    var digits = 0
    for (char in this) if (char in '0'..'9' && ++digits >= MIN_DIGITS) return true
    return false
}

private fun String.trackingId(): String =
    if (PLANZER_NUMBER.matches(this)) this else filterNot { it in " .-" }.uppercase()

private fun String.labeledNumbers(preview: Boolean = false): List<Parcel> {
    val source = take(TEXT_LIMIT)
    if (!source.hasEnoughDigits()) return emptyList()
    val text = source.replace(LINK, " ")
    return CANDIDATE
        .findAll(text)
        .filter { it.value.hasEnoughDigits() }
        .take(MAX_CANDIDATES)
        .mapNotNull { match ->
            if ((preview || length > TEXT_LIMIT) && match.range.last == text.lastIndex) return@mapNotNull null
            val start = match.range.first
            val before = text.substring(maxOf(0, start - CONTEXT), start)
            val after = text.substring(match.range.last + 1, minOf(text.length, match.range.last + 1 + CONTEXT))
            val label = LABEL.findAll(before).lastOrNull()
            val between = label?.let { before.substring(it.range.last + 1) }
            val nearby = between != null && between.length <= MAX_GAP && !OTHER_NUMBER.containsMatchIn(between)
            if (nearby || AFTER.containsMatchIn(after)) {
                Parcel(match.value, status = text.planzerHeading(match), nearby = before + " " + after)
            } else {
                null
            }
        }.toList()
}

private fun String.planzerHeading(match: MatchResult): String? {
    if (!PLANZER_NUMBER.matches(match.value)) return null
    val end = match.range.first
    return PLANZER_HEADING.find(substring(maxOf(0, end - PLANZER_CONTEXT), end))?.value
}

private const val TEXT_LIMIT = 100_000
private const val STATUS_LIMIT = 300
private const val CONTEXT = 100
private const val MAX_GAP = 32
private const val MAX_CANDIDATES = 80
private const val MIN_DIGITS = 4
private val HTTPS = Regex("""(?i)^https://([a-z0-9.-]+)/""")
private val LINK = Regex("""(?i)(?:https?://|www\.)\S+""")

// Planzer puts this heading above the address, well before the tracking number.
private const val PLANZER_CONTEXT = 600
private val PLANZER_HEADING = Regex("""(?i)Ihre Sendung ist unterwegs zu Ihnen""")
private val CANDIDATE =
    Regex(
        """(?i)(?<![a-z0-9])(?:${PLANZER_NUMBER.pattern}|99[. -]\d{2}[. -]\d{6}[. -]\d{8}|1Z(?:[ -]?[a-z0-9]){16}|""" +
            """[a-z]{2} \d{9} [a-z]{2}|[a-z0-9]{8,30})(?![a-z0-9])""",
    )
private const val SHIPMENT =
    """tracking(?:[ -]?(?:number|code|id|no|nummer))?|track your (?:parcel|package|shipment)|""" +
        """shipment|parcel|package|waybill|awb|""" +
        """sendung(?:s[ -]?(?:nummer|nr|verfolgung|code|id))?|paket(?:nummer|nr|verfolgung|id)?|""" +
        """versandnummer|""" +
        """(?:numéro de )?suivi|colis|envoi|spedizione|tracciamento|pacco|seguimiento|rastreio|zending|track & trace"""
private val LABEL = Regex("""(?i)\b(?:$SHIPMENT)\b|运单号|快递单号|物流单号|包裹号|追踪号码""")
private val AFTER = Regex("""(?i)^\s{0,4}(?:is your (?:tracking|shipment)|ist (?:ihre|deine) sendungsnummer)""")
private val OTHER_NUMBER =
    Regex(
        """(?i)\d|\+|order|bestell|invoice|rechnung|referen|telefon|tel\b|phone|mobile|customer|kunden|account|""" +
            """facture|commande|fattura|ordine|订单""",
    )

// These are merchant domains, not shared newsletter, payment or storefront hosts.
private val SHOPS =
    setOf(
        "galaxus.ch",
        "galaxus.de",
        "digitec.ch",
        "brack.ch",
        "zalando.ch",
        "zalando.de",
        "otto.de",
        "amazon.de",
        "amazon.com",
        "amazon.co.uk",
        "amazon.fr",
        "amazon.it",
        "ebay.com",
        "ebay.de",
        "etsy.com",
        "aliexpress.com",
        "alibaba.com",
        "temu.com",
        "shein.com",
        "banggood.com",
        "geekbuying.com",
    )
