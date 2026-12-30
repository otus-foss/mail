# Image privacy relay

With **Load images through** set to a relay, Mail downloads the remote images of eligible new mail
in the background when mail syncs, through a blind HTTPS CONNECT relay, and the Read view shows
them from the device with all of its networking off. Opening, scrolling, or expanding a message
never starts, speeds up, or retries a fetch. `ImagePrefetcher` in `core/remoteimages/data` runs
the background fetches; see [network destinations](network.md) for which mail qualifies and what
the fetches send.

## How the pieces connect

`RemoteImageServices` in `app` builds the route once per process. `ImageRelay` reads the route
from the saved Read settings at each fetch: the Otus relay with Privacy Pass tokens, the user's own
relay with the token the platform's `RelayTokenStore` keeps for that relay's origin (Android
Keystore, iOS Keychain), read off the main thread and only for that route, or nothing for
**Directly** and for an own relay whose saved address names no relay, which fail every fetch
untried. The device stores open at start like the others, but the relay clients are built on the
first fetch with a relay route, and the Privacy Pass pool, which then reads its stored tokens, on
the first use of the Otus relay; an own relay never builds it.
`RelayImageFetcher` sends each message's images through `RelayTunnels`, the loopback CONNECT bridge
on the platform's TLS connector and HTTP engine; see [network destinations](network.md#the-relay)
for what the relay sees.

The Otus relay's key mirror is not fetched yet: the token pool checks only the issuer directory's
own rules (at most 3 keys, every key remembered), and skips the mirror rules of the protocol.

Fetched images go to `FileRemoteImageCache`, sealed with the device storage cipher like the other
stores, in `files/remote-images` on Android and `Application Support/remote-images` on iOS; see
[storage](storage.md). A write for a login that is no longer saved keeps nothing. Removing an
account deletes its images before and after its credentials go, and each start deletes the images
of logins no longer saved, which a removal that could not delete a file leaves behind, unless no
login is saved or the list cannot be read. The reader
only reads this cache and the queue through `MessageImages`.

## What it does and what it cannot do

It hides the device's IP address from image hosts, and it separates the download from the moment
the user reads. It does not make remote images private:

- **False opens.** A sender who counts image downloads sees one when the mail arrives, whether or
  not the user ever reads it. The settings say so.
- **Unique URLs.** An image address made for one recipient still tells the sender that this
  recipient's mail client fetched it. The relay hides where from and when it was read, not that.
- **The relay sees metadata.** It sees the device's IP address, the image host's name and port,
  when a tunnel opens, and how many bytes pass. It never sees addresses below the host name,
  headers, or the images, because TLS to the image host runs inside the tunnel. With Privacy Pass
  it cannot tell which user a tunnel belongs to beyond that IP address.
