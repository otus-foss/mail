# Notifications

On Android, Mail receives new-mail pushes through Google Play services built into the app, or a
separate UnifiedPush app such as ntfy. It also checks about every 15 minutes. Android needs no
Otus push server; see Core
[decision 0015](https://github.com/otus-foss/core/blob/main/docs/decisions/0015-push-notifications.md).

Apple delivery uses an APNs bridge and an embedded iOS notification extension. See
[Apple push delivery](apple-push.md) for configuration, limits and validation. The sections below
describe Android behavior.

## Instant delivery

Settings › Notifications lists Google Play services when it is installed on the device, followed
by installed UnifiedPush apps. Google delivery needs no extra app or Firebase project setup.
The user chooses the service; periodic checks remain the default until they do. The first run's
Notifications step marks one service as chosen: an installed UnifiedPush app under private
settings, and Google otherwise. Nothing registers until the user taps a service or goes on with
Continue or Allow notifications. Not now, going back, or closing the app leaves periodic checks on.

The embedded distributor is `org.unifiedpush.android:embedded-fcm-distributor:3.1.0`. It uses
Play services on the device and contains no proprietary Google SDK, so the same dependency is
included in every Android build. Devices without Play services retain external distributors
and background checks. No public gateway is configured.

For Google delivery, each login's JMAP session must advertise `urn:ietf:params:jmap:webpush-vapid`
and an `applicationServerKey`, as RFC 9749 specifies. Otus passes that key to the connector.
Servers without it show that Google delivery is unsupported and keep background checks.
A malformed key, failed registration, or unreachable server has its own account status. Settings › Notifications lists an account under **Not instant** only while its status is one of these problems; accounts that are instant or still connecting are not listed.
An account that fails does not prevent another account from registering.

The periodic worker checks signing keys again. A changed key replaces that login's registration
and server subscription. An endpoint callback does not retry a failed registration immediately;
the next scheduled check or explicit selection retries it. This prevents a failed Google
registration from creating a work loop. Choosing a service only saves the choice and schedules
work, so server discovery never holds the settings screen open.

Choosing a service registers each account as its own instance, keyed by login id:

1. The selected service hands `MailPushService` an endpoint URL and Web Push keys.
2. `PushSyncWorker` saves them and asks the account's server to push `EmailDelivery` and `Email`
   changes there, through `PushSubscriptions` from `com.otusfoss.core:jmap-push`. A subscription made with
   other types is replaced, which needs a new verification.
   Each account's server knows the device by an id of its own, made from the account's login id and a
   random secret that stays on the device, so two servers cannot tell that their accounts share a phone.
   Releases that gave every account the same id have their subscriptions replaced at the first start
   after the update, or at a later check for a server that cannot be reached then.
3. The server sends a verification push; the worker sends its code back, and the account shows
   "Instant".
4. Each push tells the open app, through `MailServices.serverChanges`, to reload the folders and,
   while it shows, the inbox, so new mail and read changes from elsewhere show without a pull.
   While Mail is off screen, pushes reload nothing; one reload follows when Mail shows again.
   Each push also requests expedited `NewMailWorker` work. Android can still delay it when
   expedited-work quotas are exhausted. The check below then posts the new mail and
   [removes the alerts](#removing-alerts) of mail handled meanwhile.
   Pushes that arrive during a check queue one more check after it, not one each; a check covers
   every push that arrived before it started.

Push can be off, or fail to reach the device, so the open app also asks each account's server for
its `Email` and `Mailbox` states when Mail comes on screen and every 30 seconds while it stays
there (`ServerStateCheck`). A state that differs from the last check reloads the open pages through
`MailServices.serverChanges`, as a push would, and [removes alerts](#removing-alerts). The check
stops while Mail is off screen.

The UnifiedPush connector decrypts pushes from either service. A push holds only account ids
and state strings, never mail, so the push app and its server see encrypted change notices only.
Each account registers with the label "Otus Mail", which the push app shows in its list, so the
push app never sees an account name. A server that
refuses push subscriptions shows "The server can't push" and keeps the 15-minute check.
Choosing Off unregisters every account and deletes its server subscription. The periodic run
renews subscriptions before they expire and registers accounts added later.

## Background check

`NewMailWorker` runs about every 15 minutes while the device has a network. Android can stretch
the period in Doze and app standby, so this is not real time. The app schedules the work when it
starts and keeps an existing schedule. WorkManager starts on demand from `OtusMailApplication`.

Each run calls `JmapNewMailChecker`:

- The first run for a login only saves its current Email state, so old mail never notifies.
- Later runs read `Email/changes` since the saved state (RFC 8620, section 5.2), in pages
  of 5,000 changes, and fetch at most the 50 newest created messages. A server that refuses such a
  page is asked for 100 at a time. A login more than 50,000 changes behind, or whose pages take more
  than a minute, starts again from now, like one whose state the server forgot. A page counts as at
  least 100 changes, so a server that sends fewer is asked at most 500 times.
- Phone rules (Settings › Rules › On this phone) decide each unread message's alert first: the
  first matching Notify rule sets its level, Never drops it, and Quietly and With priority post
  on the `new_mail_quiet` and `new_mail_priority` channels. Mail in Sent, Drafts, Scheduled,
  Spam, and Trash never alerts. The rules come from the device's kept copy, so the check needs no
  extra request. Without a matching rule, the inbox rule below applies.
- A message notifies when it is in a mailbox with the `inbox` role and has neither `$seen` nor
  `$draft`.
- A message whose alert is still showing and that `Email/changes` lists is fetched again, and its
  alert [removed](#removing-alerts) once the message is handled.
- Each login posts and saves as soon as it is read, so a slow server holds back only its own
  alerts.
- The new state is saved after the notifications are posted. A login that fails keeps its old
  state, so the next run reports its mail. When the server answers `cannotCalculateChanges`, or no
  state is saved, the login starts again from the current state without notifying, and every
  showing alert of that login is checked again.

Each run also checks the [reminders](reminders.md#notifications) that are due.

`MailStateStore` keeps the states in app-private preferences, keyed by login id.

## Removing alerts

An alert goes once its message is read, moved out of the inbox, or deleted, on another device or in
Mail. A message that a phone rule alerted from another folder keeps its alert while it is unread and
the rule still speaks for it. The account's summary goes with its last alert. The summary says only
"New mail", so it never needs correcting. Removing posts nothing, so nothing sounds, and Mail never
posts an alert again because its message changed, such as one marked unread again.
At most 20 mail alerts show, since Android drops without a word what an app posts past its own
limit. To make room, the oldest alert of the account with the most goes, and one of a reminder or a
code only when no other is left.

The alert of a [reminder](reminders.md#notifications) stays when its mail is only read, since that mail
was often read long ago. It goes once the user opens the mail here, the mail is deleted, or it leaves
the inbox it was in when it came back. Each check asks for that mail while such an alert shows.

| What happens | How Mail learns it | Extra requests |
| --- | --- | --- |
| Mail marks or moves the message and the server takes it | The change itself says read or out of the inbox (`clearChanged`) | None |
| A push or the background check | `Email/changes`, then `Email/get` of the alerted mail it lists | Part of that check |
| Mail comes on screen | `Email/get` of every alerted message (`clearHandled`) | One per account with alerts |
| Mail on screen finds a change, every 30 seconds | Same | One per account with alerts |

With no alert showing, none of these makes an extra request. Coming on screen leaves the background
check's saved states alone, so the next check still reads the same changes.

A change made in Mail that waits for the server, such as one made offline, keeps the alert until the
server has it, and a change the server refuses keeps it. The alert's own buttons differ: they remove
their alert at once and bring it back when the change fails; see [Buttons](#buttons). A move out of
a folder other than the inbox is left to the next check.

What a change of read state on another device wakes, by push route:

| Route | Asks the server to push | Message read elsewhere |
| --- | --- | --- |
| Google through Play services | `EmailDelivery`, `Email` | The keyword changes the `Email` state, so a push runs the check |
| A UnifiedPush app, such as ntfy | `EmailDelivery`, `Email` | Same as Google |
| Off, or a server that cannot push | Nothing | The next background check, or opening Mail |
| Apple Push (iOS) | `EmailDelivery` | Nothing. The alert says only "New mail", names no message, and stays until dismissed or tapped |

A push holds only state strings, so it cannot say which message changed. Android can delay the
expedited check once the app's quota is used up, and can stretch the background check in Doze.

## What the user sees

`MailNotifications` posts one notification per message on the "New mail" channel: the sender as
the title, the subject as the text, and the subject and preview when expanded. Messages are
grouped by account with a summary that says only "New mail". No alert names its account;
the header shows only the app name and time. Settings › Notifications › **Previews** › **All mail** decides
what they show, in a `ChoiceSheet` that applies a choice at once, saved by
`AndroidNotificationPreviewStore`:

- **Use device setting**, the default, posts them with `VISIBILITY_PRIVATE` and a public version
  that says only "New mail". Unlocked, the alert shows the sender and subject. On the lock screen,
  Android's own notification setting decides: it shows the alert in full, shows the public
  version, or shows nothing.
- **New mail only** shows only "New mail", locked or unlocked, without the sender, subject,
  or preview.

An alert posted while the device is locked writes a [one-time code](codes.md) as dots, one for each
letter or digit, wherever the alert shows it: title, subject and preview, and so the lines of a group
too. **Copy code** stays and asks for the unlock. Unlocked, or without a lock, the alert shows the
code. Mail decides when it posts the alert, so one posted before the lock keeps the code visible as
far as Android's setting shows the alert, and one posted while locked keeps its dots after the
unlock until Mail posts it again.

**Accounts and addresses** opens a page that overrides the choice for one login's mail, or for
that login's mail sent to one of its addresses. Mail counts as sent to an address when To or Cc
names it, or when the topmost `Delivered-To` or `X-Original-To` header does, which covers Bcc and
list mail. A [reminder's](reminders.md#notifications) alert reads the same headers. Offline it
reads the device's copy, which lacks them, and then counts as sent to any address, so every choice
that hides applies. A wildcard identity such as `*@example.org` covers every address of its domain that has
no choice of its own. The sheet of such an address says **Same as \*@example.org** while the
wildcard has a choice, and **Same as account** otherwise. Its row on the Notifications page says how many have a setting of their own,
and says nothing while none do.

`PreviewChoices` keys an address's choice by login id and address, and only that login's mail
reads it. The sender writes To and Cc, so a choice for one account's address must not reach mail
another account receives, and one address under two accounts has a choice in each. Each recipient
of a message counts with its login's choice for that address, or else the login's choice, which
falls back to the choice for all mail. The more private one wins, so naming a "Use device setting"
address cannot reveal mail of an account set to "New mail only".

The earlier choices carry over: Always and When unlocked become Use device setting, Never becomes
New mail only. Address choices saved before they were kept per login stay under their old
`address:` keys. Until the app has loaded the accounts, they count only when they say New mail
only. Once every account's addresses are known, each moves to every login that lists the address, and choices no
login lists are dropped.

Apple alerts never show message content, so iOS has no Previews setting.
On iOS a tap opens the app; opening the message itself is not built there yet.

### Opening the message

Tapping a message's alert opens that message; tapping an account's summary opens Mail. The alert
carries its login id and Email id to `AlertOpenActivity`, which hands them to `MailRequests` and
then brings Mail forward. That activity is not exported, so other apps cannot open a message, start
a reply, or clear an alert; `MainActivity`, which they can reach for `mailto:` links, ignores alert
extras. Mail runs as one activity (`singleTask`), so an open Mail comes to the front and takes the
request in place, and a closed one takes it once it starts. A recreated activity, or an intent the recent apps list
gives back, does not open the message again.

The Inbox then shows its own mail, without a folder pill's, and loads again. The row that lists
the message, alone or in its conversation, opens as a tap would, so Mark read on open applies.
When the Inbox's filters hide the message, they come off.
When "Show mail from" hides the message's account, the pages show that account. A message that
left the inbox or was deleted since the alert, on this device or another, is not listed any more,
so a toast says so and the Inbox stays. An Inbox that could not load shows its own notice instead,
since the message may still be there. An alert for mail in another folder, which only a phone rule
can cause, does not open its message yet: the Inbox does not list it.

### Buttons

An alert that shows its message offers up to three buttons. A "New mail only" alert and the
locked version of an alert offer none, because the user cannot see which message they would
change. A device set to show full alerts on its lock screen shows the buttons there too, so every
button that changes mail asks the user to unlock first (`setAuthenticationRequired`, Android 12
and later). Android 11 and older cannot ask, so `AlertActionReceiver` ignores the press while the
phone is locked: the alert stays, and the button works once the user unlocks. Settings › Notifications › **Buttons** › **Alert buttons** picks them and their order
in the same `OrderedChoiceSheet` the Quick views use; see [settings](settings.md#kinds-of-setting). The
choice is `MailBehavior.notificationActions`, saved with the other behavior settings under
`notification_actions`. The default is **Delete**, **Archive**, **Mark read**, in that order.
Taking every button out leaves alerts without buttons.

The sheet offers every action that can run from an alert without seeing the message:

| Button | `MailAction` | What it does | The account needs |
| --- | --- | --- | --- |
| Delete | `Trash` | Moves the email out of every mailbox into Trash, as the list's Delete does | A `trash` mailbox |
| Archive | `Archive` | Moves the email out of its inboxes into Archive, keeping its other mailboxes | An `archive` mailbox |
| Mark read | `Read` | Adds `$seen` | Nothing |
| Flag | `Flag` | Adds `$flagged` | Nothing |
| Spam | `Spam` | Moves the email out of every mailbox into Spam, as the list's Spam does | A `junk` mailbox |
| Mute | `Mute` | Mutes the email's conversation, so its next mail brings no alert. It marks every email of the thread, or the email alone while the server cannot list them | Nothing |
| Reply | `Reply` | Opens Mail on a reply to the message | Submission (RFC 8621, section 7) |

Mark unread is left out, since alerts are about unread mail. Reply all, Forward, Move, and
Read later need the message or a folder choice on screen, so they are left out too.

`alertButtons` in the inbox's shared action model (`presentation/actions/AlertButtons.kt`) resolves
the choice for each alert: it keeps the chosen
actions an alert can run, drops those the message's account cannot run, keeps the user's order,
and stops at three. It does not fill a dropped button's place with another. `JmapNewMailChecker`
already reads the account's mailbox roles to find its inboxes, so each `NewMail` carries those
roles and whether the account may use submission. An account without an Archive folder never shows
Archive, rather than a button that fails.

Every button but Reply acts without opening Mail: `AlertActionReceiver` queues expedited
`AlertActionWorker` work for when the device has a network, waits until it is saved, and then
removes the alert, and the account's summary with its last alert. The worker runs `runAlertButton` from the same shared file,
which calls the by-id changes of `EmailWriter` (`Email/set`, RFC 8621, section 4.6). A button's
label is its action's own label, the one the bar shows; Android keeps only the intents, the worker,
and the semantic actions. Delete, Archive, and Spam first read the account's mailbox roles with
`Mailbox/get`. Like the list's own marks and moves, each change goes into the device's copy at
once and waits in the change queue when the server cannot be reached. A refused change tries again,
up to five runs in all, unless the account was removed, which ends the change at once and leaves
no alert. When the last run fails too, the alert comes back with the same buttons, alerting again,
and says which button failed, such as "Archive didn't work", in the header. Delete and Spam only
move the email, never destroy it, so it can be restored from Trash or Spam; alerts have no Undo
button.

A press that cannot be saved, as on a full disk, keeps the alert, which comes back the same way and
says which button failed.

Each button carries its alert for that, as `NewMail.encoded` writes it. WorkManager takes 10,240
bytes and throws above that, so the sender is cut to 100 characters, the subject to 300 and the
preview to 400, and a list of more than 500 characters of addresses is left out.
`NewMail.recipientsPartial` records the last, and previews then count every address choice that hides,
so an alert that comes back is never more open than the first one.

Reply opens Mail as tapping the alert does, with `MailRequests.reply` instead of `openMessage`.
The Inbox finds the message's row, loads the named mail with its full body, and opens a reply to it
on the compose page, also where the row stands for a newer mail of the conversation. When that mail
cannot be loaded, the conversation opens instead. The alert goes once Mail takes the request, since
Android keeps an alert after a button that
opens an app.

An alert about mail with a one-time code offers **Copy code**, as the setting's description says;
see [one-time codes](codes.md). Android 10 and later show it as a chip under the message, in the row
the system uses for its own suggestions such as Open link, so it takes none of the three buttons'
places. It is a contextual action (`setContextual`), and such an alert turns the system's own
suggestions off (`setAllowSystemGeneratedContextualActions`), so the code is offered once. A chip's
icon is not tinted, so Core's `otus_mail_alert_copy_code` takes its color from the device's light or
dark setting. Android 9 and older have no chips and show Copy code as the first button, before the
first two chosen ones. `JmapNewMailChecker` finds the code in the subject and the preview and keeps
it in `NewMail.code`. Copy code is no `MailAction`: `AlertActionReceiver` puts the code on the
clipboard at once, marked sensitive so Android 13 and later leave it out of their copy preview, then
removes the alert and queues Mark read like the Mark read button. Copy code already marks the
message read, so an alert with a code has no Mark read button. Like the buttons, Copy code asks to
unlock on a lock screen, and alerts that hide their message have none. A
[reminder's](reminders.md#notifications) alert offers a code the same way, from the subject and the
preview; the user's own draft gives none. Both are built with `readForAlert`, which first cuts the
sender, the subject and the preview to 1,000 characters each, so a hostile mail does not hold alerts
up. The addresses stay whole until the alert is posted, so previews chosen per address and the phone
rules read every one of them.

The alert of a code that says how long it works goes when the code ends, also when it hides its
message. `toNewMail` reads the lifetime from the preview. When the preview has none,
`AlertCodeLifetimes` reads the text of those mails alone, at most 16 KB of a plain part and 64 KB
of an HTML part, whose styling comes before its words, and waits up to two seconds. After that the
alert goes without an end. A code whose end nothing names is offered for a day from the mail's
arrival, as in a list, and a check that finds such mail later, as after the phone was off, treats
its code as ended. A reminder's alert takes the lifetime from the preview and else from the mail's
saved record ([dates](dates.md)). `NewMail.codeExpiresAt` carries the end, and
`MailNotifications` sets it as the notification's timeout. Android reports a timed-out alert the
same way as a swiped one, and `AlertActionReceiver` then removes the account's summary if it was
the last alert, never the mail's own alert, which a reminder may have posted again meanwhile. Up to
Android 14 a timeout is a system alarm that outlives a re-post without one, so a reminder's alert,
and an alert that comes back after a failed button, take a ten-year timeout when they have no end of
their own, which replaces the old alarm. Android 7 has no timeout, so its alert stays. A Copy code pressed after the end
copies nothing, marks the message read, and removes the alert. A check that finds mail after its
code ended posts the alert without Copy code, with Mark read if chosen, and without system
suggestions. While **Find dates in mail** is off, alerts get no end and Copy code always copies.
An alert posted while the setting was on keeps its timeout.

Posting and clearing share one lock, so a timeout or a swipe that lands while a check posts waits
for it, and the summary is judged by what is really shown. The wait can be as long as a post, so
nobody posts or clears on the main thread. Shared code moves to `MailServices.io`, and
`AlertActionReceiver` and `AlertOpenActivity` hand the clear to a background scope. The receiver
still puts a code on the clipboard on the main thread.

The buttons also name their meaning to Android, for watches and cars: `SEMANTIC_ACTION_DELETE`,
`SEMANTIC_ACTION_ARCHIVE`, and `SEMANTIC_ACTION_MARK_AS_READ`. Reply names none, because
`SEMANTIC_ACTION_REPLY` promises an inline reply and this one opens the composer.

Removing an account clears its alerts once its credentials are gone, and stops its pushes while
they still exist; see `DeviceAccountData`.

On Android 13 and later, the app asks for the notification permission at launch when an account
is saved. Without it, the check still runs and saves state but posts nothing.

## Not built yet

- Removing an Apple alert for mail read elsewhere. The APNs payload names no message, and without
  Apple's notification filtering entitlement a push for a read would show an alert of its own.
- Opening the tapped message and the alert buttons on iOS. Apple alerts would need the ids in the
  APNs payload, a notification category per set of chosen buttons, built with the same
  `alertButtons`, and the app's `UNUserNotificationCenter` delegate handing them to `MailRequests`
  and `EmailWriter`.
- Undo for Delete and Spam from an alert. The email can be restored from Trash or Spam.
- Telling the user why a button's change failed. The alert that comes back names the button only.
- A device test of Google delivery against a server advertising RFC 9749, including Doze, key
  rotation, and measured delivery delay.
- A device test of instant delivery with ntfy and Stalwart, with measured delay and battery use.
- User-configured gateways for servers without VAPID. Google delivery does not support those
  servers in this implementation.
- Showing when the last push arrived, and a button that sends a test notification.
- A notification icon from the design system; the system mail icon stands in.
- iOS background checks.

## Validation

`NotificationActionsTest` checks the default buttons, the limit of three, that actions an account
cannot run are dropped and the rest keep their order, that no choice gives no buttons, and saving
the choice. `AlertActionsTest` checks that tapping an alert names its message and a summary names
none, that only alerts that show the message have buttons, that they are the chosen ones the account
can run, that Reply opens Mail on a reply, that every button but Reply asks to unlock, that a button
clears its alert and queues the change, that a failed change brings the alert back saying so, as
does a press that cannot be saved, and that a change for a removed account stops without one.
`AlertButtonLockTest` checks that on Android 11 a button on a locked phone keeps its alert and queues nothing, that it acts once unlocked, and
that Android 12 and later never check the lock. `AlertButtonSizeTest` checks that every button of
a mail with a thousand recipients and endless words queues its change, that the change is saved
before the alert goes, and that the alert that comes back stays hidden where an address hides it.
`AlertCopyTest` checks that a code is a chip beside
all three chosen buttons, with an icon that names Mail's package and without system suggestions,
that mail without a code and alerts that hide the message have no chip, that Android 9 shows Copy
code as the first of three buttons, and that a press copies the code, clears the alert, and queues
Mark read. `AlertCopyTest` also checks an ended code, a late press, and a code written in groups.
`MailAlertEndTest` checks that a code's alert goes when the code ends, that the last one takes
the summary, that none ends while Find dates is off, that a late end leaves a reminder's alert, that
a clear waits while alerts post, and that an ended alert is handled off the main thread. `AlertCodeLifetimesTest` checks where the
end comes from, and that a refused or slow text request still posts the alert. `ReminderAlertsTest`
and `ReminderCodeAlertsTest` check how the code of returned mail ends, `AlertTextTest` that long
text is cut, `AlertRecipientsTest` that an address named before 500 others still hides its alert,
and `AlertThreadTest` and `AlertOpenActivityTest` that posting and clearing leave the caller's
thread.
`EmailShortcutsTest` checks the `Email/set` patches against a mock server, an account
without an Archive, Trash, or Spam folder, and a removed login. `MessageListingTest` checks finding
the row of a message inside a conversation. `AlertRemovalTest` checks that removing an account
clears only its alerts and forgets its push registration before its credentials go. Opening the
message in the running app, on a cold start, and after the message was deleted needs a device check,
and so do unlocking before a button runs and how the chip looks.

`AlertClearingTest` checks that a read or a move in Mail removes the alert without a request, that
other changes, a waiting change, and a refused change keep it, and that opening Mail removes the
alerts of mail read elsewhere. `AlertCleanupTest` checks read, moved, deleted, and unread-again
mail, two accounts with one Email id, no request without alerts, an unreachable server, a lost
state, and alerted mail listed as created. `JmapNewMailCheckerTest` and `NewMailChangePagesTest`
check the removal by a check, including a forgotten state and a login too far behind after a long
time offline. `MailNotificationsTest` checks the summary of grouped alerts, a hidden alert, and one
Email id in two accounts. These tests use a fake server. A device check is still needed for: how
soon a read on another device removes the alert with instant push through Google and through ntfy
(including whether the server pushes a change of keywords alone), with the phone in Doze, on opening
Mail with push off, and after reading in Mail and pulling down the notification shade.

`GooglePushRegistrationTest` checks device discovery, VAPID registration, unsupported servers,
key rotation, persisted failures, retry behavior, cancellation, and external push apps.
`NotificationSettingsTest` checks choosing Google, switching back to background checks, and
showing why an account cannot use Google delivery. `GoogleNotificationsScreenTest` records and
compares settings in Otus, Light, and Black themes, plus the delivery choice sheet. These tests
use fake accounts and do not prove delivery through Google's servers.
