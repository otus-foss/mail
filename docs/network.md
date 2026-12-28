# Network destinations

This page lists every host the installed app may contact, when it does, and what it sends. It
covers Mail's own code and the core libraries it links. Links to Core point at its `main`
branch. Build-time hosts, such as Gradle and `maven.pkg.github.com`, are out of scope; so are
services the operating system runs on its own.

Android requests the `INTERNET` permission for this
([manifest](../androidApp/src/main/AndroidManifest.xml)), and `ACCESS_NETWORK_STATE` to tell
whether the network is metered or Data Saver is on before it downloads mail ahead or goes on with
an unfinished download of the date model. The nightly
build adds `REQUEST_INSTALL_PACKAGES` for its updater.

| Destination | Contacted | Default | Can be turned off |
| --- | --- | --- | --- |
| The account's JMAP server | Sign-in and all mail work | On | Only by removing the account |
| Fastmail, `api.fastmail.com` and `www.fastmailusercontent.com` | Sign in with Fastmail, and that account's mail work | Off | Not signing in with Fastmail |
| A server's authorization server | Looking for sign-in in the browser at setup; that sign-in, token renewal, and account removal | Off | Signing in with an app password stops all but the look at setup |
| Hosts the user approved at sign-in | API or blob calls the session points there | Off | Not approved means not contacted |
| Remote content in a message | Opening a message that may load it, with Load images through › Directly | Contacts only | Load images › Never |
| Message images, through the image relay | New mail syncing, never opening it, with a relay chosen | Off | Load images through › Directly, or Load images › Never |
| The Otus relay, `relay.otusfoss.com` | Image tunnels from the background prefetch or a tap on Load images; Privacy Pass tokens at random times | Off | Load images through › not Otus relay |
| The user's own relay | Image tunnels from the background prefetch or a tap on Load images; Test connection on a tap | Off | Load images through › not My own relay |
| Sender websites | Inbox avatars | Off | Website icons switch |
| Contact card photo hosts | Avatars of contacts with linked photos | Off | Website icons switch |
| `icons.duckduckgo.com` | Inbox avatars with that source | Off | Icons from, or Website icons |
| The user's Bulwark server | Inbox avatars with that source | Off | Icons from, or Website icons |
| Google, through Play services | Android push with Google chosen | Off | Notifications › Off |
| A UnifiedPush app's server | Android push with that app chosen | Off | Notifications › Off |
| The APNs bridge and Apple | iOS push with Apple Push chosen | Off | Notifications › Off |
| `api.github.com` and GitHub downloads | Nightly app launch and update | Nightly only | No; other builds never check |
| `api.github.com` and `avatars.githubusercontent.com`, for the contributors | Opening Settings › Contributors | Only when opened | Not opening the page |
| GitHub downloads, for the date model | Turning on Find more dates | Off | Find more dates switch |
| A list's one-click unsubscribe address | A tap on Unsubscribe, when no mail can be sent; never for listing | — | Not tapping |
| Links the user taps | Only on a tap, in another app | — | Not tapping |

## The JMAP server

Every account talks to one JMAP server (RFC 8620), at the address typed on the sign-in page.

