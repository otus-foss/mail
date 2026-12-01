# Image privacy relay

With **Load images through** set to a relay, Mail downloads the remote images of eligible new mail
in the background when mail syncs, through a blind HTTPS CONNECT relay, and the Read view shows
them from the device with all of its networking off. Opening, scrolling, or expanding a message
never starts, speeds up, or retries a fetch. `ImagePrefetcher` in `core/remoteimages/data` runs
the background fetches; see [network destinations](network.md) for which mail qualifies and what
the fetches send.

## Background limits

Neither platform promises that images download when mail arrives. The prefetch runs when the
operating system lets Mail run, so a message opened soon after it arrives may still show its
waiting placeholders.

### Mail's own limits

- Each message waits a random 1 to 15 minutes after a sync found it, and its hosts are fetched in
  a random order, each host's images together. A run fetches only the messages already due, one
  after another, never several at once. A finished foreground sync looks for new mail and fetches
  what is due; it never brings a message forward.
- An image whose host or relay failed for a passing reason is tried again on a later run, at most
  twice and only within 24 hours of the first attempt, each retry at least 30 minutes times the
  attempts later. A refused image is never retried, and there is never a direct fallback.
- Unmetered networks have no limit. On a metered network a run stops once less than a message's
  8 MB is left of the day's 100 MB, counted in fetched image bytes per UTC day. With Data Saver
  on, a run neither looks for mail nor fetches, and asks again an hour later.
- Queued messages go after 7 days, fetched or not. The cache's own size limit drops the least
  recently used images.

### Android

- `ImagePrefetchWorker` is one-time WorkManager work, unique by name, with a `CONNECTED` network
  constraint and no foreground service. Each run asks for the next at the earliest due job's time
  with `setInitialDelay`; turning the route to Directly cancels it. Each `NewMailWorker` check and
  each finished foreground sync with a relay route wakes it.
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

- Foreground syncs run the prefetch the same way as on Android: after each Inbox load finishes,
  and again from a timer at the next due time while the app stays in memory. iOS suspends the app
  soon after it leaves the screen, and the timer stops with it.
- In the background the prefetch rides the existing `BGAppRefreshTask` (`…push-refresh`), beside
  the push renewal, for at most 25 seconds; the task's expiration stops it cleanly, and the
  unfinished messages stay queued. The task asks to start no earlier than 12 hours later.
- iOS decides whether and when that task runs, from how often the user opens Mail, battery,
  Low Power Mode, and the Background App Refresh setting. It gets about 30 seconds and may not
  run for days, or ever, for an app the user rarely opens or swiped away.
- The notification extension holds no mail credentials and never runs the prefetch, so an Apple
  push does not download images.
