# Out of office

Settings › Mail behavior › **Out of office** sets the automatic reply each account's server sends.
Each account has one reply. The server sends it, so it also works while the phone is off.

## Pages

- The **Out of office** row shows when at least one account's server offers
  `urn:ietf:params:jmap:vacationresponse` for that account. Its second line says who is away and
  until when: "Company A until Nov 13", "Company A until I turn it off", "Company A from Oct 30"
  before the first day, several joined with commas, or "Off". With one account the name is left out.
- The page lists the accounts that can reply. With one, it opens that account's reply at once.
- A reply has a switch, **Dates**, and a message. The switch waits for a message, and for rules that
  can run beside the reply; the line under it says which.
- **Dates** opens a calendar from today on, with a year ahead. One tapped day is that day alone.
  **Clear** and **Done** make it "Until I turn it off". **Done** without a tap keeps the saved days.
- While replies go out, the Inbox shows a strip with **Turn off**; see
  [Inbox](inbox.md#strips-above-the-list).

## Saving

`OutOfOfficeState` shows each change at once and saves it. A message saves one second after the last
letter, or when its page closes. Saves of one account run one after the other, and each sends
only the properties that changed. When a save gets no answer and the reply cannot be read after it,
the next save also sends what may differ on the server. The state lives as long as the process, so an edit still saves
after its page closed.

A failed save shows what the server has, keeps the typed message, and stays in a toast with
**Retry**: "Couldn't turn on the reply", "Couldn't turn off the reply", or "Couldn't save the reply".

- An emptied message is not saved while the reply is on. Leaving the page without a message turns
  the reply off; a rotation does not count as leaving.
- A reply whose last day or `toDate` has passed counts as off, and one whose `fromDate` lies ahead
  has not started. Turning an ended one on again removes its dates. Picking new dates does not turn
  it on.

The replies load when the Inbox or a settings page that shows them opens, when accounts change, and
after the server changes Mail follows (`ServerChangeEffects`). An account whose reply can't be read
keeps what it showed, or stays hidden until it can. A newer read replaces one still under way. A page for a hidden reply shows the list of
accounts, with Back.

## On the server

The reply is the account's one `VacationResponse`, id `singleton` (RFC 8621, section 8).

- `fromDate` is the start of the first day and `toDate` the start of the day after the last, both in
  the device's time zone, because the server replies until just before `toDate`.
- Mail writes `textBody` and sets `htmlBody` to null with it, since servers prefer the HTML. A reply
  that has only HTML shows its text and stays as it is until the message is edited.
- Mail never writes `subject`, so one another app set stays.

### Folder rules keep running

Stalwart runs one Sieve script at a time and turns the reply into a script of its own. Checked on
Stalwart 1.2.2 in December 2026: turning the reply on makes `managed` the active script unless the
active one includes it, and turning the reply off does not start the old script again.

`JmapOutOfOfficeRepository` therefore saves a reply that is on through `RulesBesideReply`, which
the folders feature implements; [folders](folders.md#the-vacation-reply) describes the steps. A
server that has rules running and can't run both, because it lacks `include` or names the reply's
script `vacation`, keeps the switch off with "Your folder rules would stop". Accounts without Sieve
or without a running script only need the reply itself.

Another app may start a script of its own while the reply is being saved. Mail then leaves that
script running, turns the reply off again, and reports that it could not save.

## Checks

- `OutOfOfficeReplyTest`, `ReplyObjectsTest`: when replies go out, ended replies, days and time
  zones, and which properties are sent.
- `OutOfOfficeStateTest`: one save after a pause, leaving, failures and Retry, and reads that began
  before an edit.
- `OutOfOfficeRulesTest`: turning on beside rules, against a server that stops them as Stalwart does.
- `ReplyTextsTest`: the row's, the page's, and the strip's words.
- `OutOfOfficeScreenshotTest`, `OutOfOfficeStripTest`: each screen in the default theme, the reply and
  the strip also in Light and Black.