- **Host:** the server the user typed. A bare host such as `mail.example.org` becomes
  `https://mail.example.org/.well-known/jmap` (section 2.2); a full HTTPS URL is used as the
  session URL. Plain `http://` is refused. There is no DNS SRV or autoconfig lookup. Source:
  [`JmapServerAddress.kt`](https://github.com/otus-foss/core/blob/main/accounts/src/commonMain/kotlin/com/otusfoss/core/accounts/domain/JmapServerAddress.kt).
- **When:** on the sign-in page, half a second after the typed address stops changing and looks
  like a host, a request without credentials asks whether it answers like a JMAP server, without
  following a redirect to another host. Then at
  sign-in, on every inbox, folder, search, read, send, contact, and rule action, when
  [Subscriptions](subscriptions.md) opens or is pulled down, and
  in the background: the Android check about every 15 minutes
  ([`JmapNewMailChecker.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/feature/notifications/data/JmapNewMailChecker.kt)),
  [`OutboxWorker`](../androidApp/src/main/kotlin/com/otusfoss/mail/OutboxWorker.kt) once the network
  is back, push subscription upkeep, and with an image relay chosen
  [`ImagePrefetchWorker`](../androidApp/src/main/kotlin/com/otusfoss/mail/ImagePrefetchWorker.kt) on
  Android and the background refresh on iOS, which find new mail and ask again about queued mail
  right before its images are fetched. On Android, while an alert shows, Mail also asks about the
  alerted mail when it comes on screen and when it finds a change there, to remove the alerts of
  mail read elsewhere. See [JMAP](jmap.md) and [notifications](notifications.md).
- **Sends:** nothing but the request itself on the sign-in page's check. After that, the username
  and password as HTTP Basic on every request, or the access token of a sign-in with a provider
  ([`JmapAuth.kt`](https://github.com/otus-foss/core/blob/main/jmap/src/commonMain/kotlin/com/otusfoss/core/jmap/JmapAuth.kt)),
  plus everything the user does with their mail: reads, changes, sent messages, uploads,
  contacts, Sieve scripts, and push subscriptions with the push endpoint and its keys.
- **Off:** only by removing the account.

### Sign-in with a provider

On Android, account setup also offers sign-in in the user's browser. Core's
[decision 0024](https://github.com/otus-foss/core/blob/main/docs/decisions/0024-provider-sign-in.md)
has the rules.

- **Host:** for Fastmail, the fixed addresses on `api.fastmail.com` in
  [`ProviderDeclaration.kt`](https://github.com/otus-foss/core/blob/main/accounts/src/commonMain/kotlin/com/otusfoss/core/accounts/data/ProviderDeclaration.kt).
  For any other server, the authorization server its metadata names, which may be another host.
- **When:** once a typed server answers like JMAP, Mail reads its OAuth metadata without
  credentials: `/.well-known/oauth-protected-resource`, then `/.well-known/oauth-authorization-server`.
  A tap on **Sign in with** registers the app at that server, except at Fastmail, and opens the
  sign-in page in the browser. After that, Mail asks for tokens once, renews them shortly before they
  end or when the server rejects one, and revokes them when the account is removed or signed in again.
- **Sends:** the name Otus Mail, the redirect address, and the permissions it asks for at
  registration; then the client id with the code and its proof, or with the refresh token. The
  password is typed in the browser, so Mail never sees it.
- **Off:** sign in with a server and an app password.

### Reading mail ahead for its dates

With **Find dates in mail** on, the app reads the text of new mail before any list shows it; see
[reading ahead](dates.md#reading-ahead).

- **When:** in the foreground only, after a list has loaded. **Download mail ahead** › **Never** and
  Data Saver stop it, and the first pass over older mail waits for an unmetered network.
- **Sends:** the JMAP server gets `Email/changes` or `Email/query`, then `Email/get` for envelopes,
  25 mails a request, and `Email/get` for the text parts of those worth reading, 5 a request. When
  such a request fails as one broken mail can make it fail, its mails are asked one by one, with an
  `Email/get` of no mail to check that the server still answers. No other host hears of it.
- **Calendar files:** for mail from a verified sender with a calendar file, the server also gets
  `CalendarEvent/parse` with its blob id, up to five files a request. A ticket's file costs a few
  hundred bytes both ways, measured with seven of them. A mail opened or listed asks the same,
  whatever these settings say, and a file whose server could not be asked is asked about again
  after a later list load and at the next launch; see [calendar files](dates.md#calendar-files).
- **Off:** **Find dates in mail** off. **Download mail ahead** › **Never** stops reading mail ahead,
  not the calendar files of mail already on the device.

What one pass costs one login, measured against the test server with 4,000 bytes of text in each
mail ([`AheadCostTest`](../shared/src/commonTest/kotlin/com/otusfoss/mail/core/dates/data/AheadCostTest.kt)).
The bytes are request and response bodies, without HTTP headers and the session.
While every body fails, a pass sends at most 11 requests. The pass after such an outage sends about
one request more for each mail the outage left [in doubt](dates.md#reading-ahead).

| Pass | Requests | Bytes |
| --- | --- | --- |
| No new mail, after a list loaded | 0 | 0 |
| No new mail, no list loaded since the last pass | 1 | about 330 |
| 10 new mails | 4 | about 50 kB |
| 500 new mails | 121 | about 2.5 MB |
| First pass over 500 mails | 122 | about 2.5 MB |

A pass asks nothing about new mail when the `Email` state the last list load saved is the one it
stands at. Mail that holds no date for certain, such as from an unverified sender, costs its
envelope only. A login more than 500 mails behind reads up to 5,000 changes, in one `Email/changes`
where the server allows it, before it turns to `Email/query`.

### Other hosts the session names

The session's `apiUrl`, `downloadUrl`, and `uploadUrl` may sit on another origin, and the session
URL may redirect. `JmapClient` follows redirects itself, and only to the session URL's origin and to
origins the user approved on the sign-in page. A redirect or `apiUrl` elsewhere stops before anything
is sent there, with or without credentials, and the sign-in page asks first. So a server whose address
redirects to another host offers sign-in in the browser only when that host is typed. At sign-in, a
blob URL on an unapproved origin also stops. Source:
[`JmapClient.kt`](https://github.com/otus-foss/core/blob/main/jmap/src/commonMain/kotlin/com/otusfoss/core/jmap/JmapClient.kt),
[`AccountsState.kt`](https://github.com/otus-foss/core/blob/main/accounts/src/commonMain/kotlin/com/otusfoss/core/accounts/presentation/AccountsState.kt).

Blob downloads from these hosts include attachments, inline `cid:` images
([`CidImages.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/feature/read/data/CidImages.kt)),
the files of a forward or saved draft that moves to another account
([`JmapAttachmentUploads.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/feature/compose/data/JmapAttachmentUploads.kt)),
and contact photos stored as blobs
([`JmapContactAvatarSource.kt`](https://github.com/otus-foss/core/blob/main/avatar/src/commonMain/kotlin/com/otusfoss/core/avatar/JmapContactAvatarSource.kt)).

## Remote content in messages

An HTML message can refer to images, style sheets, and fonts on any host. The message view is a
WebView on Android and a WKWebView on iOS, with scripts, file access, and forms off.

- **Host:** whatever the message's HTML names, always over `https:`. The page's policy upgrades
  `http:` addresses (`upgrade-insecure-requests`), since Android blocks cleartext, so an image on a
  host without HTTPS stays missing.
- **When:** when the message opens and Settings › Privacy & security › **Load images** allows it:
  **In your contacts** (the default) loads them for contacts, people the user wrote to, and
  allowed senders, but only when the user's own server confirmed the sender: its topmost
  `Authentication-Results` field reports a DMARC pass for the From domain, and its `Received` lines
  do not show that a signed-in user sent it (see [brand logos](avatars.md#brand-logos)). Anyone can
  write any From address, so mail that only claims to come from a contact waits for **Show images**.
  **Always**
  loads them for everyone; **Never** for no one. Mail in Spam never loads them. **Show images**
  above the text loads them once. Source:
  [`ReadRules.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/messages/domain/ReadRules.kt),
  [`ReadPages.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/feature/read/presentation/components/ReadPages.kt).
- **Sends:** the device's IP address, the URL (which can identify the recipient and act as a read
  receipt), and the time it was opened. Android sends a User-Agent without the device model or
  build, and iOS one without the device's iOS version. Android turns Safe Browsing off so image
  addresses do not go to Google. Source:
  [`HtmlView.kt`](https://github.com/otus-foss/core/blob/main/designsystem/src/commonMain/kotlin/com/otusfoss/core/designsystem/mail/read/elements/HtmlView.kt),
  [`HtmlView.android.kt`](https://github.com/otus-foss/core/blob/main/designsystem/src/androidMain/kotlin/com/otusfoss/core/designsystem/mail/read/elements/HtmlView.android.kt),
  [`HtmlView.ios.kt`](https://github.com/otus-foss/core/blob/main/designsystem/src/iosMain/kotlin/com/otusfoss/core/designsystem/mail/read/elements/HtmlView.ios.kt).
- **Local network:** on Android the view does not request a web address whose name or IP address is
  in the local network. The view follows redirects and resolves names itself, so a public host that
  redirects there, or a name whose answer changes between the check and the load, still gets through.
  iOS has no check.
- **Off:** Load images › **Never**. A blocked message's content-security policy allows only
  `data:` images, and Android's `blockNetworkLoads` and an iOS content rule list block every
  request beneath it.
- **Relay route:** with Settings › Privacy & security › **Load images through** set to a relay,
  the message view never contacts an image host, or anything else. The rule above still decides
  which messages show images; the route decides how they travel. Images are downloaded in the
  background at sync through the relay, and the view shows them from the device cache under a
  per-render `otus-image:` address that the policy allows beside `data:`, served by
  `shouldInterceptRequest` on Android and a `WKURLSchemeHandler` on iOS, only as JPEG, PNG, GIF,
  WebP, or AVIF, with `blockNetworkLoads` and the content rule list still on. Opening, scrolling,
  or expanding a message only reads the cache and the download states; it never starts, speeds up,
  or retries a download. An image still waiting shows a placeholder that says so and turns into the
  image when its download finishes; a failed one says it is unavailable. The word above the text says
  **Loading images**, **Images will retry later** (after a failed attempt, such as while the
  relay is down), **Some images failed**, or **Images not downloaded**. Only the user's
  tap on that word, or on **Show images** on a blocked message, downloads through the relay at once, after a warning
  that the sender can see when the images are requested; it never falls back to a direct
  connection. `http:` images are never loaded on this route; a tap on one says so. Source:
  [`RelayLook.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/feature/read/presentation/components/RelayLook.kt),
  [`LocalImages.kt`](https://github.com/otus-foss/core/blob/main/designsystem/src/commonMain/kotlin/com/otusfoss/core/designsystem/mail/read/html/LocalImages.kt).

### Through the image relay

With Settings › Privacy & security › **Load images through** set to a relay, the message view
loads nothing from the network; the images come from the device. See [image relay](image-relay.md).

- **When:** a sync finds the mail, never a message opening, scrolling, or expanding. Each Android
  `NewMailWorker` check and each finished Inbox load has `ImagePrefetcher` follow each login's
  `Email` state and queue the new mail the remote images rule allows, read or unread alike: the
  same rule and confirmed-sender check as above, never mail in Spam or Trash or the user's own
  drafts and sent mail, and only mail received after the relay was turned on. Only the background
  scheduler fetches, each message 1 to 15 minutes after it was found, one message at a time, in a
  random host order, with up to two retries within a day, after asking the server again whether
  the message still qualifies. On iOS the scheduler is mostly a timer in the open app; see
  [image relay](image-relay.md#background-limits). Tapping the images word in this mode
  fetches at once through the relay, so the sender sees its timing. Source:
  [`ImagePrefetcher.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/remoteimages/data/ImagePrefetcher.kt),
  [`JmapImageDiscovery.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/remoteimages/data/JmapImageDiscovery.kt).
- **Sends:** the JMAP server gets `Email/changes` and `Email/get` for the new mail's sender, folders,
  `Authentication-Results`, `Received` lines and HTML. The image hosts get only `https` requests
  through the relay,
  so they see the relay's address and the download time, not the device or the open time. There
  is never a direct fallback.
- **Off:** Load images through › **Directly**, which also forgets the queue, or Load images ›
  **Never**. Android's Data Saver and iOS's Low Data Mode hold the downloads; metered networks stop
  at 100 MB a day.

### The relay

The relay is the only host the relay route connects to; the image hosts are reached through it. A
direct route builds no relay client and contacts no relay. Source:
[`ImageRelay.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/app/ImageRelay.kt),
[`RelayTunnels.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/relay/data/RelayTunnels.kt),
[`PrivacyPassTokens.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/relay/data/privacypass/PrivacyPassTokens.kt).

- **Host:** `relay.otusfoss.com` on port 443 with **Otus relay**, or the address saved under
  **My own relay**. Every connection is new TLS to the relay, its certificate checked against the
  system's roots, without session resumption.
- **Tunnels, from the background prefetch:** for each image host connection a scheduled fetch,
  or the **Load images** action in this mode, opens, the app sends `CONNECT host:443` with only `Host` and
  `Proxy-Authorization`: one Privacy Pass token for the Otus relay, the saved token as `Bearer` for
  an own relay, or nothing when none is saved. TLS with the image host then runs inside the tunnel.
  The relay sees the device's IP address, the image host's name, the time, and the bytes each way;
  it never sees the image address, cookies, the images, or mailbox credentials. Tunnels of two
  accounts never share a connection.
- **Privacy Pass tokens, Otus relay only:** on separate connections, the app reads
  `/.well-known/private-token-issuer-directory`, asks `/v1/pow-challenge` for proof-of-work, and
  posts blinded requests to `/v1/token-batch`. The relay sees the device's IP address, the time,
  and how many tokens were asked; blinding keeps it from linking a token to the tunnel that spends
  it. A refill starts at a random time 2 to 30 minutes after the pool fell below 20 tokens, or
  right before a scheduled fetch when the pool is low; only an empty pool, at first use or after
  it ran dry, refills at once. A refused token reads the directory again.
- **Test connection, own relay only:** a tap sends one `GET /healthz` to the typed address over a
  TLS connection of its own, with a `Host` header and nothing else: no token, cookies, or
  credentials. It keeps no cookies or cache and follows no redirect
  ([`RelayHttpHealth.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/relay/data/RelayHttpHealth.kt)).
- **A token goes only to its relay.** The own relay's token is sent only to the origin it was
  saved for. A relay only one person uses gives every image host the same address, and one hosted
  at home gives them the user's own.
- **Off:** Load images through › **Directly**.

Printing on Android renders in a separate WebView with network loads off
([`AndroidMessagePrinter.kt`](../androidApp/src/main/kotlin/com/otusfoss/mail/AndroidMessagePrinter.kt)).

## Avatars

Avatars always try contact photos on the user's own JMAP server. Every other avatar source waits for
Settings › Privacy & security › **Website icons**, which is off by default, also for a contact whose
avatar style is **Website**
([`MailBehavior.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/settings/domain/MailBehavior.kt),
and core's `avatarOptions` in `avatar`).
These requests carry no credentials or cookies, accept only public HTTPS hosts on port 443, and
check every redirect. A sender's website is asked only under an ending of the public part of the
Public Suffix List, and never at `fritz.box`, `speedport.ip`, or `mshome.net`. On Android a name that
resolves into the local network is refused as the request connects, except your Bulwark server's. iOS
cannot check addresses
([`HttpAvatarImageLoader.kt`](https://github.com/otus-foss/core/blob/main/avatar/src/commonMain/kotlin/com/otusfoss/core/avatar/HttpAvatarImageLoader.kt)).
See [website icons](avatars.md#website-icons) and Core's
[avatar guide](https://github.com/otus-foss/core/blob/main/docs/avatar.md).

- **Contact card photos.** With Website icons on, a photo that a JMAP contact card links to by
  URL loads from that URL's host. It learns the device's IP address.
- **Sender websites**, the default icon source. A sender below a hosting suffix of the Public
  Suffix List's private part, such as `name.github.io`, gets initials from every source. Otherwise
  Mail asks the sender's registrable domain, never the exact host: `https://{domain}/` for its page head, then `apple-touch-icon.png`,
  `favicon.png`, and `favicon.ico`
  ([`WebsiteIcons.kt`](https://github.com/otus-foss/core/blob/main/avatar/src/commonMain/kotlin/com/otusfoss/core/avatar/WebsiteIcons.kt),
  [`HttpWebsiteIconSource.kt`](https://github.com/otus-foss/core/blob/main/avatar/src/commonMain/kotlin/com/otusfoss/core/avatar/HttpWebsiteIconSource.kt)).
  The website learns the device's IP address and that its mail was listed. Icons are cached per
  domain, so it sees this at most once per cache period.
- **DuckDuckGo.** `https://icons.duckduckgo.com/ip3/{domain}.ico`. DuckDuckGo receives the domain
  and the device's IP address; sender websites receive nothing.
- **Bulwark.** The address saved in **Icons from**, at `/api/favicon?domain={domain}` and
  `/api/bimi?domain={domain}`. Only that server sees the device; it fetches from DuckDuckGo and
  the sender's BIMI record itself. The address needs a public name and HTTPS on port 443, the server
  may be in your home network, and Otus sends it no credentials.

**Off:** turn Website icons off. Choosing another icon source only changes who is asked.

## Push

Push is off until the user picks a service under Settings › Notifications; until then Android
only runs its background check against the JMAP server. With push on, the JMAP server, not the
app, sends encrypted change notices to the push endpoint. The notices hold account ids and state
strings, never mail. On Android, choosing Off unregisters every account and deletes its server
subscriptions; on iOS it unregisters from APNs and revokes the bridge routes. Source:
[`PushSubscriptions.kt`](https://github.com/otus-foss/core/blob/main/jmap-push/src/commonMain/kotlin/com/otusfoss/core/jmap/push/PushSubscriptions.kt),
[`PushSyncWorker.kt`](../androidApp/src/main/kotlin/com/otusfoss/mail/PushSyncWorker.kt).

- **Google (Android).** The embedded FCM distributor registers through Google Play services on
  the device, with the server's VAPID key from its JMAP session. Google learns that the device
  uses Otus and how often pushes arrive; the JMAP server sends to the Web Push endpoint Google
  issued. Source:
  [`AndroidPushRegistration.kt`](../androidApp/src/main/kotlin/com/otusfoss/mail/AndroidPushRegistration.kt),
  [`MailPushService.kt`](../androidApp/src/main/kotlin/com/otusfoss/mail/MailPushService.kt).
- **UnifiedPush apps (Android).** Mail hands its registration to the chosen app, such as ntfy, on
  the device. That app's server, which the user configured there, receives the encrypted notices
  from the JMAP server. Mail itself contacts no new host.
- **Apple Push (iOS).** The app registers its APNs device token, a random route per login, and a
  key id with the bridge at `OtusPushBridgeURL` in the app's Info.plist, and sends back the secret
  the bridge then pushes to that token, which confirms the route. It polls the bridge for
  verification pushes, renews routes on foreground and background refresh, and revokes them on
  Off or account removal
  ([`ApplePushBridge.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/feature/notifications/data/ApplePushBridge.kt),
  [`ApplePushDelegate.swift`](../iosApp/iosApp/ApplePushDelegate.swift)). The notification
  extension downloads each encrypted notice from the same bridge and deletes it after reading
  ([`NotificationService.swift`](../iosApp/NotificationService/NotificationService.swift)). The
  bridge never receives a login name, password, or decryption key. No bridge is configured by
  default; an empty URL leaves Apple Push unavailable. iOS itself contacts Apple to register for
  APNs. See [Apple push](apple-push.md).
- **The bridge contacts Apple.** `push_bridge/` is a server, not part of the app. It sends a
  silent push with the confirmation secret for each new route, and a generic alert to `api.push.apple.com` or `api.sandbox.push.apple.com` with an opaque message id
  ([`apns.py`](../push_bridge/apns.py)).

## Nightly updates

Only the Android nightly build checks for updates. Other builds never do
([`App.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/app/App.kt)).

- **Host:** `api.github.com`, for
  `/repos/otus-foss/mail/releases?per_page=30`
  ([`GitHubNightlyFeed.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/feature/updates/data/GitHubNightlyFeed.kt)).
  The APK comes from the release asset's `browser_download_url` on `github.com`, which GitHub
  redirects to its download host
  ([`AndroidUpdateInstaller.kt`](../androidApp/src/main/kotlin/com/otusfoss/mail/AndroidUpdateInstaller.kt)).
- **When:** the release list each time Mail comes on screen; the APK only after a tap on
  **Install update**.
- **Sends:** the device's IP address and the HTTP client's default headers. The APK download sends
  `Mozilla/5.0` as its User-Agent, which names no model or Android version. No token, account, or
  installed version leaves the device; the comparison runs locally.
- **Off:** not a setting. Install a non-nightly build. See [nightly builds](nightly.md).

## Contributors

**Settings › Contributors** shows who contributed to Otus, with their GitHub avatars
([`GitHubContributors.kt`](https://github.com/otus-foss/core/blob/main/settings/src/commonMain/kotlin/com/otusfoss/core/settings/data/GitHubContributors.kt)).

- **Host:** `api.github.com`, for `/repos/otus-foss/<repository>/contributors` of `mail`, `calendar`,
  `core`, and `relay-server`, and `avatars.githubusercontent.com` for each person's picture. An answer
  cannot name another host for a picture, and a redirect to another host is not followed.
- **When:** only when the page opens, once per run of the app, and again on **Try again** after a failure.
- **Sends:** the device's IP address and the HTTP client's default headers. No token, account, or setting
  leaves the device.
- **Keeps:** nothing on the device. The people and pictures stay in memory until the app stops.
- **Off:** not a setting. Without opening the page, Mail asks for none of it. **Open GitHub profile** opens
  `github.com` in the browser, like any [link](#links).

## The date model

**Find more dates** in Settings › Mail behavior downloads the [date model](date-model.md), one file
of 13.2 MB.

- **Host:** `github.com`, for a release asset of this repository, which GitHub redirects to its
  download host. The address and the file's SHA-256 are in
  [`PublishedModel.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/datemodel/domain/PublishedModel.kt).
- **When:** once, when the switch is turned on, or Find dates in mail while the switch is on, and
  again when a new version of the app brings a new model. A download that failed is tried again at the
  next start and when the app comes on screen, only on an unmetered network with Data Saver off.
- **Sends:** the device's IP address and the HTTP client's default headers. No mail, account, or
  setting leaves the device; the model runs on it.
- **Off:** **Find more dates**, which is off by default.

## Links

Links in a message, a list's unsubscribe page, and other web addresses open outside the app on a
tap, or from the sheet that a held or misleading link shows first, in whatever app handles them
([`ReadPageBody.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/feature/read/presentation/components/ReadPageBody.kt)).
Mail sends nothing to these hosts itself, except the one-click unsubscribe request below.

## Unsubscribing

A tap on **Unsubscribe**, on an open mail or on the [Subscriptions](subscriptions.md) page, leaves a
list by the first route that works
([`ListUnsubscriber.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/newsletters/data/ListUnsubscriber.kt)).
Mail in Spam shows no Unsubscribe. Listing subscriptions asks only the JMAP server and contacts no
sender; their avatars follow the Website icons switch like everywhere else.

- **By mail.** A list with a `mailto:` address gets one mail through the JMAP server. The list's
  host never sees the device.
  - **Only for a confirmed sender:** the user's server must have reported a DMARC pass for the
    From domain (see [Remote content in messages](#remote-content-in-messages)), and the address
    must be on that domain's registrable domain. At a shared mail provider, such as `gmail.com`, it
    must be the sender's own address. `List-Id` does not count, since the sender writes it. An
    address on the registrable domain of any of the user's own addresses never gets mail.
    When these checks fail, Mail uses the next route below and never sends.
  - **Sends:** one plain mail with the subject `unsubscribe` to the first address before the
    link's `?`, from the address the list reached. The link's subject, body, and further addresses
    are dropped. The mail leaves once the Undo toast closes; the toast does not name the address.
  - **Sent copy:** the mail is filed in Sent like any other. Mail then marks it with the keyword
    `otus-unsubscribe`, and a marked mail does not make its recipient someone the user wrote to for
    remote images. A server that refuses the keyword leaves the copy unmarked, and the list address
    counts.
- **One-click request.** When no mail can be sent and the message has
  `List-Unsubscribe-Post: List-Unsubscribe=One-Click`, Mail sends the HTTPS POST of RFC 8058 itself
  ([`OneClickPost.kt`](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/newsletters/data/OneClickPost.kt)).
  - **Host:** the HTTPS address in the message's `List-Unsubscribe` header, which the sender wrote.
    It must be on port 443 at a public name, without a user or password. Any other address gets
    no request and opens as a web page.
  - **When:** once the Undo toast closes after the tap. Undo sends nothing.
  - **Sends:** the device's IP address, the address itself, which names the recipient and the list,
    the body `List-Unsubscribe=One-Click`, and the HTTP client's default headers. No cookies or
    credentials. Mail follows no redirect and does not read the answer's body.
  - **Not checked:** the DKIM signature RFC 8058 asks senders for. A forged message can therefore
    make the device send this POST, which the user does not see, to any public name on port 443
    with a trusted certificate. On Android a name that resolves into the user's network gets no
    request, which counts as one that did not go through; iOS does not check where a name leads.
- **Web page.** A list with neither route opens its page in another app, like any link. When the
  request does not go through, Mail asks first and opens the page only on Open site.

## Package tracking

[Package tracking](tracking.md) runs on the device. Mail makes no tracking request when it
lists or opens mail. Tap the inbox parcel shortcut or **Open tracking** in Read to open a fixed
[carrier address](../shared/src/commonMain/kotlin/com/otusfoss/mail/core/tracking/domain/Carrier.kt)
with the tracking number. Some [carriers](tracking-coverage.md) open a form without it.
Mail removes routing data such as a postcode from supported barcodes. It builds the address
locally, even when it found the number inside a tracking button. It never follows redirects
to look for a number or contacts a carrier for background updates.

## Keeping this page current

A change that adds a network client, a host, or a new trigger for an existing one updates this
page in the same pull request.
