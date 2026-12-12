# Package tracking

**Track** in the inbox opens the carrier's site. The Read view shows delivery progress above
the tracking number. Tap **Open tracking** to check the carrier's latest update.
Tap anywhere else on the card to copy the number. For [Planzer Paket](https://www.planzer-paket.ch/de/empfangen/), copy
the number first and paste it into the tracking form. Mail keeps the dot in numbers such as
`12345.0012345678`.

The dots and label show what the email reported when it arrived. Mail recognizes four stages,
from label creation through transit and local delivery to delivery confirmation. If the stage is
unclear, the strip shows only the number and actions. Mail never advances the dots based
on an estimated date or a later message.

## Delivery estimates

The card shows the delivery date and time window stated in that email. Mail reads labelled
dates and the two arrival fields in structured delivery data. It keeps the sender's local clock
times. It leaves out ambiguous dates, conflicting dates and estimates on delivered messages.
Swiping to an earlier email shows the estimate that email gave.

## Parcel conversations

The inbox combines separate verified updates when the account, carrier and tracking number
match. Mail combines different sender domains only when each belongs to a known shop or
carrier. Other verified senders keep their tracking cards and group only within the same
From domain.

The newest update represents the group. Its count includes the earlier emails, which
you can reach by swiping left in Read. Mail leaves existing multi-message threads intact.
Only loaded inbox rows can join a group. A number below the preview can join once the body
is saved. Search, server threads and phone alerts stay unchanged.

Inbox actions apply to every update in the group. In Read, message actions and reporting a
sender as spam apply to the current email. Mute is available for server conversations only.

## Which messages qualify

- Mail requires a [DMARC pass](avatars.md) for the From domain. Spam and replies get no shortcut.
  A one-time code takes priority over tracking.
- Only Android Dev checks forwards with Fwd, FW or WG prefixes. The forwarder's address must
  pass the same checks as a direct sender. A quoted From address cannot establish trust.
- The inbox uses the subject and preview. A number at the very end of the preview may be cut
  short, so the shortcut waits for evidence that the number ends there. When the preview has no
  complete number, likely shipment rows check the body as soon as Mail saves it
  through normal prefetch or a message open. Tracking downloads no mail or images.
- Mail checks the plain and HTML bodies and reads [schema.org ParcelDelivery](https://schema.org/ParcelDelivery)
  and Order data in JSON-LD and microdata. Mail reads the carrier, tracking number, tracking link,
  delivery event and expected arrival. Conflicting numbers hide the strip.
- In ordinary text, the number needs a nearby shipment label. Mail checks for other labels such
  as order, invoice and phone. It recognizes phrases in German, English, French, Italian and
  Chinese, among others.
- Mail checks the digits of UPS 1Z, DHL Express, DHL Identcode, SSCC, FedEx Express, USPS and
  international postal S10 numbers. It maps S10 suffixes for Switzerland, Germany, Austria,
  France, the UK, Canada, the US and China to the issuing postal service.
- Formats without a check digit that Mail can verify also need a known carrier or shop domain.
  These include domestic Swiss Post and Planzer numbers, DPD, GLS, Hermes, some DHL numbers,
  Cainiao, YunExpress, 4PX, Yanwen and SF Express. See the
  [carrier directory](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/tracking/domain/Carrier.kt)
  and [shop list](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/tracking/domain/Shipment.kt).
  The list covers specific formats. Some messages from these senders will have no shortcut.

## What the checks mean

Mail relies on the receiving server to add its own authentication result first. A server that
doesn't do this can leave a forged result at the top. A shop can also relay a seller's text.
A tracking strip cannot prove a parcel belongs to the recipient.

Both shortcuts use a fixed HTTPS destination. Only letters and digits can enter the URL. A link in the
message can help identify a carrier, but Mail discards the address. The original links in the
message body still work as usual. See [network destinations](network.md).
