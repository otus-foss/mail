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
relay with the token from the platform's `RelayTokenStore` (Android Keystore, iOS Keychain), read
off the main thread and only for that route, or nothing for **Directly**, which fails every fetch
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
