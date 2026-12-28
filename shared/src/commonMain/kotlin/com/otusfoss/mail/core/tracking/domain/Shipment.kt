package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.core.text.findAllWithOneMatcher
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.messages.domain.notificationSubject

/** One shipment reported in this message. The arrival estimate never advances the stage. */
class Shipment internal constructor(
    val carrier: String,
    val number: String,
    val url: String,
    val stage: DeliveryStage?,
    val expectedArrival: ArrivalEstimate?,
    /** Only known shops and carriers share a group across sender domains. */
    internal val groupingDomain: String?,
)

internal data class Parcel(
    val number: String,
    val carrier: String? = null,
    val link: String? = null,
    val status: String? = null,
    val arrivalFrom: String? = null,
    val arrivalUntil: String? = null,
    val nearby: String? = null,
) {
    // Comparing an arbitrary tracking URL with an equally long ID can make one message expensive to open.
    val bounded: Boolean
        get() =
            number.length <= PRINTED_ID_LIMIT && link.orEmpty().length <= TRACKING_URL_LIMIT &&
                carrier.orEmpty().length <= CONTEXT && status.orEmpty().length <= STATUS_LIMIT &&
                arrivalFrom.orEmpty().length <= DATE_LIMIT && arrivalUntil.orEmpty().length <= DATE_LIMIT
}

/** The server can cut a preview in the middle of a number, so require a visible boundary after it. */
fun MailMessage.previewShipment(
    junk: Set<String> = emptySet(),
    trackForwards: Boolean = false,
): Shipment? {
    if (inJunk(junk)) return null
    val texts = listOf(preview.ifBlank { body })
    return findShipment(sender, subject, texts, preview = true, trackForwards = trackForwards)
}

private fun MailMessage.inJunk(junk: Set<String>): Boolean =
    location.mailboxRole == MailboxRole.Junk || location.mailboxIds.any(junk::contains)

/** Limit body reads to plausible shipment mail. The full parser still checks the sender and number. */
internal fun MailMessage.mayHaveShipment(junk: Set<String>): Boolean {
    if (!sender.isVerified || inJunk(junk) || emailId.isEmpty()) return false
    return sender.knownShipper || LABEL.containsMatchIn(subject) || LABEL.containsMatchIn(preview.take(TEXT_LIMIT))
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
    if (sender?.isVerified != true || parcels.any { !it.bounded }) return null
    return subject.notificationSubject(trackForwards)?.let { title ->
        val visible = title.trackingCandidates() + texts.asSequence().flatMap { it.trackingCandidates(preview) }
        // Stop at the first excess candidate. It could contradict an earlier tracking number.
        val scanned = (parcels.asSequence() + visible).take(MAX_CANDIDATES + 1).toList()
        val candidates = scanned.filterNotNull()
        val domain = sender.brandDomain.orEmpty().lowercase()
        if (scanned.size > MAX_CANDIDATES || candidates.isEmpty()) null else candidates.shipment(domain, title, texts)
    }
}

private fun List<Parcel>.shipment(
    domain: String,
    subject: String,
    texts: List<String>,
): Shipment? {
    val origin = sendingCarrier(domain)
    val hints = carrierHints(subject, origin)
    val numbers = map { it.number.trackingId() }.distinct()
    val hint = hints.firstOrNull() ?: domain.amazonShipping(numbers.first())
    // A shipping label can print the routing barcode and the shorter tracking number together.
    val id = numbers.map { it.parcelNumber(hint) }.distinct().singleOrNull() ?: return null
    val trusted = origin != null || domain.isShop()
    return checkedCarrier(id, hint, trusted)
        ?.takeIf { candidate -> hints.all { it.agreesWith(candidate) } }
        ?.let { match ->
            val stage = reportedStage(subject.take(STATUS_LIMIT))
            val arrival = if (stage == DeliveryStage.Delivered) null else estimate(listOf(subject) + texts)
            Shipment(match.label, id, match.url(id), stage, arrival, groupingDomain = domain.takeUnless { trusted })
        }
}

private fun List<Parcel>.carrierHints(
    subject: String,
    origin: Carrier?,
): Set<Carrier> {
    val labels = mapNotNull { it.carrier } + mapNotNull { it.nearby } + subject.take(CONTEXT)
    val linked = mapNotNull { parcel -> parcel.link?.let { linkedCarrier(it, parcel.number.trackingId()) } }
    return labels.distinct().flatMapTo(mutableSetOf(), ::namedCarriers) + linked + listOfNotNull(origin)
}

private fun String.hasEnoughDigits(): Boolean {
    var digits = 0
    for (char in this) if (char in '0'..'9' && ++digits >= MIN_DIGITS) return true
    return false
}

private fun String.trackingId(): String {
    val printed = trim()
    if (PLANZER_NUMBER.matches(printed)) return printed
    return printed.filterNot { it.isWhitespace() || it == '.' || it == '-' }.uppercase()
}

