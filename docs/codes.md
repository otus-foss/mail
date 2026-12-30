# One-time codes

Mail offers to copy the one-time code that sign-in and verification mail sends. The Read view
shows the code in the card above the action bar with **Copy**, and a new-mail alert shows a **Copy code**
chip; see [notifications](notifications.md#buttons).

## Finding a code

`findSignInCode` in `core/codes/domain` reads a message's subject and each of its body texts on
their own: the plain part, and the HTML part read as text when the plain part is not already it.
A wrong code on the clipboard is worse than none, so it gives a code only when it finds exactly
one, after removing copies of the same code.

1. **Message checks.** Mail from a mailing list (`List-Id`) and replies and forwards, by their
   subject prefix, have no code. Mail that names no code anywhere has none.
2. **Reading.** Links go, digits of any script read as 0 to 9, every space and dash becomes a
   plain one, and invisible characters go. `htmlToText` already drops hidden elements, such as a
   preview line in `display:none`, `max-height:0`, or a `font-size:0` that nothing inside sets
   again.
3. **Shapes.** 4 to 8 digits; two groups of three or of four digits ("482 913", "4829-1374");
   digits a space apart, as separate table cells come out ("4 8 2 9 1 3"); `G-` before digits,
   which Google writes; 5 to 10 letters and digits mixed ("K7M2QX", "tt226-5398x"); two groups
   of capitals ("DJZ-TLX"); and 6 to 10 capitals ("ZKSRHMMHZO"), which count only alone on their
   line, since "Use code SUMMER" is a promotion. Years, prices, decimals, times, durations
   ("1440 minutes"), dates, phone numbers, hashes (`#482913`), and words with three lowercase
   letters in a row, such as commit hashes, are not codes.
4. **Places.** A shape counts only beside a word that names a code, in the same sentence: up to
   four words after it ("Your verification code is 482913"), up to five before it ("482913 is
   your Facebook code"), or up to two after a word that asks to type it ("Enter 482913"). A word
   for another kind of number, such as "order", "Rechnung", or "número", between them rules it
   out. A shape also counts alone on its line, the way a code set in large type comes out, when
   the nearer of the two lines above or the line below names a code. That line may mention a card
   or a phone too, as "Use this code to authorize your card transaction:" does, but a line that
   names only another kind of number rules it out.

The words are in `CodeVocabulary.kt`, in English, German, French, Spanish, Portuguese, and Dutch.
"Code" also counts at the end of a compound ("Bestätigungscode", "verificatiecode"). Letters
glued to digits, as in "CODE2026", are no word. Postcodes, QR codes, promo codes, and the like do
not count, nor does "code" after such a word or before "postal" or "de descuento". A code that
could be a booking's reference, such as "ABC123", needs a word that is not about a booking or a
confirmation, since "Confirmation code: ABC123" is usually a flight. Two groups of capitals with a
dash ("DJZ-TLX") are no reference, so "confirmation code" names them.

## How long a code works

`SignInCode.lifetime` is how long the mail says the code works, counted from its arrival. It comes
from any of the mail's sources, also from the short preview of a list, and is null when the mail
says nothing about the code or names two different lifetimes, also of other things.

- A time counts after a phrase such as "valid for", "expires in", "gültig für", "expire dans",
  "Gültigkeit:", or "scade tra", before "gültig" and "geldig" ("10 Minuten gültig"), or in "You
  have 10 minutes to enter it". The words are in
  `LifetimeVocabulary.kt`, in the six languages the codes are read in, and Italian.
- Minutes, hours, and days count, in digits or words ("10 minutes", "zehn Minuten", "un'ora"), from
  one minute to seven days. "1 hour and 30 minutes" is 90 minutes, also in Spanish ("1 hora y 30
  minutos") and Dutch ("1 uur en 30 minuten").
- "within", "innerhalb von", "entro", and their kin also say when to act. They count only where the
  sentence says how long something works or asks to type it. A negation, a condition, a request for
  a new code, and words about its arrival or a wrong entry rule them out.
- The code must be what the lifetime speaks of: a code word, a PIN or a one-time password, "it"
  after a sentence about the code, or no subject at all ("Valid for 10 minutes"). A ticket, a pass,
  a reservation, an offer, the mail itself ("This email is valid for"), or a link that works for a
  while gives the code no lifetime. "The code and link" speak of the code. A sentence that only
  warns ("Do not share it with anyone") may stand between the code and its lifetime. A warning about
  a link ("Do not share this link") moves on to the link, so an "it" after it is not the code. The
  same goes for a link to the page where the code is entered ("the link to enter your code").
- The lifetime of a temporary password, a password reset, a login, a session, an invitation, a
  trial, or a download is not the code's, unless the sentence names the code.

## When a code ends

`codeEnd` in `core/codes/domain` counts the lifetime from the minute the mail arrived. A code that
arrived at 14:22 and works for ten minutes is valid until 14:32, and has ended once that minute is
over, at 14:33. A code whose mail names no time never ends, and a list offers it for a day. An alert
posted after that day offers no copy either.

Screens take the lifetime from the text at hand. When a list's preview leaves it out, they take it
from the saved record of the mail ([dates](dates.md)). The arrival is the moment the server received
the mail (`MailMessage.arrived`), not the clock time the list wrote down, so a change of time zone
or the hour that repeats in autumn moves no end. The device's zone only decides how the end is
written. A phone clock that runs ahead makes a fresh code read as expired; the code still stands in
the mail's text. While **Find dates in mail** is off, no code ends anywhere.

## Repeated deliveries

In the Inbox, codes from the same verified sender to the same recipient on one account
share a counted row when the subject and preview match apart from the code itself. Mail compares
the text around each occurrence of the detected code, including the position of the code. Other
numbers and words must still match. Each delivery must arrive within ten minutes of the newest one.
Mail skips drafts, invitations, attachments and existing discussions. Search and Upcoming keep the
original rows.

The newest delivery supplies the row's time and the code to copy. Open the row to see each delivery
and its own code in the message history. Grouping runs on the device without a model and leaves
server threads intact.

## Where it shows

`toMessageContent` sets `MessageContent.signInCode` when a body loads. The [Read view](read-view.md)
shows the code as the mail's item, before the mail's [date](dates.md): the code, "One-time code" or
"Valid until 14:32", and **Copy**. A code that ends on another day names the day, as in "Valid until
Mon 25 Jan, 14:32". Copy puts the code on the clipboard without its spaces, marked sensitive, and the
item turns into "Copied" with **Delete**, which runs the bar's Delete. Opened again, the mail shows
the code as a word, and a tap copies it.

A code that ends while the mail is open dims, says "Expired at 14:32", and offers **Delete** in place
of Copy, also after a copy. Mail that cannot be deleted has no button then. Core's `MailItem` keeps a
press to the button it began on, so neither a finger held on Copy as the code ends nor a quick second
tap runs Delete. A mail opened after its code ended says "Code expired" as a word.

A row in a mail list finds its code the same way, from the subject and the preview, and ends its
second line with the code as Core's `MailboxQuickUse`, in place of its mark or folder glyph, so the
row keeps its height under every row setting. A tap copies the code, marks the mail read as the
alert's Copy code does, and says "Copied" for two seconds. Once the code ends, the row shows its mark
or folder like any other row. A parcel that the same mail names stays hidden.

Screens put a shown code between left-to-right isolate marks, so a right-to-left line keeps
"482 913" in order. Copy gets the value alone.

An alert finds its code in the subject and the preview alone, since it has no body. It shows the
code only inside the sender's own words, and puts the same marks around it there, reading spaces,
dashes and digits as the finder does. See [notifications](notifications.md#buttons) for how an
alert ends with its code.

## Not done yet

- A test set of real mail, to measure how many codes the rules catch and how many they invent.
- Words in more languages, once there are real samples of their mail.
- The `OTP-Token` header that some senders add.
