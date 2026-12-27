# Package tracking

The Read view shows the parcel on a card above the text: the delivery stage and the estimated
arrival. Tap it to open the tracking number with a copy button, **Open tracking**, and the parcel's
earlier updates. A delivered parcel is only a word until it is tapped. **Open tracking** and the parcel shortcut in the inbox visit the carrier's site.
Some carriers ask you to paste the number into a form. Mail keeps the dot in [Planzer Paket](https://www.planzer-paket.ch/de/empfangen/)
numbers such as `12345.0012345678`.

The stage shows what the email reported when it arrived. Mail recognizes four stages,
from label creation through transit and local delivery to delivery confirmation. If the stage is
unclear, the card says **Parcel** and keeps any estimate. Mail never advances the stage based
on an estimated date or a later message.

## Delivery estimates

The inbox shows the delivery date or range beside the parcel icon, for example **10–12 Dec**.
If there is no estimate, the button says **Track**.
The Read view also shows a time window when the email gives one. Mail reads labelled dates
and the two arrival fields in structured delivery data. It keeps the sender's local clock
times and uses the day and month order chosen in Settings.

When the email says `10 Dec` without a year, Mail shows the day and month and skips the weekday.
It leaves out relative dates such as `tomorrow`, ambiguous dates such as `10/12/2026`,
conflicting dates and estimates on delivered messages. In a
[parcel conversation](#parcel-conversations), the card shows the newest update's estimate on
every page, also on the earlier emails.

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
- Mail looks for reply and forward prefixes in the subject, including Re, AW, TR, Odp, 转发
  and 回复. A carrier can link a new notice to an earlier email with a References header.
  That header alone does not exclude the update.
- Only Android Dev checks forwarded shipments. The forwarder's address must pass the
  same checks as a direct sender. A quoted From address cannot establish trust.
- The inbox uses the subject and preview. A number at the very end of the preview may be cut
  short, so the shortcut waits for evidence that the number ends there. A later part of the
  message may contain a number or an estimate. Mail checks for both as soon as normal prefetch
  or a message open saves the body. Tracking downloads no mail or images.
- Mail checks the plain and HTML bodies and reads [schema.org ParcelDelivery](https://schema.org/ParcelDelivery)
  and Order data in JSON-LD and microdata. Mail reads the carrier, tracking number, tracking link,
  delivery event and expected arrival. It can also read the status of an associated order in
  [Gmail's parcel format](https://developers.google.com/workspace/gmail/markup/reference/parcel-delivery).
  `schemaItems` in `core/messages/data` reads the markup, as it does for
  [booking data](dates.md#booking-data). Two different numbers in one item give no parcel.
- Some shops put the number only in a **Track** button. Mail checks the visible button text
  and requires a link that exactly matches one of its own tracking addresses. This also
  requires a known sender. Mail skips shortened links, marketing redirects and hidden buttons.
- In ordinary text, the number needs a nearby shipment label. Mail checks for other labels such
  as order, invoice and phone. It recognizes phrases in German, English, French, Italian and
  Chinese, among others.
- Mail limits how much of each message it scans. If too many numbers or incomplete message
  parts make identification unreliable, Mail leaves out the shortcut and shows the email as usual.
- Mail checks the digit when it knows how. Other formats require a known shop or carrier.
  Numbers that fit several carriers also need the carrier's name, domain or tracking link.
  Conflicting carriers or different parcel numbers hide the card. See the
  [coverage and test examples](tracking-coverage.md).

## What the checks mean

Mail relies on the receiving server to add its own authentication result first, or to record that a
signed-in user sent the mail, which makes it unconfirmed. A server that does neither can leave a
forged result at the top (see [brand logos](avatars.md#brand-logos)). Mail excludes known
marketplace aliases from shop trust, but other shops can still relay a seller's text. A tracking
line cannot prove a parcel belongs to the recipient.

Both shortcuts use a fixed HTTPS destination. Only letters and digits can enter the URL. A link in the
message can help identify a carrier, but Mail discards the address. The original links in the
message body still work as usual. See [network destinations](network.md).
