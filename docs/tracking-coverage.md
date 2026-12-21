# Package tracking coverage

Mail recognizes 51 carrier and service entries. Some cover only international postal numbers.
A service on this list can still send a message that does not qualify. See the
[sender and message checks](tracking.md#which-messages-qualify).

## Parcel and letter formats

| Region | Services and examples |
| --- | --- |
| Switzerland | [Swiss Post](https://www.post.ch/en/help-and-contact/general-enquiries) uses 18 digits starting with 99 for parcels, 98 for letters or 97 for couriers. [Quickpac](https://quickpac.ch/en/faq) uses 44. Planzer Paket uses a dotted number or 16 digits. |
| Germany and Austria | DHL Identcode, SSCC, parcel and eCommerce IDs, DHL Express, [Deutsche Post](https://www.deutschepost.de/de/hilfe-kundenservice/sendungsverfolgung/briefsendung-verfolgen.html) registered mail and Internetmarke, Hermes and Austrian Post. |
| International couriers | UPS 1Z and waybills, FedEx Express and Ground, [DPD](https://esolutions.dpd.com/dokumente/DPD_Parcel_Label_Specification_2.4_EN.pdf#page=29), GLS and [Amazon Logistics](https://developer-docs.shipping.amazon.com/apis/changelog/pre-launch-announcement-amazon-shipping-tracking-id-format-update-for-uk). |
| Western Europe | La Poste, [Chronopost](https://www.chronopost.fr/fr/livraison/nos-services/suivi-colis), [PostNL](https://developer.postnl.nl/integration-with-postnl/api-overview/send-and-track/barcode-webservice/) 3S, [bpost](https://www.bpost.be/en/faq/what-does-barcode-look-and-where-can-i-find-it), [BRT](https://www.brt.it/it/servizio-clienti/codici-assistenza/), [Poste Italiane](https://www.poste.it/cerca-spedizioni) and Correos. |
| UK and Poland | Royal Mail, [Evri](https://www.evri.com/faqs/receiving-a-parcel/how-do-i-track-my-parcel) and [InPost](https://developers.inpost-group.com/plugins/woocommerce) 24-digit numbers. |
| North America | USPS domestic and international numbers, Canada Post 16-digit and international numbers. |
| China and cross-border commerce | China Post, Cainiao, YunExpress, 4PX, Yanwen, SF Express, [CNE Express](https://www.cne.com/en/track), [UBI Smart Parcel](https://www.ubismartparcel.com/spring-festival/document/eTower_Shipper_API_V8.4.pdf#page=28), [SunYou](https://www.sypost.net/search), [J&T Express](https://www.jtexpress.cn/expressSearch.html) and [SpeedPAK](https://www.orangeconnex.com/tracking). |

The [number checks](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/tracking/domain/TrackingNumber.kt)
cover specific lengths and prefixes. For example, a 14-digit number alone cannot distinguish DPD,
BRT and Hermes. An email from a verified shop can identify the carrier by name or with its tracking link.

[Austrian Post's domestic barcode](https://assets.post.at/-/media/Dokumente/En/Geschaeftlich/Versenden/Paket/Labelling-and-Pre-Advice-Manual-V6-2_ENG.pdf#page=24)
starts with the partner code `10` and has 22 digits, including the check digit.
[La Poste](https://aide.laposte.fr/professionnel/kb/guide/fr/comment-suivre-mon-colis-ou-ma-lettre-OemwXEJNPX/Steps/5990221%2C5946491?t=cc)
also uses 13-character and 14-digit domestic numbers. [Posti](https://api.posti.fi/support-slush-quickstart.html)
in Finland uses `JJFI` followed by 17 digits.

For a [DPD, FedEx or USPS barcode](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/tracking/domain/RoutingBarcode.kt),
Mail keeps the tracking number and drops routing data. A label and a later email with just the number
can then share one conversation. See the [FedEx label guide](https://developer.fedex.com/api/en-in/catalog/open-ship/docs.html),
[Ground changes](https://developer.fedex.com/api/en-bo/announcements/Apr2022-FGEAnnouncements.html)
and [USPS barcode rules](https://pe.usps.com/text/DMM300/204.htm).

## International post

Mail checks the digit in a 13-character [UPU S10 number](https://www.upu.int/UPU/media/upu/files/postalSolutions/programmesAndServices/standards/S10-12.pdf#page=10).
The [last two letters](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/tracking/domain/PostalNumber.kt)
tell Mail who issued it. A number ending in SG opens SingPost even if the destination is Switzerland.
Mail does not guess a different local number after a handover.

| Issuer codes | Postal services |
| --- | --- |
| AT, BE, CH, CZ, DE | Austrian Post, bpost, Swiss Post, Česká pošta, DHL or Deutsche Post |
| ES, FI, FR, GB, IE | Correos, Posti, La Poste or Chronopost, Royal Mail, An Post |
| IT, NL, PL, PT, SE | Poste Italiane, PostNL, Poczta Polska, CTT, PostNord |
| CN, HK, JP, KR, SG, TW | China Post, Hongkong Post, Japan Post, Korea Post, SingPost, Chunghwa Post |
| AU, CA, CF, CV, NZ, US | Australia Post, Canada Post, SOCAPOST, Correios de Cabo Verde, NZ Post, USPS |

For Planzer Paket, J&T Express, SOCAPOST, Posti, Hongkong Post, Korea Post and Chunghwa Post,
copy the number in Read before opening the [carrier's form](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/tracking/domain/Carrier.kt).
Other sites get the number and may ask for a postcode. Mail never supplies an address.
[Quickmail](https://quickmail-ag.ch/de/versenden/qualitaet) describes delivery reports for senders.
We found no public lookup for one letter, so those reports get no tracking action.

## Shops

The [shop list](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/tracking/domain/ShippingSender.kt)
covers 37 domains across Galaxus, Digitec, Brack, Manor, Orell Füssli, MediaMarkt, Interdiscount, Coop,
Migros, IKEA, H&M, Zara, Apple, Zalando, Otto, Amazon, eBay, Etsy, AliExpress, Alibaba, Temu, SHEIN,
Banggood and Geekbuying. Mail checks each From domain and its DMARC result. A shared email provider
or an unlisted country site does not qualify through the brand name alone.

Mail treats [Amazon buyer and seller aliases](https://sellercentral.amazon.com/help/hub/reference/external/G202125900?langue=en-US)
under `marketplace.amazon.*` and [eBay member aliases](https://www.ebay.com/help/policies/member-behaviour-policies/contact-information-policy?id=4262)
under `members.ebay.*` like other unknown senders. Even with a DMARC pass, they need a valid
check digit and cannot join a carrier's conversation.

## What the tests measure

[PublishedPostalNumbersTest](../shared/src/commonTest/kotlin/com/otusfoss/mail/core/tracking/domain/PublishedPostalNumbersTest.kt)
checks examples in the guides above, [Austrian Post's label software](https://www.post.at/-/media/dokumente/de/geschaeftlich/versenden/paket/howtos_plc_de.pdf#page=94),
[Posti's sample labels](https://www.posti.fi/mzj3zpe8qb7p/7ALw6zJJm9PjqTNUYwpmWX/e5d61a255dfa3a16b03ce88040da4e81/posti-lamposiirtotarraosoitekortti-kooste.pdf#page=6),
[Royal Mail's test links](https://www.royalmail.com/royal-mail-you/intellectual-property-rights/linking-our-website)
and [Cainiao's example](https://slw16.global.cainiao.com/?lang=en). A sample that illustrates the
shape of an ID can still fail its check digit. Mail rejects those examples.

[PublicTrackingNumbersTest](../shared/src/commonTest/kotlin/com/otusfoss/mail/core/tracking/domain/PublicTrackingNumbersTest.kt)
uses the [public carrier examples](https://github.com/jkeen/tracking_number_data/tree/03af203a4eb34981fa79b9670b20ab7945a96f2d/couriers)
under their [MIT license](../LICENSES/MIT-tracking_number_data.txt). The nine files cover Amazon,
Canada Post, DHL, DPD, FedEx, S10, UPS, USPS and YunExpress. Each example keeps its original spaces
in a simulated email from a verified shop. The email names the carrier except for S10.
The tests check the exact carrier and the number the user would copy.

On 12 December 2026 the parser at `7629907a` recognized 33 of 113 valid examples.
The expanded parser recognized 113. Both rejected all 58 invalid examples. These examples
helped develop the rules, so the results measure regression coverage. They cannot estimate
the percentage of real packages Mail will recognize.

We also ran one synthetic email per service through the inbox and Read parsers for each of the
37 shop domains and one carrier domain. All 1,938 combinations identified the expected parcel
with an aligned DMARC pass and hid it with a failure. We checked the same notices with only
a tracking button. The 44 services with a number in the URL worked. The seven forms without
a number supplied no parcel. The test used synthetic templates and made no live carrier requests.

In a separate offline check, 6,046 messages from the
[Apache SpamAssassin public corpus](https://spamassassin.apache.org/old/publiccorpus/readme.html)
produced no tracking matches. We gave every message the same simulated verified shop identity
and checked its full body and a 256-character preview, with Dev forwards enabled. This older
collection tests for accidental matches. It has no labels for parcel delivery and cannot measure
how many shipping emails Mail misses. The repository contains none of those emails.

Run the carrier, email and conversation checks from the Mail repository.

```sh
./gradlew :shared:testAndroidHostTest --tests '*tracking.*' --tests '*ParcelMarkupTest' \
  --tests '*TrackingButtonTest' --tests '*RegionalNoticeTest' --tests '*CachedShipmentTest' \
  --tests '*ShipmentGroupsTest'
./gradlew :androidApp:testDebugUnitTest --tests '*Shipment*Test'
```

The tests use fake senders and a local browser substitute. They make no live parcel queries.
