# Subscriptions

**Subscriptions** is a sidebar destination that lists the newsletters in the user's mail, one row
each, with a button to leave each one. It is pinnable and arranged in Sidebar settings like the
other destinations.

## What counts as a newsletter

Mail with a `List-Unsubscribe` header or a `List-Id`. Rows are grouped per account by list id and
the registrable domain of the `List-Unsubscribe` address, the web address first, and by sender
address when the mail has no list id. Mail that only names another list's id therefore gets a row of
its own, unless its way out goes to the same domain. The same newsletter in two accounts is two
rows, since each account leaves it on its own.

A row shows the sender's name, or the list's name when several people write to the list, with the
initials of that name when there is no picture, and the date of its newest mail. Rows are ordered
by that date, newest first. When the rows shown come from several accounts, a small account avatar
on each row says which, as in the [inbox](inbox.md), and screen readers hear the account's name.
Tapping a row opens that newsletter's mail: the list filtered to the sender's addresses, across
folders. A row whose mail names no sender address opens nothing, since there is nothing to filter by.

With one account or address chosen in the account switcher, a row counts only the mail that reached
it. Its date, its name, and the way to leave it come from that mail, since one list can write to
several of the user's addresses with a link for each. Mail reached an address when its delivery
headers name it, or, while they name none of the To and Cc addresses, when To or Cc do. Mail the
address sent does not count, and a request to leave goes out from the chosen address. Leaving is remembered per account and list, so
the row reads Unsubscribed for the account's other addresses too.

## Where the list comes from

Each account's server is asked for mail with a list header (`Email/query` with a `header`
condition). RFC 8621 lets a server ignore that condition, and Stalwart does, finding nothing. Mail
then reads every mail in the same range and picks out the newsletters on the device.

Later loads read only new mail. The device keeps what the last complete scan read: the newsletters,
and the id and date of every other mail in the range. A load then asks the server for the ids in the
range, reads the ones it does not know, and drops the ones that are gone. On such a server a second
load of 2,000 mails takes 2 requests instead of 21. A scan that fails halfway keeps the one before it.
A last scan of one page or less is read in full, since that takes no more requests.
Everything is read again when the ids may no longer name the same mail: the server does not know the
kept `Email` state, or one of up to 20 kept mails it is asked about has another date. It is also
read again when the server counts more mail than it gives ids for. The same goes
for a release that reads other properties.

The result is kept in the [mail cache](storage.md), so the page shows it at once and offline, and
adds the newsletter mail synced since. Opening the page or pulling it down reads the server again. New
rows show at once when the list is at its top. The rows of a removed account go at once, also while
the other accounts are offline.

Limits, per account:

- Mail from the last 365 days.
- At most 20 pages of 100 mails, newest first. On a server that ignores `header`, that is the
  newest 2,000 mails of any kind, so a newsletter whose last mail is older than that is missing.
- Mail only in Spam or Trash does not count.
- A row keeps at most 20 sender addresses and 120 characters of its name.

With several accounts, a row appears once every account has been read back to its date. A later
page then only adds rows below the ones shown.

## Leaving one

**Unsubscribe** does what More actions of an open mail does, with the same routes, checks,
toast, and errors; see [network destinations](network.md#unsubscribing). It acts on the newest mail
of the row that names a way out, among those from the sender domain that sent most of them. That
mail is read from the server at that moment, since the cached list rows do not hold every header it
needs, and the request fails if it is only in Spam or Trash by then. A row whose mail names no way
out has no button, and neither has one whose only way is an address Mail would never write to: the
sender is not confirmed, the address is on another domain, or it is on the account's own. A list that only offers a web page opens it and
stays subscribed, because Mail cannot tell what happened there.

A row reads **Unsubscribed** once tapped. The device remembers the request after it went out, so it
survives a restart, and More actions of the list's open mail offers no second one. Undo, a failed
request, or closing the app before the toast closes leaves the list subscribed. Lists get 14 days to
stop, which covers the ten business days US law gives them. Mail that arrives later than that shows
the row as subscribed again. Removing the account forgets what it left. A list left before rows
counted the domain stays left.