- **Background work has limits.** A device that is asleep, offline, or saving data may not have
  the images when the user opens the mail; see [Background limits](#background-limits).
- **A relay of one's own stands out.** A relay only one person uses gives every sender the same
  address, so senders who compare notes can tell their mail goes to one person, and a relay hosted
  at home shows the user's own address after all.
- **Always still confirms the address.** With the rule on Always, every sender whose mail is not
  in Spam learns that the address receives mail, at about the time it arrived.

The default stays **Directly**, which behaves as before the relay existed.

## Rule and route

Two settings under Settings › Privacy & security › Load remote images, with separate jobs:

- **Load images** is the rule: for which messages remote images load (`RemoteImages`: Always, In
  your contacts, Never; never in Spam). See
  [network destinations](network.md#remote-content-in-messages).
- **Load images through** is the route: how the images the rule allows travel (`ImageRoute` in
  `core/settings/domain`: `Direct`, `OtusRelay`, or `OwnRelay(url)`). One route serves every
  account. See [settings](settings.md#load-images-through).

The rule never changes meaning with the route. Picking a relay offers to switch the rule to Always,
because the relay removes most of what made Always risky; the user may decline.

## Flow

1. **Discovery at sync.** When new mail syncs, Mail lists the remote image addresses of each
   message the rule allows (`remoteImageUrls(html)` in `core/remoteimages/domain`). Read and
   unread mail are treated alike. Only mail received after the relay was turned on is considered,
   so turning it on fetches nothing old. Spam and Trash are skipped.
2. **Queue with jitter.** Each message waits a random time before its images are fetched, and its
   hosts are visited in shuffled order, so arrival order and message layout do not show in the
   relay's timing.
3. **Bridge.** The fetcher's HTTP client sends its requests to an in-process proxy on
   `127.0.0.1`; see [Transport](#transport).
4. **Relay.** The bridge opens one tunnel per connection through the relay to the image host.
5. **Cache.** Each image that passes the [fetching rules](#fetching-rules) is sealed and stored;
   see [Cache](#cache).
6. **Reader.** The message view shows cached images through a local scheme handler
   (`shouldInterceptRequest` on Android, `WKURLSchemeHandler` on iOS) under a custom scheme its
   content-security policy allows, with every network load blocked. Opening, scrolling, or
   expanding a message never starts, speeds up, or retries a fetch.

Mail never falls back to a direct fetch in relay mode. An image that could not be fetched keeps a
placeholder.

## Transport

Android and iOS share one design, behind `RelayTransport` in `core/relay/data`.

- **Loopback CONNECT bridge.** A listener bound to `127.0.0.1` only, on a random port, with a
  random secret per session. The app's Ktor client (OkHttp on Android, Darwin on iOS) uses it as a
  plain HTTP proxy and runs ordinary TLS to the image host through it, so the image host's
  certificate is checked as usual. The bridge refuses connections without the secret where the
  platform can send it, and only tunnels to hosts the session allowed.
- **Fresh TLS per tunnel.** For each tunnel the bridge opens a new TLS 1.3 connection to the relay,
  with session resumption off and the relay's certificate checked normally, sends one `CONNECT
  host:443`, and pipes bytes. No two tunnels, and no tunnel and token request, share a connection
  or a resumed session, so the relay cannot link them by it. One tunnel never serves two accounts.
- **Privacy Pass.** The Otus relay takes one anonymous token per tunnel: token type `0x0002`,
  blind RSA 2048 with SHA-384 and PSS (RFC 9578, RFC 9474). When the pool is empty, Mail fetches
  tokens before opening the tunnel connection so the refill cannot use up the relay's 10 seconds
  for receiving CONNECT. Mail takes a token only after TLS succeeds. Tokens are issued in batches, each
  batch paid for with a proof of work instead of an identity. The app keeps a pool per relay and
  key and refills it below 20 at a random time that no sync decides, on connections apart from
  the tunnels, so issuance and use do not line up. It refuses a key directory with more than three
  keys, so a relay cannot mark users by handing each their own key. The protocol also lets an
  operator publish its keys at a second, independent address for the app to compare; the Otus
  relay does not publish one yet, so for it the three-key rule is the only check today.
- **Static token.** A user's own relay may ask for a fixed secret, sent as
  `Proxy-Authorization: Bearer`. It is a credential and is kept like a login password, tied to the relay it was saved
  for; see [settings](settings.md#load-images-through). `ImageRoute.relayEndpoint(tokens)` in
  `core/relay/domain` turns the route and the saved token into the `RelayEndpoint` the transport
  takes. It sends a token only to the origin it was saved for, and gives no endpoint for an own
  relay whose saved address names no relay, so such a route loads nothing.

## Fetching rules

The fetcher (`RemoteImageFetcher` in `core/remoteimages`) treats every image host as hostile:

- Only `https:` on port 443, always through the relay.
- At most 3 redirects, each checked again by the same rules.
- No cookies, no `Referer`, and fixed generic `User-Agent`, `Accept`, and `Accept-Language`
  headers, the same for every user.
- Byte caps enforced while streaming: 5 MB per image, 8 MB and 32 images per message. The
  decompressed size is capped too.
- The type comes from the file's first bytes, not its headers: JPEG, PNG, GIF, WebP, and AVIF
  only. SVG is refused. An image of more than 50 megapixels is refused before any decode.
- Obvious tracking pixels are skipped, only to save data: the sender may already have counted the
  message from another image.
- Transient failures are retried on later syncs, at most twice within 24 hours.

Remote style sheets, fonts, and CSS backgrounds stay blocked, and link `preconnect` and
`dns-prefetch` hints stay inert, as without the relay.

## Cache

`RemoteImageCache` keeps fetched images in app-private storage, sealed with the device's storage
cipher (Core's `TextCipher`; see [storage](storage.md#encryption)). Entries are keyed by account
and a hash of the image address, so one account never reads another's images. The cache holds at
most 500 MB in total and drops the least recently used images first. Removing an account deletes
its images, and a download that finishes afterwards cannot put them back.

## Budgets

On a metered network the fetcher spends at most 100 MB a day; on Wi-Fi there is no daily limit.
What a budget holds back stays queued.

## Placeholders

Each remote image in an open message has one of the states of `ImageState`: queued, cached,
failed, or not queued (older mail, or mail the rule does not cover). The message view shows a
queued image and a failed one differently, and swaps in a queued image when its fetch finishes,
without the user doing anything and without the view starting any fetch.

## Loading by hand

A message whose images are not there offers to load them (`MessageImages.loadNow`). In relay mode
that fetch also goes through the relay, never directly, and the action warns that the sender sees
its timing: unlike the background fetch, it happens while the user is reading.

## What each party sees

| Party | Directly | Through a relay |
| --- | --- | --- |
| Image host (sender) | Device IP address, full image address, time of opening | Relay's IP address, full image address, time near the mail's arrival |
| Relay | Nothing; not contacted | Device IP address, image host name, time, byte counts; with Privacy Pass, no account or user identity |
| User's mail server | Nothing more than the mail itself | The same |
| Network between device and relay | Image host name (TLS SNI), device IP address | That the device talks to the relay; no image host name |

The relay never sees image addresses, headers, or contents. The image host still sees the image
address, which may be unique to the recipient.

## Background limits

Neither platform promises that images download when mail arrives. The prefetch runs when the
operating system lets Mail run, so a message opened soon after it arrives may still show its
waiting placeholders.

### Mail's own limits

- A sync only finds new mail; it never fetches. Each message found waits a random 1 to 15 minutes,
  and only the scheduler fetches it: the Android worker at its due time, the iOS background refresh,
  or on iOS a timer in the app at its due time. A message a sync finds already overdue, as after
  Doze held the worker back, gets a new random wait instead of running then. Its hosts are fetched
  in a random order, each host's images together, one message after another, never several at
  once. The relay's Privacy Pass tokens are topped up only right before such a scheduled fetch.
- Right before its fetch, each message is asked about again: mail since moved to Spam, Trash, or
  the user's own folders, destroyed, or from a sender the current rule no longer allows is dropped
  unfetched. Drafts, Sent, Scheduled, and outbox mail are never queued.
- An attempt counts before anything downloads, so one cut short by the end of a background task
  still counts, and images it already kept are not fetched again. A write the cache fails counts
  as a failed image.
- An image whose host or relay failed for a passing reason is tried again on a later run, at most
  twice and only within 24 hours of the first attempt, each retry at least 30 minutes times the
  attempts later. A refused image is never retried, and there is never a direct fallback.
- Unmetered networks have no limit. On a metered network a run stops once less than a message's
  8 MB is left of the day's 100 MB, counted per UTC day in every image byte read, kept or not. With
  Android's Data Saver or iOS's Low Data Mode on, a run neither looks for mail nor fetches. A
  message already due then asks again an hour later; one not yet due keeps its time. iOS counts an expensive path, such as cellular, as metered.
- Queued messages go after 7 days, fetched or not. Turning the route back to Directly forgets the
  queue at once but keeps the cached images until the cache's own size limit drops the least
  recently used, so turning the relay on again shows them without a new download.
- Discovery reads at most 1 MB of each message's HTML, a few messages a request; the image tags
  before a cut still count, and a message whose body cannot be read is passed over. When no body
  of a run reads, the fault is likely not the mail's, so the login's state stays for up to three
  runs before that mail is passed over too.
- `MessageImages.retrying` tells the Read view when a failed attempt left images waiting for a
  retry, such as while the relay cannot be reached; their state stays queued.

### Android

- `ImagePrefetchWorker` is one-time WorkManager work, unique by name, with a `CONNECTED` network
  constraint and no foreground service. Each run asks for the next at the earliest due job's time
  with `setInitialDelay`; turning the route to Directly cancels it. Each `NewMailWorker` check
  queues a discovery-only run of the same worker, and each finished foreground sync with a relay
  route finds new mail in the app; neither fetches.
- `NewMailWorker` is periodic work every 15 minutes, the shortest period WorkManager allows, so
  new mail is found at best that often without push. With push, each push wakes the check.
- Doze defers all of this to its maintenance windows, which grow further apart the longer the
  phone lies still, and cuts the network off between them. A job due in 5 minutes can wait hours.
- App standby buckets limit how often jobs run: about every 2 hours in the working set, every
  8 hours when frequent, once a day when rare, and once a day with little time in the restricted
  bucket. Each run gets at most 10 minutes before the system stops it.
- The `CONNECTED` constraint only says a network exists. Whether it is metered, and whether Data
  Saver is on, the run asks `ConnectivityManager` itself, since WorkManager has no Data Saver
  constraint. A force-stopped app runs no work until it is opened again, and some vendors' battery
  savers stop work sooner than stock Android.

### iOS

- Each finished Inbox load finds new mail, as on Android. iOS has no scheduler for a run at a set
  time, so a timer in the app fetches at the next due time while the app stays in memory. iOS
  suspends the app soon after it leaves the screen, and the timer stops with it.
- That timer is the remaining coupling: while Mail is open, a message's images download 1 to 15
  minutes after a sync found it, so a sender can still learn that the app was open around then,
  though not when the message was opened. Most fetches on iOS happen this way.
- In the background the prefetch rides the existing `BGAppRefreshTask` (`…push-refresh`), beside
  the push renewal, for at most 25 seconds; the task's expiration stops it cleanly, the attempt it
  cut short still counts, and the unfinished images stay queued. The task asks to start no earlier than 12 hours later.
- iOS decides whether and when that task runs, from how often the user opens Mail, battery,
  Low Power Mode, and the Background App Refresh setting. It gets about 30 seconds and may not
  run for days, or ever, for an app the user rarely opens or swiped away.
- The notification extension holds no mail credentials and never runs the prefetch, so an Apple
  push does not download images.

## Code

- `core/settings/domain`: `ImageRoute`, `RelayAddress`, and `parseRelayUrl`.
- `core/relay`: the relay client. `domain` holds `RelayEndpoint`, `RelayAuth`, `RelayCredentials`,
  `RelayTokenStore`, and `RelayHealth`; `data` holds `RelayHttp`, `RelayTransport`,
  `RelayHttpHealth`, and the platform token stores.
- `core/remoteimages`: finding image addresses, the fetcher, the cache, and the state of a
  message's images.
- `feature/mailsettings`: the Load images through row, `ImageRouteState`, and the own relay sheet.