/** A number without a label yields null but counts against the same limit across all message parts. */
private fun String.trackingCandidates(preview: Boolean = false): Sequence<Parcel?> {
    val source = take(TEXT_LIMIT)
    if (!source.hasEnoughDigits()) return emptySequence()
    val limited = preview || length > TEXT_LIMIT
    val complete =
        if (limited) {
            source
                .trimEnd()
                .removeSuffix("…")
                .removeSuffix("...")
                .trimEnd()
        } else {
            source
        }
    val text = complete.replace(LINK, " ").replace('\u00a0', ' ').replace('\u202f', ' ')
    return CANDIDATE
        .findAllWithOneMatcher(text)
        .filter { it.value.hasEnoughDigits() }
        .map { match ->
            if (limited && match.range.last == text.lastIndex) return@map null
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
        }
}

private fun String.planzerHeading(match: MatchResult): String? {
    if (!PLANZER_NUMBER.matches(match.value)) return null
    val end = match.range.first
    return PLANZER_HEADING.find(substring(maxOf(0, end - PLANZER_CONTEXT), end))?.value
}

private const val TEXT_LIMIT = 100_000
private const val PRINTED_ID_LIMIT = 96
private const val DATE_LIMIT = 64
private const val STATUS_LIMIT = 300
private const val CONTEXT = 100
private const val MAX_GAP = 32
private const val MAX_CANDIDATES = 80
private const val MIN_DIGITS = 4
private val LINK = Regex("""(?i)(?:https?://|www\.)\S+""")

// Planzer puts this heading above the address, well before the tracking number.
private const val PLANZER_CONTEXT = 600
private val PLANZER_HEADING = Regex("""(?i)Ihre Sendung ist unterwegs zu Ihnen""")
private const val SWISS_GROUPS = """(?:9[789]|44)[. -]\d{2}[. -]\d{6}[. -]\d{8}"""
private const val INTERNETMARKE = """A0 [a-f0-9]{4} [a-f0-9]{4}\s{1,3}[a-f0-9]{2} [a-f0-9]{4} [a-f0-9]{4}"""
private const val UPS_GROUPS = """1 ?Z(?:[ -]?[a-z0-9]){16}"""
private const val DPD_GROUPS = """(?:[0-9] ?){14}(?:(?:[0-9] ?){13})?[a-z]"""
private const val DIGIT_GROUPS = """(?:GM |Y ?T |TB[ACM] |JJFI |[AHJKTV] )?[0-9](?: {0,3}[0-9]){7,33}"""
private val CANDIDATE =
    Regex(
        """(?i)(?<![a-z0-9])(?:${PLANZER_NUMBER.pattern}|$SWISS_GROUPS|$INTERNETMARKE|$UPS_GROUPS|""" +
            """[a-z]{2} \d{9} [a-z]{2}|$DPD_GROUPS|$DIGIT_GROUPS|[a-z0-9]{8,30})(?![.-]?[a-z0-9])""",
    )
private const val SHIPMENT =
    """tracking(?:[ -]?(?:number|code|id|no|nummer))?|track your (?:parcel|package|shipment)|""" +
        """shipment|parcel|package|waybill|awb|ems|postal item (?:number|no)|registered mail|""" +
        """sendung(?:s[ -]?(?:nummer|nr|verfolgung(?:snummer)?|code|id))?|paket(?:nummer|nr|verfolgung|id)?|""" +
        """versandnummer|identcode|einschreiben|internetmarke|briefnummer|collonummer|""" +
        """(?:numéro de )?suivi|colis|envoi|spedizione|tracciamento|pacco|brtcode|seguimiento|""" +
        """(?:número|código) de envío|rastreio|zending(?:snummer)?|pakketnummer|track ?& ?trace|""" +
        """numer (?:przesyłki|paczki)|číslo zásilky|försändelse-id|lähetystunnus|código de rastreio"""
private val LABEL =
    Regex(
        """(?<![\p{L}\p{N}_])(?:$SHIPMENT)(?![\p{L}\p{N}_])|""" +
            """运单号|快递单号|物流单号|包裹号|追踪号码|跟踪号|追踪号|""" +
            """郵件編號|郵件號碼|追蹤號碼|お問い合わせ番号|追跡番号|등기번호""",
        RegexOption.IGNORE_CASE,
    )
private val AFTER = Regex("""(?i)^\s{0,4}(?:is your (?:tracking|shipment)|ist (?:ihre|deine) sendungsnummer)""")
private val OTHER_NUMBER =
    Regex(
        """\d|\+|order|bestell|invoice|rechnung|referen|telefon|tel\b|phone|mobile|customer|kunden|account|""" +
            """facture|commande|fattura|ordine|pedido|zamówieni|订单""",
        RegexOption.IGNORE_CASE,
    )
