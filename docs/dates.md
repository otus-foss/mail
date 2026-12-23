# Dates in mail

Mail can name a day that matters: a bill's due date, a renewal, the end of a free trial, a ticket, or
an appointment. The device reads it from the mail. Core's
[decision 0023](https://github.com/otus-foss/core/blob/main/docs/decisions/0023-dates-in-mail.md)
says why, and what counts. `core/dates/domain` holds what such a date is (`MailDate`). The device
keeps the dates it finds, and the open mail shows them.

`MailDateReader` in `core/dates/data` reads a body as the device keeps it and returns `FoundDates`.
It does not check who sent the mail; its caller does.

- A forward gives nothing, unless forwards count, as they do for parcels on the Dev channel. Then
  its quoted mail is read too.
- Only what the sender wrote is read. The reader cuts harder than the Read view's fold, since a
  date from quoted mail would pass as the sender's. From the HTML it takes every blockquote, the
  quote blocks of Gmail and Yahoo, and everything from an Outlook header on. A text ends at an
  "Original Message" line, an attribution such as "On … wrote:" over unmarked text, or Outlook's
  fields, in English, German, French, or Italian. Lines that start with `>` are left out. A block of
  fields is a header only when a line says when it was sent ("Sent:", or "Date:" beside a subject),
  so an invoice that opens with "From:", "To:" and "Subject:" is read.
- Some senders indent a whole mail with a blockquote. It is read as their own only when the mail is
  no reply, nothing in it announces a quote, and hardly a word stands outside the blockquote.
- When a text was cut and the HTML shows no quote, the booking data in the HTML is not read.
- A mail with a calendar file has no event from its words: the invite card speaks for it. The
  file's own event is read by the server, see [calendar files](#calendar-files).
- When the booking data holds a reservation, the words give no event, also when the reservation is
  cancelled, pending, or gives no date. Deadlines stay.
- A body it cannot read gives no dates. An error in the booking data, the words or the code
  lifetime loses only what that one gives.

## What is kept

`DateServices` in `app` reads each body after it is saved, both the one an open fetched and those
downloaded ahead, and new mail that is [read ahead](#reading-ahead) for its dates alone. At launch it shows the dates kept before, and three seconds later reads the
bodies on the device that have no record of the current finder. What cannot be read at launch, such
as the logins before the first unlock or one login's records in a locked cache, is read by the next
call.

- **Records.** `DateRecords` keeps one `DateRecord` per mail in the [cache](storage.md): the finder
  version, when the mail arrived, the verified sender's registrable domain, what was found, and the
  blob id of its [calendar file](#calendar-files) with what the server read in it. A mail that
  gave nothing has a record too, so it is not read again. Keeping records and handing them to the
  screens is one step that only removing the account cuts, so a saved date does not wait for a
  restart to show.
- **Senders.** Only a sender whose domain the user's server verified (DMARC) gives dates or calls
  them off. Any other mail keeps only how long its one-time code works.
- **Only what is certain is kept.** A record is final for its finder version, so a mail gets none
  while something about its sender is not known, and a later run reads it: the server's domain
  while the Public Suffix List cannot be read, or the sender or `Authentication-Results` of a mail
  saved by an earlier version whose list row lacks them too. A server that added no such field is
  certain, and the mail gets a record without dates. A mail that gets no record is read once per run
  of the app, not at every recreation of the activity.
- **Decisions.** A date the user changes or removes is kept as a `DateDecision` in the `mail_dates`
  store, and written before the screen shows it. It replaces what the finder reads in that mail,
  also on a later read, and a later mail takes nothing back from it. A change made to a date that
  was read again meanwhile replaces the new reading of the same kind and booking. A decision without
  dates leaves them as found, and one that says nothing is not kept. `putAway` is the day up to
  which the user [put the mail's tickets away](inbox.md#putting-a-ticket-away), and
  `savedForLater` is that day when Read later did it. Changing a date clears both. Removing the dates
  leaves them, so that each of the two Undos gives back its own change.
- **Events.** A decision also holds which dates are [in the calendar](#the-calendar), as the uid of
  each event and the date it was saved with (`SavedDate`).

`MailDates` in `core/dates/presentation` is what screens read (`services.dates.kept`). It answers
with every date of a mail, past ones too. It changes on the main thread. What was read is made ready
and grouped into dates off that thread (`prepare`), which then only takes the result. A change the
user made meanwhile groups it again.

### A later mail about the same booking

`datesThatCount` takes dates back that a later mail moved or called off. The two mails must be on
the same login, from the same verified sender, and name the same booking. A date the later mail
repeats stays, such as the other leg of a round trip. A booking that is confirmed again after it
was called off shows the new date.

A sender is the domain it registered, by the Public Suffix List, so `info.airline.example` and
`airline.example` are one. Two shops on a platform whose domain the list names as a public suffix
stay apart. At a shared mail provider, anyone with an address there who knows a booking number could
take a date back from that provider's senders. That is accepted: such a sender sends hardly any
booking data, and the mail itself stays.

### How long

A record that only tells of a code is trimmed 90 days after its mail arrived. One with a date, a
booking it calls off, or a date it takes back in words stays for five years and 90 days after the
mail arrived, which is as far ahead as a date is taken. Such a mail speaks for the conversation's
older mail, and mails about one booking count against each other: if the newer one went first, a
replaced or removed day would show again.
A decision goes 90 days after the last day it named, for a removal five years later than that, and
not while the device still has a record of its mail: a newer finder can read a later day in it, which must not undo a removal. Removing an
account drops its records and decisions, on the main thread, where decisions are written. So does a
mail that a list finds the server no longer has (`DateServices.gone`), with its cached body, so it
is not read again.

### The switch and a new finder

**Find dates in mail** in Settings › Mail behavior turns this off. Nothing is then read or saved,
no screen gets a date, and [Upcoming](#the-upcoming-page) leaves the sidebar. What was kept stays,
and turning it on shows it again and reads what is missing. Reading ahead goes on from the place
kept in the cache.

A newer finder version reads again the bodies still on the device. A record whose body was already
trimmed keeps what the older finder found. Mail that was read ahead has no body on the device, so a
newer finder starts the [first pass](#reading-ahead) again.

## Reading ahead

Without this, a mail gets dates only once a list or the Read view brought its body. A bill that a
rule files into a folder, or a ticket that came while the phone was off, would not be found. So
`DatesAhead` in `core/dates/data` reads the text of new mail, one login after the other. Each pass
starts with the login that has gone longest without going first. With three logins, each one has
every third pass from its start, however slow the other servers are.

- **What is read.** Mail in a folder that [counts](#which-date-shows), from a verified sender, with
  1 to 256,000 bytes of text, that has no record of the current finder. The envelope is asked for
  first, and only mail that passes has its body read. A body already on the device is read from
  there.
- **Lists and forwards.** A forward is left out unless forwards count. A mail with list headers is
  read only when its subject speaks of a bill, a payment, a subscription, or a trial, as the finder
  asks of list mail, or of something booked, since ticket shops send booking data with list
  headers, or says that something is called off or moved, which takes a date back. Any other list
  mail gets its dates once it is listed or opened.
- **The first pass.** Once per account and finder version, it reads the newest 500 mails of the last
  180 days, only on an unmetered network, whatever the setting. Mail this finder has read is
  skipped. After a wait for such a network, mail that arrived meanwhile and was not worth reading
  has its envelope asked for once more.
- **After that.** It reads what `Email/changes` names as created. A login more than 500 mails
  behind, or whose server forgot the state, is asked with `Email/query` for what arrived since the
  newest mail seen, again at most 500, newest first, of the last 180 days. Older ones beyond that
  are not read ahead. At most 2,000 new mails wait to be read per login; past that, those waiting
  longest are dropped.
- **Moved mail.** Mail first seen in Spam, Trash, or another folder that does not count is not read
  ahead when it is moved out, since `Email/changes` names it as changed, not created. It gets its
  dates once its body is on the device, as when it is opened.
- **When.** While Mail is on screen, two seconds after a list loaded and nothing the user waits for
  runs. The user waits for a list and more of it, an opened mail, a filter's count and people
  search, a notification's Reply, and an attachment download. Any of these, or leaving the screen,
  cancels a pass at once (`Foreground` in `app`), and it goes on at the next quiet moment. A request
  cut off this way is sent again, and one that had waited ten seconds or more puts its mails in
  doubt, as below, so a mail the server never answers does not stay first. An envelope that was answered is not asked for a second time, so
  passes too short for an envelope and a body still get on. A network that turns free after a pass ended starts nothing by
  itself; the next list load does.
- **Settings.** **Download mail ahead** decides as it does for bodies: **Always**, only on
  unmetered networks, or **Never**, which stops reading ahead too. Data Saver stops it. The network
  is asked about before each login, each page of a listing, and each batch. While **Find dates in
  mail** is off, nothing is read and no login moves on.
- **What is kept.** The date record, not the body, so reading ahead does not fill the cache. Each
  login's place is a value in the cache beside its records, and moves after each batch, so a
  restart goes on from there. Each body's record is kept as soon as its request is answered, also
  when it was asked alone, so a pass that is cut keeps it. A cache that is lost takes both with it, and a first pass starts
  again. That pass skips mail that has a record of the current finder.
- **A mail that fails.** When a request's answer is too large, does not read, never comes, or is
  `serverFail` or an HTTP error, its mails are asked one by one. A refused sign-in (401, 403) is no
  mail's fault, and 429 asks for fewer requests: either ends that login's turn, with no mail counted
  or in doubt. One that still fails stays in the
  queue while the others are read. A failure counts against a mail only in a pass in which the
  server also gave that login a body, and a mail with three counted failures is passed over. So
  nothing is dropped while the device is offline, the server is down, or it fails every body, and a
  new mail that fails on its own waits until another one is read.
- **A mail that takes the server down.** A mail the server stopped answering at, or one that failed
  before the server gave a body in that pass, is asked for after the others from then on, and on its
  own. A request that reads nothing before then also ends that login's turn. So such a mail holds up
  no other. This lasts until the app restarts.
- **After an outage.** Before a mail in doubt is asked for, a small request checks that the server
  answers. Once a pass got a body, it stops checking and asks the envelopes of mails in doubt
  together again, so reading what an outage left costs about one request for each mail in doubt.
- **Calendar files.** A pass reads them too, for the mails it reads: a mail left out above gets its
  file's date once it is opened or listed. Each request of five bodies that hold files costs one
  more request.
- **A login that fails.** A login that cannot be reached, or whose cache or place cannot be written,
  is left for a later pass, while the others go on. Removing an account drops its cache, and so its
  place.

What a pass costs is in [network destinations](network.md#reading-mail-ahead-for-its-dates).

## Dates in the words

`findWrittenDates` takes a `DateMail`: the subject, each body part as text, the day the mail
arrived, and whether a mailing list sent it. It reads English, German, French, and Italian. It
gives a date only beside a phrase or a sentence that says what the date is for, or for an event
when the whole mail says the reader has something (point 12). Words match without case or
accents, and an umlaut also as "ae", "oe" or "ue" (`foldedRegex` and `wholeWords` in
`core/text`). It gives the soonest first and at
most one of each kind. A wrong date is worse than none, so any doubt gives nothing.

The caller passes the sender's own words. It leaves out quoted mail and forwards, and decides
whether the sender can be trusted.

1. **Reading.** A source is read up to 64,000 characters, and a line the cut may have broken is
   dropped. The first eight bodies are read, 128,000 characters between them. The reader cuts each
   part before it looks for quoted mail or a code: text at 128,000 characters, at a line's end, and
   HTML at 200,000, which is what booking data reads, between tags. A line past 2,000
   characters is read in pieces. A source with more than 100 dates is a table or a calendar and
   gives nothing. A line that stands many times is read once, and judged once wherever a rule does
   not ask where it stands. The subject of a reply or a forward is not read.
2. **Paragraphs.** A plain text's line breaks are the writer's or the wrapping's, and width tells
   them apart, not words (`WrappedLines.kt`, shared with sign-in codes). A text is wrapped when
   several lines come close to one longest width, between 50 and 100 characters. There a break is the
   wrapping's when the first word of the next line would not have fitted. A line that ends in one
   space goes on, as `format=flowed` writes it, and so does a long line that ends in a lowercase
   letter or a comma and goes on in lowercase, or in a number and more lowercase words. A blank line,
   a bullet, a label at the start, a table's cells, a quote and a signature end a paragraph. HTML
   A long line that ends on "by", "bis" or their like, with a weekday under it, goes on too.
   read as text was never wrapped, so its widths are not looked at.
3. **Written dates.** `2027-01-29`, dotted day first (`29.01.2027`, `29.01.`), slashed or dashed
   with a four-digit year, and month names. `10/12/2027` keeps both readings until another mention
   or a weekday settles it. A date without a year is the next such day within 184 days, or 366 for
   a renewal and for a date with its weekday. A renewal date without a year that passed within the
   last 31 days gives nothing. A date before the arrival, more than five years after it, or on the
   wrong weekday does not count. A weekday and a day of the month with no month ("Thursday the
   14th", "den 29.") is the next such day that falls on that weekday (`WeekdayDates.kt`).
4. **Phrases.** Each kind has its own phrases, in `DuePhrases.kt`, `LimitLabels.kt`,
   `RenewalPhrases.kt`, `TrialPhrases.kt`, `EventPhrases.kt`, `TravelLabels.kt`, and
   `ComingPhrases.kt`. Only a colon, a dash, a weekday, an amount, a time, and up to three small
   words may stand between a phrase and the date after it. Some phrases may follow the date, in the
   same clause: no comma, colon, "and" or "or" between them, and at most five words. "On 3 February,
   your plan renews" keeps its comma.
5. **Sentences and labels.** A label with its value ("Due date:", "Zahlbar bis:", "Check-in:") is
   a clear statement and needs little more. A sentence needs more: a deadline has to ask (6), and a
   visit has to show what it is, whose it is, and when (10). Only a visit without a time is still
   read against an allow list, where an unknown word means no date (11). A cell's border is a
   colon (`Cue.kt`): a label that ends its cell, with another cell behind it, is read as "Label:"
   is, whichever rule reads it, and so is a label alone on the line above its value.
6. **Asking.** "by", "before", "bis", "avant le", "d'ici au", and "entro" count when the reader is
   asked or must. A request beside the limit asks, whatever its verb (`RequestedAct.kt`): "please
   countersign it by", "wir bitten um", "veuillez déposer … avant le", "si prega di", or a command
   ("Reichen Sie … bis", "Déposez … avant le"). What does not ask is what a reader is lured to or
   only told: to order, book, buy, shop, save, redeem, claim, use, enjoy, visit, arrive, collect a
   parcel, cancel, vote, donate, win, take part, or allow for a delivery, to read, watch, or try,
   and "bear with us" and its likes (`LURES`). Also asking (`AskWords.kt`): an obligation of the
   reader ("you must", "remember to"), an obligation of the bill ("the invoice must be paid"), a
   verb that opens its clause ("let us know"), paying as a noun ("payment by"), a filled-in paper
   the sender waits for ("we need the signed form by"), and a question to the reader ("Can you
   transfer it by …?", "Schickst du mir … bis …?", "Me li mandi entro …?"), which may end in a
   colon when a list follows. "It must be paid" asks when the sentence before names the bill, or
   the subject does when the sentence opens its paragraph. The
   same holds for "pay by", "reply by", "no later than", and their kin when they are no label. In
   "let us know by Friday if you are coming" and in "whether … and if", "if" asks nothing, "if
   possible" and "even if" are no condition, and "if you could … that would be great", "wäre super,
   wenn ihr … könntet" and their French and Italian kin ask, as "we'd be grateful if you could"
   does. An asker, the asked, and "to" ask with any adverb between ("le chiedo gentilmente di",
   "nous vous invitons à"). What is left to pay ("il reste CHF 40 à payer") is owed. "jusqu'au" and
   "fino al" are limits only after a verb of paying, sending, or handing in. German "bis" is "until"
   too, so a request beside it has to name something done once (`DoneByThen.kt`): "bitte senden Sie
   … bis", not "bitte parken Sie … bis" or "wir bitten um Geduld bis". In every language, what a
   request wants kept, left free, or done by nobody goes on until the day and is not due on it. A paper needed back, "ich ersuche um"
   and an Italian command with its object ("rispediscilo") ask. "You can pay …" after a question
   instructs and answers nothing. A
   purpose ("so the kitchen can order") belongs to nothing that is asked, and a request does not
   reach past a semicolon. A parted German verb may end past a comma ("bis Freitag, 29. Januar,
   wieder mit"). A questionnaire counts when the mail says what cannot happen without it, or asks to
   have it handed back and seeks no opinion and offers no prize. These ask nothing:
   - "please note that" and its likes, and a day until which the sender stays closed;
   - someone else who acts ("we will send it by"), a condition, a word for cancelling, or a
     negation beside the verb;
   - "must be filed" and its likes without "your", "this", or a form in the sentence;
   - a reward for acting early ("nous vous offrons"), which makes the day an offer's;
   - a question that the mail answers right after it, or one about a survey, feedback, a review, a
     demo, or a call.

   "can" and its kin grant when no question mark ends the sentence, and silence a date only when
   they govern the verb asked for.
7. **Something due.** "due", "payable", "fällig", and their kin need a word for a bill or a form
   unless they label, since a baby and a version are due too. A sum earlier in the sentence names what
   is due ("£40 for February, due on"), and a sum beside "Échéance" makes it a bill's. "deadline" needs something to hand in
   or answer, also with words between ("the deadline to enroll is"). "return by", "register by",
   and "sign up by" need something borrowed, filled in, or attended, and a petition asks nothing.
   A word for what is due and a word for the limit count as one phrase ("due no later than",
   "zahlbar bis spätestens", "à régler au plus tard le"), and say nothing of what is due by
   themselves. A "filing deadline" or a "deadline for" something is told to everyone, and counts
   only as a label, or when its sentence names the reader or a request stands in it or the next.
   "You have until … to" counts before paying, returning, replying, sending, enrolling, or
   submitting, not before claiming. "scadenza" needs a word about a bill in the sentence, beside
   it, or in the subject. "Échéance:" with its colon is a bill's unless a contract or a card is
   named, and without a colon it needs the bill. A job advert's closing day is no due date. Nor is
   a day that "was due", a birth's due date, an "Einsendeschluss" with nothing to hand in, goods of
   an order to send back, or work someone else takes on ("Our accountant is on it", "Dora pays
   it"). Nothing is owed for a survey, a contest, a gift in return, a donation, a vote, or a call for
   papers, for a reminder or a task that is someone else's, for money that comes to the reader, or
   for the day a term deposit matures.
   A short label that ends in a word for a limit is a deadline too, whatever it names ("Unterlagen
   bis", "Documents needed by", "À rendre avant le", "Consegna entro"), with the date after it or
   in the next cell. It has at most two words before the limit, or a colon after it, which a
   sentence has not. One of an offer, a delivery, opening hours, validity, an order, a job
   application, or a contract's term is none, and neither is one that says who did something.
8. **Dates a phrase never takes.** A date that its sentence gives as an example ("for example",
   "per esempio") is none. A phrase followed by a term ("due within 14 days", "zahlbar
   innert 30 Tagen", "due upon receipt") gives nothing. A document's own date ("invoice date",
   "Rechnungsdatum", "émise le", "Invoice #1021 (20 January 2027)") is never used. A date led by a
   start or a last day ("from", "since", "until", "bis", "à partir du", "dal") is no renewal and
   no end of a trial.
9. **Renewals and trials.** A phrase that says "renew" needs nothing more, except that
   "auto-renews" needs "your", a word of a subscription, or a plan. A phrase about a charge ("next
   payment", "will be charged", "we'll charge your card … on") needs a word that only a
   subscription has, anywhere in the mail, or a word such as "plan" or "Tarif" in the same sentence
   or the subject. A trial may carry its length or the product's name. "The last day of your trial
   is …" ends one. "You're trying … free
   until" and "Du testest … bis … gratis" end a trial too, when the clause says it costs nothing.
   "The trial ends" needs a
   mail about an account, an app, or a subscription, since a court holds trials too.
10. **Visits in sentences.** A date in a sentence is a visit's when the sentence shows these,
    whatever other words stand in it (`VisitShape.kt`):
    - what: something one is booked for, also inside a longer German word ("Zahnkontrolle"), or
      words such as "see you" or "wir erwarten dich". Without such a word, sender and reader
      together on the day do (`Together.kt`): they meet ("treffen wir uns", "on se retrouve", "ci
      vediamo"), the sender comes to the reader or for a purpose ("I'll come on Monday to measure",
      never "to London"), "we'll do" it where the sentence names a visit or what was agreed, or the
      booking is stated again ("your new time is"). Only small words may stand between the verb and
      the day, and meeting somebody else is none;
    - whose: it speaks to the reader ("your", "Sie", "votre", "tuo"), or it confirms, reminds, or
      invites, and it gives the visit to nobody else ("Dad has", "my appointment", "Tom's lesson",
      "your neighbour", the flat above, "sie hat", a name that "has been offered" or "hat …
      bekommen"). A pet or a child is the reader's when the subject calls
      their visit booked ("Biscuit's appointment") and the mail looks forward to seeing them, or
      confirms it and asks to bring something or to say when they cannot come. A sentence that states
      the visit as a fact ("The interview will take place …", "First lesson is …") is the reader's
      when the mail says they booked or applied (`StatedOfTheirs.kt`). A relative ("mamie", "Oma")
      who has or is given it, and "le premier cours de Julie", are somebody else's;
    - when: the only day ahead in the sentence, not counting the old one before "replaced by",
      with a time beside it, or a part of the day ("in the morning", "um halb fünf"), which gives
      no time;
    - nothing against it (`VisitAgainst.kt`): a question, a condition or a "could", a "maybe", a
      proposal, a visit that is finished ("ist abgeschlossen", not a booking that is complete), a
      word for cancelled or moved, an offer, a price or free slots, a limit or a start right before
      the date ("by", "until", "from"), the past tense, a day given to something else (a call, an
      email, a payment, a draw), an order asked first ("Book now and our fitter will come"), or a
      parcel.

    Everything that keeps such a date from showing is in that one file, so a word it does not know
    changes nothing. A line that is only a date and a time is read as part of the sentence above.
11. **Visits without a time.** Here the rule is strict (`VisitSentence.kt`, which reads a
    sentence with a time too). The sentence is an opening of confirming or reminding, the booking, small words and names, and the date
    (`VisitWords.kt`), or the date first ("On … you have an appointment"). The booking has to be
    the reader's: "your", a confirmation, "you have", a booking that is settled, or a sentence that
    opens with it. A German compound counts when its first part is a visit's (`VisitParts.kt`), so a
    "Zustelltermin" is none.

    The sentence is read to its end. When it has said what it says before the date (a verb stands
    before it, the reader "has" the visit, or the opening confirms it without "that"), the rest may
    say anything but a negation or a word for cancelled, moved, delayed, pending, waiting list,
    declined, provisional, full, or reduced. Otherwise the rest has to be known: a time, a place, a
    name, a number of people, or "is confirmed". What the reader is asked not to do ("please do not eat",
    "kommen Sie nicht früher"), "non-refundable", and "full service" say nothing about the visit.

    Where a mail confirms a booking, "we look forward to welcoming you on …", "nous vous attendons
    le …" and their like give the day without a time (`EventPhrases.kt`).

    A sentence with a verb of coming and a phrase for the reader's home ("at your property", "bei
    Ihnen vorbei") gives its day. A parcel, a courier, or a driver is a delivery and gives nothing.

    A visit said in the active voice needs no time either (`PromisedVisits.kt`): "We've booked an
    engineer … on Wednesday", "I'll be with you", "Ich komme bei dir vorbei", "je passerai chez
    toi", "passerò da te". The whole mail must name one day ahead and no advert. A bin or a
    collection round, the weather, a later or earlier time than planned, and somebody else's home
    give nothing. An answer to an enquiry or an application may offer a time ("Thanks for your
    enquiry. You can view it on … at 11am", "Kommen Sie am …", "Je vous propose de venir le …", "I
    can show you round on … See you there"), and that is the appointment, not something still pending.
    A time that asks back, or offers a second day ("jeudi à 18h ou le samedi"), is a proposal and
    gives nothing.

    Somebody of the sender's who comes to the reader is read by its parts (`ComingToYou.kt`): "our",
    "unser", "notre" or "il nostro" with a name, a coming, and where to ("in your flat", "zu Ihnen",
    "chez vous", "da lei"). So is a sender who comes to do the job ("Vengo io a montarla", "Wir montieren Ihre Küche"). "New" in
    such a sentence advertises nothing, and "Passt Ihnen der Tag nicht?" below is small print.

    A sentence that stops short of its date, which stands on a line of its own, and goes on in
    lowercase under it, is read as one.
12. **A settled mail** (`SettledDates.kt`). When no phrase or sentence names a visit's day, the
    whole mail may. Its subject or a sentence states that the reader has a booking, a place, a
    table, or an invitation ("you're in:"), and exactly one day ahead carries a time in the mail:
    beside the date, on the line below, in the next sentence ("The coach leaves at 8.45"), or on a
    line such as "Beginn: 20:00 Uhr". Days without a time do not count
    against it. A mail that offers or advertises ("book your table", "from CHF 20"), one about a
    parcel or an order without a ticket or a seat, an invoice, a payment, a sign-in, a survey, a
    support case, or a waiting list is none, unless the reader is off the list or the sender only
    says it has a long one. A numbered seat settles a mail as such a statement does, and so does an
    appointment card. A stay written from day to day, under a line that says the reader was entered,
    starts on its first day. So does a stay written beside a word of booking ("your room from 3 to
    10 July", "Ihre Buchung vom 3. bis 10. Juli", `StayedDays.kt`): the booked thing right before the
    days, or at most three words between them in a sentence that says it is confirmed or held, at
    most 31 nights, and nothing in the sentence that reads as a term, such as free, possible,
    closed or an offer. A sentence that confirms the reader's own stay settles it without a further
    word, unless it asks for the confirmation or makes it a condition. The last day of such a
    stretch is never a date of its own, for a visit or for a deadline. A course's numbered dates and a tour's numbered days start on the
    first still to come (`SeriesDays.kt`): numbered from one, each with a time beside it or opening
    the next line, and nothing in words after the time. A date after "please note" or "also" is beside what the
    mail is about, and one whose sentence has something against it (10) does not count.
13. **Event labels.** "When", with a colon or as a table's cell, and its likes give only a day after
    the arrival, and only where a visit is named: in the subject, in the first three lines, or on a
    line beside it. A water cut, maintenance, and a parcel name none. They give nothing in a mail
    about a sign-in, a new or unknown device, a password, a payment, a card, or a transaction, which
    report when something happened, nor in one that asks to sign up or says that the place is
    closed. The labels of a stay or a trip form one
    group whose earliest day is the date. When it leaves and arrives on one day, the time of
    leaving or checking in counts. A return is no start. "Departure:" and "Arrival:" need a word of
    a trip or a stay, or a second label, and "Pick-up:" needs a car. A time or a station may stand
    between a trip's label and its date ("Departs: 09:30, Saturday"), and the date line under a
    trip's heading may run on to a station. A day under a heading with "From £49. Book now." below
    it is sold, not booked. An "order" silences no trip in a mail that speaks of a
    ticket, a seat, a train, or a flight. A date alone under a name counts in a mail about tickets, a
    booking, or a registration, or one that names the reader's seat, when it is the only day ahead
    and nothing else names a visit. A line that confirms a booking, or says that one was entered, and
    ends in a colon heads the date under it.
14. **Moved visits.** "Rescheduled to" or "for", "now takes place on", "verschoben auf", "reporté
    au", or "spostato al" with a day gives that day, also in a mail that says the visit is off, and
    the mail's other event days go. So does the present ("we are moving your appointment to", "wir
    verschieben das Gespräch auf", "spostiamo a"), "I'll come on Thursday instead", and a label such as
    "Your new appointment is:" or "Neu haben wir für Sie eingetragen:". So does a day alone on the
    line under "Dafür kommen wir …:" and its kin, when the text above it calls something off. "Wir
    müssen Ihren Termin auf … verschieben" counts too. A move needs no word for a visit when the
    sentence says that it is the reader's ("your check", "spostiamo Pepe") and keeps a time of day or
    "same time", while "we've moved our newsletter to Thursday" is none. A move in doubt ("might be
    moved", a question) gives no new day, and a moved deadline, payment, or delivery is no visit. What
    stands before a colon is an answer and leaves no doubt ("Sì, si può fare: vi ho spostati a
    domenica"). A booking stated again ("your new time is", "is replaced by") gives its day the same
    way, past words that took the old one.

    A day someone booked, paid, or must change by is no visit, and neither is the day a booking was
    confirmed or, without a time, the day the mail arrived. An event's time is read from right
    after its date, for a trip or a sentence also from before it, or from the "Time" row under a "Date" or an
    "Appointment" row. A visit that another rule read without a time takes the one a label puts right
    under its day ("Date", the day, "Heure", "15h00"). Italian "alle 13" after an Italian date is
    13:00; German "alle 13" counts heads. In "Doors 7pm, show 8pm" the show is the start. A range after "between", "zwischen", "entre", or "tra" is one time, and "4 o'clock in the
    afternoon" is 16:00. A time zone, by its short name or in words, drops the time.
15. **Tables.** A label alone on its line may take the date on the next line. It does not when the
    line above is another date's label, or could be a label while a second date stands alone within
    the next eight lines, and it never takes the first of a column of dates. A cell may hold the
    label without a colon when the line has nothing but the date and a time. A library prints "Due date:" once for each book, or "due" beside
    each title, so in a mail about a loan the earliest counts.

    A table's headings over its rows are read too (`HeadedRows.kt`, and `CellRows.kt` where the
    cells are known). The finder's reading of the
    HTML marks where each cell ends, empty ones and each column of a `colspan` or a `rowspan`
    included, and in
    plain text a tab or two spaces end one. The text the rules see is the same as without the marks,
    and no text the app shows has them. A cell that runs over more lines than one keeps them to
    itself: the next cell starts its own line. A heading is one of the listed headings of dates, or a phrase that a date is read by anyway,
    as "Verlängert sich am". Where the headings have cells, the value under a heading is
    the one in its column: an empty cell or one without a date gives nothing, and a row with more or
    fewer cells ends the table. A trip's row may name its day under "Date" and only a time under
    "Departure". Beside "Current due date", "New due date" counts. Where the headings have no cells,
    the dates of a row go to the headings of dates in their order, and a row with one date under
    more headings counts only for a trip. Of the bills or renewals in several rows, the earliest
    day that is not past counts, and rows of different kinds give nothing. A due date from a table
    needs a bill, a fee, money, a loan or a request to the reader somewhere in the mail, so the
    "Due" column of a project plan says nothing. A cell that lists days ("June 2, 4 and 11") names no
    one of them. A bare "By" or "Entro il" says nothing, but beside a sum to pay, in the row under it
    or in a column next to it, it heads the day to pay by (`BareLimit.kt`).

    A block of labels and values gives a visit, a trip or a show (`BlockDates.kt`, its words in
    `BlockWords.kt`): "Date" with a time within six lines, in any order, one per line, side by side,
    or as headings over rows, with a form's row of dots or a part of the day ("vormittags") between a
    label and its value. "Start", "Beginn", "Début", "Inizio" and "Departure" beat "Time", and
    both beat "Doors" or "Einlass". A time beside the day or alone under it counts too, under a
    start's label or in a mail about a ticket or a journey, where it stands after the arrival day.
    A "Departure" time also goes with the one day a mail names, but a receipt prints the day it
    arrives: a day with no label, or with a time only beside it, says nothing when it is that day.
    After a time's label "16.34" is a time, and a station may stand between. Of the days a trip
    leaves on, and of the rows of one day, the first is the one. A leg is read however its cells
    were cut (`TripLegs.kt`): a heading such as "Outbound" with its day over the first time within
    three lines, under a flight number or a table's headings; or a word for leaving, such as
    "Depart", "Collect" or "Andata", over a day of its own and then its time. Where a table has no
    column of times, the column of the place a trip leaves from ("Von", "From", "Da") has it.
    Where the way back is headed the same way, also with its own day in the same cell, or
    two ends stand side by side, as "Pick-up" and "Drop-off", that is a trip whatever the mail says
    of orders. Where the departures stand in one column beside a column of arrivals, the first row
    under them gives the time of the day the mail names. A flight's number and place may stand
    between its day and its time ("Sat 27 Mar, SK 418, Manchester 07:05 to Lisbon"). "New
    departure", "Your new train" and their kin (a "New train" that is not yours is news) give the new day when a time stands with it, and
    "New departure time" the new time. A line ruled under headings ends no table, and a first row
    that a break inside a cell cut short is still read. The subject, the first lines or
    the rows must name a visit, a trip or a show, and speak of no goods, payment, sign-in, survey,
    maintenance or numbered support ticket, nor be a mail that asks its reader to sign up. A gift
    voucher ("billet cadeau") is no ticket. An order or a total counts against it unless a ticket,
    a seat, a venue or the like stands there too. Headings over rows are judged with the whole table,
    not with the rows beside one, and a row that says it is off gives nothing.

    Of a table that sets "Before" beside "Now", only the "Now" column is read (`FormerColumns.kt`).

    A status (`Statuses.kt`) speaks of its own row. A row is left out when its "Status" cell, or a
    cell that is one such word, says paid, complete, refunded, or cancelled, and "not paid" or
    "open" keeps it. Where a mail lists one item as "Status: Paid" and another as "Status: Open",
    the settled line is not read at all.
16. **Doubts.** These give nothing:
    - an offer in the date's sentence, also something the reader would get for paying early;
    - a due date beside money that comes in or is taken without the reader, a moved deadline, or
      turned round ("nothing is due");
    - a due date on a bill that was cancelled or voided, needs no payment, or is taken back by a
      credit note named in the subject or a heading. It counts for this bill only: another number,
      or "this one replaces it", leaves the new bill due;
    - a due date on a paid bill, also one that still prints a due date ahead (see
      [Paid](#paid));
    - a due date in the minutes of a meeting, as the subject or a heading names them. "Recap" and
      "Zusammenfassung" name minutes only beside a word for a meeting;
    - a renewal or trial that was cancelled or will not renew, whoever ended it, also in a label
      ("Auto-renewal: Off") or a noun ("la résiliation de votre abonnement"). A line such as
      "Status: Cancelled" counts in a mail that speaks of a plan. "You can turn off auto-renew"
      ends nothing;
    - an event that was cancelled, not confirmed, or said not to take place ("findet nicht statt",
      "won't go ahead", "there is no class", "Friday's session is off"), unless the mail names its
      new day. "We have cancelled" counts when the booked thing is what was cancelled, not a fee or
      a setting beside it. A sender who asks for another day and says why (illness,
      "unfortunately") calls it off too, while "To arrange another day, call us" does not. A delay
      leaves the day. A practice that moved and the sender's own party silence nothing;
    - an event from a request, an offer, a quote, a price alert, a basket, a booking left
      unfinished or one that waits for a yes. The subject or heading must say so, or a sentence
      about this booking. A mail that says it is confirmed keeps its day beside any offer;
    - from a mailing list, any event, and any deadline unless the subject speaks of a bill, a
      payment, a subscription, or a trial.
17. **Agreement.** All mentions of a kind must fit one day. Of two instalments, each named as one,
    the earlier counts. Two different times leave an event
    without a time. A trial and a renewal on the same day are the trial.

### When a sentence hides a date

A real bill or a confirmed booking that disappears is the worst mistake, so a sentence hides or
takes back a date only when it states why. Paid, cancelled, ended, and nothing owed all ask the
same check (`Statement.kt`). These state nothing:

- a question, also one without a question mark ("Wurde die Rechnung bezahlt");
- anything asked, wished, allowed, or still to come before the fact ("please make sure", "bis",
  "veuillez", "receipt to follow");
- a condition or a rule ("if", "sobald", "au cas où", "when", "es sei denn", "außer eine Vorstellung
  fällt aus", a cancellation policy);
- anyone's case ("a booking that is cancelled", "passengers whose flight");
- a part of the whole ("partly paid", "£50.00 is missing").

A condition reaches over the rest of its sentence, a wish over its clause, so "Your booking is
cancelled, please call us" is stated.

### When a sender calls a visit off

A visit is also called off without a sentence that says "is cancelled" (`SenderCallsOff.kt`):

- the sender **must** call it off: we, I, "wir", "ich", "nous", "je" or an Italian verb form, a
  word for must, need to, forced to or regret to, then a word for cancelling or moving. The words
  between do not matter;
- the sender, or somebody the sender sends, **cannot** keep it (`CannotKeep.kt`): cannot, unable to,
  "nicht wahrnehmen können", then seeing, keeping or holding the visit or the reader, or coming on
  a named or written day ("nobody will be coming on 5 March", "non riusciamo a venire da lei").
  Another hour or another way ("not before noon", "not by car") leaves the visit. A question that
  follows ("could we do Friday?") leaves the news as it is;
- the **visit had to go**: "has had to be cancelled", "muss ausfallen", "a dû être annulé", "deve
  essere annullato";
- the reader is told to **stay away** from a closed house: "do not come on 11 March, we are closed".
  Without the closing it may only say not to come by car.

"We are moving your appointment" and its kin take the old day back too. A meal the sender shares with
the reader ("our lunch") is a visit. What does not take place on a written day is one, whatever it is
called. After the clause of a "cannot" stands only a reason, so "uns fehlt noch ein Teil" is no part
paid.

A reader who must or may cancel is none of these. Neither is a possibility ("we may have to"), a
rule with its notice ("24 hours", "vorher", "without a deposit"), a denial, or a sentence that says
the reader's visit is not affected.

What a sentence calls off can also be something else (`AnotherVisit.kt`): an older visit ("your last
appointment"), somebody else's ("den Termin von Herrn Meier", "has cancelled his lesson"), an
option, an extra, a booking fee or the shuttle bus, the sender's train, or only the room, which
leaves the day.

A call-off can also leave the reader's visit where it is (`Standing.kt`), in the mail that states it
and in a later one:

- it is a **rule** for a holiday ("während der Herbstferien findet kein Unterricht statt") or for bad
  weather ("nur bei Sturm müssten wir absagen");
- another sentence says that the **reader's own stands** ("yours is still confirmed", "für Ihre
  Buchung ändert sich nichts"). A call-off then counts only when it names a day or the reader's own
  visit. A plain "is confirmed" says nothing of this, since it may head a mail that goes on to cancel;
- the mail says that the reader was **rebooked** and leaves no day open: the cancelled train and the
  new one may run on one day, and the new one stays. This holds for the mail's own dates only.

### Paid

A mail asks for money when an amount above zero stands beside a label for what is owed or for a
new bill, or when it asks the reader to pay. Such a mail keeps its bill unless a sentence states
that this bill is paid:

- by "this invoice" or "your bill", or "damit ist die Rechnung beglichen";
- by its number, which the mail also gives elsewhere;
- by the sum it asks for, told in the past below that sum ("£84.17 went through"). Money that
  went back or paid something else does not count;
- by its state ("Payment status: Completed", "No payment needed");
- by a payment the reader has set up ("your payment is scheduled"), unless the mail asks to pay.

What a bill says beside itself is not about it. A block headed by the last bill ("Last month",
"Letzte Rechnung: …") is left out up to the line that comes back to this one or says what is owed.
The sentence after a question about having paid ("Already paid? Then there's nothing to pay")
answers that question and states nothing.

A mail that asks for nothing is also paid by news of a payment: a receipt, "paid in full", "Paid
on" with a day that is past, a balance of zero, or an amount paid that equals the total. News that
names another time ("last month", a month, "Quittung Dezember") is about an earlier bill, and so is
a zero or a payment that stands before the amount owed now, or a paid day before the bill's own day. A subject follows the same rules and gives way to a body
that asks for money. "Not paid" is the opposite of paid.

A later mail of the conversation can say it in more ways (`MoneyArrived.kt`): the reader's money came
in ("your transfer landed", "we can see your payment"), an insurer paid, nothing is left to do, the
account is clear, or the bill was a mistake and can be ignored. "Not yet", money that goes to the
reader, a part of the sum, and another month's bill do not count.

Each date keeps the words it was read from, at most about 120 characters, with the place of the
date in them. A body is quoted before the subject.

Raise `DATE_FINDER_VERSION` when a rule changes, so mail on the device is read again.

The reader takes direction marks and other hidden characters out of the subject and the bodies, so a
quoted date cannot reorder what the app shows around it.

## Which date shows

`counting` takes the first date of a mail that is not over, today included, by the day the mail
prints. On one day, a date without a time comes first, then the earlier time, then a due date, a
trial's end, a renewal, and an event.

An event today or tomorrow also puts its conversation [on top of the
Inbox](inbox.md#tickets-on-top).

A mail counts while it is in a mailbox other than Trash, Spam, Sent, Drafts, and Scheduled, the
same roles that raise no alert. A mail that is also in Spam counts as spam.

In a conversation, `conversationDate` goes from the newest mail that counts to the oldest and takes
the first date that is not over and that no newer mail speaks for. Every action works on the mail
that date is in.

**An event today or tomorrow comes before any later day.** When the first date found is on a later
day, the walk goes on: an event today or tomorrow in an older mail that counts, and that no newer
mail speaks for, wins over it. Today's flight stays before the bill, and before a flight home that
was booked by itself and mailed later. So a row on top for its ticket says the ticket's day, and the
strip has its ticket. A deadline on an earlier day or on the same day
keeps its place, as within one mail: a bill due today shows although the ticket is for tomorrow. An
event that was [put away](inbox.md#putting-a-ticket-away) keeps its date and loses only its place on
top.

Until the server has given the conversation, the list's row supplies the mails that
no page holds, and their mailboxes, so a load that fails or an offline copy loses no date. The row
holds every email of the thread (`MailConversation.emails`, newest first), in every folder, so a
row and its open mail name the same date. Offline, the device holds too little of some mails for a
page, such as an older one that was archived. Its date still shows, and the sheet can change or
remove it. The Read view cannot turn to that mail.

The rule takes two things from each mail, apart from each other: what the mail **said**
(`MailStatement`, from `MailDates.speaksFor`), and which of its dates **may show**. It said every
date it was found with and those the user made of them, also the ones that were later moved or
called off by number, removed, or put away. So narrowing what may show never changes what a mail
speaks for, or whether it repeats an older one.

A newer mail speaks for older dates of a kind:

| The newer mail | Older dates of that kind it speaks for |
| --- | --- |
| names a date of the kind in words, also one that is over | all |
| names a date of the kind from booking data, with a number or without | those without a booking number |
| had its dates of the kind removed by the user | all, until Undo |
| takes a date back in words (`Withdrawal`) | those on the day or in the month it names, or all when it names neither |

**A reminder is no replacement.** When a newer mail gives a day that an older mail also has for that
kind, it repeats the older mail, which then keeps its other dates of the kind: "Your flight is on 12
March" under a confirmation for 12 and 15 March leaves the return flight. The repeated day is the
newer mail's to show. This holds for each older mail by itself, so another one without that day is
still spoken for. It compares the days the mails name, so a day the user changed still repeats. A
day the user changed in the older mail stays when a reminder names the old one, and goes when a
newer mail names another day. Removed dates speak for all.

Mails that share a booking number of one verified sender count as one older mail here, since each
says what that booking is. When the outbound flight moves to 13 March, a reminder for 13 March
repeats the booking, and the return flight of the confirmation stays.

A booked date is moved or called off by its booking number (see [Booking data](#booking-data)), so a
boarding pass for the outbound flight leaves the return flight of the older confirmation. A date the
user changed counts as what it was read from. When they moved it to another day, it also speaks for
the older mails' dates of its booking number on the day it was found with, so the old day does not
come back from the confirmation. Another booking on that day stays. A mail that does not count speaks
for nothing. Within one mail nothing changes: its soonest date ahead counts.

**A visit called off in words** (`withdrawals`, kept in `FoundDates.withdrawals`). "Ihr Termin
wurde abgesagt" names no day, but the mail it answers still shows one. A cancellation and a move
both count, in the subject or in a sentence about a visit or a booking, whatever booking data the
mail holds, and so does [a sender who calls it off](#when-a-sender-calls-a-visit-off). A withdrawal notes a move to a time that the mail has (`moved`), which matters for the
mail's own [calendar file](#calendar-files). A rule for every visit, a condition, one seat, ticket
or passenger of several, and a denial ("has not been moved") do not, by the check of
[when a sentence hides a date](#when-a-sentence-hides-a-date). It takes the sender's word only when
the server verified them, and it counts within its conversation only. A mail that names a visit's new day gives that day
from its words (see [Dates in the words](#dates-in-the-words)). A line such as "Status:
Cancelled" takes the visit back when the mail names one.

A call-off takes the **day** its sentence names, so a visit on another day stays. The mail that
states a visit and a later mail ask the same (`Taken.kt`): in the first, a visit goes only when a
call-off names its day or names none. "The July day was called off" takes only a visit in July. The
day stands in the clause that calls it off, where one does.
A day the sentence says stays, moves to, or was cancelled on is not it, and two named days give two.
A day without a year is read as the finder reads it, and a day gone by is another day. Without a day
it can mean, every event goes. In a later mail, one leg of a trip goes only by its day, a cancelled
order takes no visit, and a mail that ends a plan takes none by its subject.

**In doubt, the older date goes** (`InDoubt.kt`). A conversation must not show a date that may be
gone, and a sender has more ways to say so than any list holds. So in a later mail a sentence with a
word for calling off or moving takes the visit back, when it is the sender's news (first person, or
the thing done) and nothing clears it. A mail's own date does not ask here. It is cleared by:

- a condition, a rule for anybody, an offer to the reader ("you can cancel online"), a possibility,
  a denial and a question;
- **another thing** (`OtherThing.kt`): the word is done to something named with "the", "my", "our"
  and the like that is no visit ("I moved the sofa", "we are postponing the fence"). The reader's own
  ("your check"), a name and a pronoun are none. A bill, a payment or an order takes no visit with it;
- somebody else's, an extra, or one of the cases above under
  [when a sender calls a visit off](#when-a-sender-calls-a-visit-off).

A day given up for another is taken back too: "I've put you down for 18 instead of 11 February".

Many senders use no such word at all. A later mail also takes the visit back when it:

- **says no to a day** (`DayFails.kt`): "Thursday isn't going to work", "am 28. geht es nicht". Only
  small words may stand between the day and the "no", so a lift that is out of order on Thursday
  leaves the visit. A sender's place that is closed on a day, or until further notice, counts too; a
  closed car park or a closed afternoon does not;
- **gives the visit up** (`GivenUp.kt`): it takes note of the reader's cancellation, took the reader
  off the list, gave the place to someone else, or says that something came up;
- **gives another day** (`AnotherDay.kt`): "as discussed, we'll see you on Thursday 4 February". The
  finder may not know the words around the new day, and the old one is wrong all the same. So every
  day but the named one goes (`Withdrawal.except`). A deadline, an offer, a question, and a second
  visit ("your next one") replace nothing;
- **shows two weak signs** (`WeakSigns.kt`): an apology, somebody ill, something broken, a refund, a
  "no" near a day, talk of another day, a promise to be in touch. One alone says little. At least
  one of the two has to be of the visit itself, so "sorry, the card machine is broken" leaves it.

A sentence that keeps the visit outweighs a call-off without a day: "yours stays as it is", "the time
is the same", "looking forward to it", "see you on Thursday" (`Standing.kt`).

Wordings that none of these knows still leave an old date on screen. A mail that names the new day in
a form that the finder reads is always right, since the newest date shows.

A newer mail also takes back:

- **The due date**, when it says that this bill is cancelled, credited, settled or paid, by the
  rules of [Paid](#paid). A failed or part payment, a rest that is still open, a deposit and thanks
  in advance take nothing.
- **The renewal and the trial's end**, when it says that a plan or a trial was cancelled or has
  ended, or no longer renews. "You can cancel" and a changed or upgraded plan do not.

## The strip

The Read view shows the date on a strip: "Due Fri 29 Jan", "Renews Wed 3 Feb", "Trial ends Mon 1
Feb", or for an event "Fri 12 Mar, 20:00". The time is the one the mail prints, and the year shows
when the day is in another year and six months or more ahead, so a day in January needs none in
December. The pill, Upcoming, both sheets, and reminders follow the same rule. The second line
counts the days: "Today", "Tomorrow", or "In 5 days". For a date in the calendar it says "In your
calendar" instead. Both follow the clock, so the strip counts down at midnight and leaves once the
day is over. While the conversation of a deadline waits for a [reminder](reminders.md), the line
names it in place of either: "Reminds you Thu 28 Jan, 8:00".

The strip keeps its height as the second line changes on a screen 360 dp wide or more. On a 320 dp
screen a longer line, such as "Reminds you Wed 29 Sep, 23:55", puts the button on a line of its own,
and with large text the line can take a second one. The strip then grows on the layout-change motion.
Nothing is cut.

The strip has at most one button. An event that can still be added has **Add to calendar**. From
the day before an event it can have [**Open ticket**](#the-ticket) instead. A deadline has
**Remind me**, or **Change** while a reminder waits, wherever the message menu offers Remind me.
Both open the app's one [Remind me sheet](reminders.md#what-the-user-sees), and a deadline already
in the calendar keeps them. `dateFace` chooses the second line and the button.

A date that only a mail's own [calendar file](#calendar-files) gave has no strip on that mail while
its invite card shows or may still come, so the two never show together. Once it is known that no
card comes, as offline, where every calendar is read-only, or for the user's own invitation, the
strip comes in like any other, with **Open ticket** on the day.

A one-time code, a parcel, or an invite takes the strip's place on its page. While the list's row
tells of one, or the invite's file is still being read, a date that is not on screen waits, so that
it does not show for a moment. In a conversation the
strip sits above the thread strip. For a single mail it replaces the newsletter and "Also in"
strips. A date that is read after the body shows fades in as its room opens. The page under the
strips gets the new room once, at the end, since an HTML page lays out again for each new room.
When a date's strip goes, the page keeps its room until it is turned or the mail is closed, so the
end of a long mail does not drop.

## The sheet

A tap on the strip, which screen readers hear as "Show the date", opens `DateSheet`. Under the
date it quotes the mail's words with the date marked, or says "From the booking data in this mail".
The sheet belongs to the date it was opened for. It closes and changes nothing once that day is
over or the mail no longer has that date. It does not come back when the screen is recreated.

Its rows are **Change date**, **Add to calendar** or **Remove from calendar**, and **Remove date**.
Add to calendar is left out when the strip behind the sheet has that button.

`DateSheet` takes the date and callbacks and knows neither the Read view nor the list.
`MailDateSheet` connects it to the dates and the calendar, so a list row's
[date pill](inbox.md#message-rows) opens the same sheet over the list.

## The calendar

**Add to calendar** asks the calendar first, then opens a sheet with the title, the day and time,
and the calendar, and **Save** writes the event. The title is the booking's name, else the mail's
subject, at most 200 characters. The calendars are those of the mail account's own login that the
user can write to. The one that already holds the event is chosen, else the default, else the
first.

- **The time.** An event starts at the time the mail prints, turned into the device's time zone when
  the mail names the place's offset. It lasts as long as the booking data says, else an hour. An
  event without a time takes its days, and a deadline takes its day and blocks no time
  (`MailDate.span`).
- **One event.** The event's uid is a hash, the same on every device, so saving twice writes one
  event. A booking is one event whichever of its sender's mails names it; any other date belongs to
  its mail. A date from a calendar file takes the file's uid. When booking data names that date too
  and nothing is under the file's uid, the booking's own uids are looked up, so a mail with a file
  finds the event an earlier mail of the booking added. A booking with two dates gets one uid
  per day, else one uid for its number alone, and both are looked up, so a confirmation and a
  reminder find each other's event (`DateUids`). Two mails that each give one of the two dates read
  as one date that moved, until a mail that names both was read. No server is asked to write to
  anybody.
- **What the device knows.** A date is looked up when a strip or a sheet shows it. An event that starts where the date
  does marks it saved, also one saved on another device, and a missing event unmarks it. An event
  someone moved elsewhere changes nothing.
- **Travelling.** The device keeps the event's time zone with it (`SavedDate.zone`). A time without
  an offset stays that zone's, so **Change date** after a trip still finds and moves the event.
  An event in UTC names no place, so its times are the device's.
- **Quick taps.** A change shows at once and is sent behind it, one at a time, and only the newest
  of several is sent (`DateEvents`). A refused one goes back, with "Couldn't add it. Try again." or
  "Couldn't remove it. Try again."
- **Offline.** A tap on Add to calendar says "Couldn't add it. Try again." and opens nothing.

**Remove from calendar** destroys the event and leaves the date. **Remove date** takes the date off
the mail and leaves the event.

**Somebody else's entry.** Under a file's uid the calendar can hold the file as the user imported
it. The app changes or removes an event under a file's uid only when this device added it, from the
sheet or the card (`SavedDate.written`). Any other counts as being in the calendar: the strip says
`In your calendar`, nothing is written, and `Remove from calendar` is not offered.

**A meeting or a series.** An event that has participants or repeats is one the user made their own.
The app changes nothing about it: **Change date** leaves it, **Remove from calendar** is not offered,
and the strip still says `In your calendar`, wherever the event is.

### The phone's calendar

A login without calendars, or with none it can write to, gets Add to calendar only where the phone
has a calendar app (`PhoneCalendar`). The button opens that app with the title and time filled in.
What the user does there is not known, so the strip stays as it was. When the app does not open, a
toast says "Couldn't add it. Try again." and the button stays. The phone is asked about its app each
time a date opens. iOS has no such app wired, so it offers nothing for these logins.

## The ticket

From the day before an event until its day is over, a mail with exactly one PDF has **Open ticket**
on its strip, other files aside. It opens the file as a tap in the files panel does, with the same
toasts. In a conversation the ticket is in the mail that holds the date, whichever page is on
screen, so that mail is loaded if the user has not turned to it. While a mail that lists files
loads, the strip has no button, so that one does not turn into another. A mail that lists none is
loaded too, because the list names files only where the server flags the mail, which it may not do
for a PDF shown inline; its strip offers Add to calendar meanwhile. The sheet keeps Add to
calendar.

## Changing and removing

**Change date** picks a day from today to five years ahead, or to the date itself when that is
later. A date with a time then picks a time, starting on its own, with its odd minute if it has
one. The new date keeps its kind, title, source, and length.

A mail's offset that is not the device's at that time names another place, and stays. The device's
own offset names none, so on another day the time counts as local: a concert at 20:00 stays at
20:00 past a clock change. In an hour the clocks pass twice, both offsets are the device's. `MailDate.found` keeps the day the mail names while the
user's day is another one. Confirming the same day and time saves nothing. A day picked before
midnight that is past by the time the time step is confirmed brings back the day step.

The date's event moves along when it still starts where the date did. One that someone moved in the
calendar stays there. A move that is refused keeps the new date and says "Couldn't move it. Try
again."

**Remove date** takes every date off the mail at once, so a return flight does not take the place
of the outbound one. The toast says "Date removed", and **Undo** puts the dates back as they were.
In a conversation, older mail's dates of the same kinds stay away too, so a reminder's removal
does not bring back the invoice's date. An older date of another kind can then show. The decision
keeps the removed kinds (`DateDecision.removed`), so this holds after a newer finder reads no date
in the mail, and the decision then lasts five years past the last day it took.

`MailDates` saves both decisions before they show, and a later read of the mail or a newer finder
does not undo them.

## The Upcoming page

`MailScope.Upcoming` is every conversation whose date is today or later, of every kind, from every
folder that counts. `UpcomingSource` in `feature/inbox/data` gives its rows. It takes the mails with
a date still coming from `MailDates`, reads their rows with `MailSource.rowsOf`, and keeps the date
`conversationDate` names, so a row and its open mail name the same date. The soonest comes first. On
one day a date without a time is before the times, and equal ones stand as they arrived, newest
first. A ticket [put away](inbox.md#tickets-on-top) stays until its day is over.

A load brings each of those logins up to date first, so mail that was moved, deleted or read on
another device shows as it is now. An account that is out of reach keeps its rows from the device,
with the usual notice. The device knows every row, so the list is complete after one load and has
no further pages.

A date the user changes or removes moves its row at once. Dates found while the page is open come in
once they have held still for a second, so reading mail ahead does not load the page for every
mail. A date that passes at midnight stays until the next load.

A row names its date where other lists show when the mail came, in the words of its
[pill](#which-date-shows) and without the symbol: "Due tomorrow", "Tomorrow", or "12 Mar". The words
stay in the stronger text color on a read row, TalkBack reads them in that place, and the row has
no date pill. Code and parcel pills, marks, and folders show as on every list. The page has no
headings and no count, and the date sheet opens from the open mail.

Upcoming is not a folder, so filing leaves a row where it is. Archive, Move, and Read later do their
work, and the row shows its new folder at once, so Archive is not offered again. Once the server has
saved the change the page loads again, and the row shows from wherever the mail now is. A refused
change takes back only what it did, so a Read later chosen meanwhile stays, and so does Undo. A
swipe settles back. Mail opened from the page closes when it is filed, as from any list. Lists say
whether they keep filed mail with `MailScope.keepsFiled`.

Trash, Spam, and deleting take the row off for good. The mail of its conversation that stays where
it is, such as a booking behind the reply that was deleted, loses its coming dates as with [**Remove
date**](#changing-and-removing), so the next load does not bring the row back. Undo gives the row
and the dates back, and so does a refusal by the server. It takes one toast, the move's own. This is
for the whole row, from a swipe, the menu, a selection, or the open mail's bar. **Delete this
message** takes one mail and leaves the conversation and its dates. In every other list Delete and
Spam keep the dates and put the tickets of the mail that stays away from the top of the Inbox.

`ListBase.upcoming` names the page: "Upcoming", with "Search Upcoming". Of the user's filter pills
it shows Unread and Attachments. The filter panel has no sort, since the order is that of the dates
(`ListKind.Upcoming`). Its search looks through the page's own rows. Without a date still coming it
says "Nothing coming up" and "Dates from your mail will appear here." under the calendar symbol.
Rows don't tell a mail's size or its Bcc recipients, so a filter on either shows no row, as on
Reminders.

## Booking data

Shops, airlines, and hotels add schema.org data to mail for apps. `schemaItems` in
`core/messages/data` reads it, from JSON-LD scripts and from microdata, in one form; parcel
tracking reads the same items. It looks at the first 200,000 characters and returns at most 50
items. It drops JSON nested past 32 levels and microdata nested past 64 elements. In a body that is
cut at the limit, a microdata item still open there is left out.

**What counts.** Reservations of an event, flight, train, bus, boat, lodging, restaurant, rental
car, or taxi, also inside a `ReservationPackage`. A bare `Event`, `Flight`, or `Invoice` does not,
since newsletters add them to advertise.

**Stamps.** A date or a date and time such as `2027-03-12T20:00:00+01:00`, `…+01`, `T8:00`,
`20270312T200000`, or `12.03.2027 20:00`. When a reservation writes a start that nothing can read,
and no reservation of the mail says more, the words give the event instead.

**Status.** A reservation without a `reservationStatus`, or a confirmed one, counts. A cancelled
one, or one whose event is cancelled or postponed, gives no date and is listed in `calledOff`, with
the day it was for. Any other status, such as pending, gives nothing.

**Cancelled in words.** A booking the data does not call off is off all the same when the subject,
or a sentence about it, says it was cancelled (cancelled, abgesagt, storniert, annulé, annullato,
disdetto) or does not take place, or the subject confirms a cancellation
("Stornierungsbestätigung"). A sentence that names a booked day takes only that day's bookings. Any
other takes all of them when it speaks of the whole booking, or when there is only one. What is
taken gives no date and is listed in `calledOff`. Where the data marks a reservation of the mail as
cancelled, the words add nothing. These silence nothing: a moved or rebooked trip, whose data holds
the new time; a rule, as above; one passenger, seat, ticket or leg of several; and "your flight was
cancelled" when the mail books two.

**Time.** A time with an offset such as `+01:00`, or with none, is the clock as the item writes
it. Many shops write a local time and mark it as UTC, so for `Z` and a zero offset the mail's text
decides. The instant then has two readings: the clock as written, and the clock on this device.
*Beside* a day means on a line that prints it; when that line has no clock, also on the line before
and on the two after. The line before does not count when it ends an earlier day's block, such as
the arrival of the leg before, and this day's clocks follow. A reading is confirmed when its day is printed and its clock is the only one
printed beside it, leaving aside the item's own end. A date without a year counts when day and month
fit, and one with two readings when either fits. A date in a deadline for cancelling ("free
cancellation until 11 March") confirms nothing.

Some clocks say nothing about the start and are left out first: those for a gate, boarding, the
doors, a desk, an order, cancelling, opening and closing. So is a check-in, except for a stay, and a
trip's arrival. A clock is named by the words before it on its line, or by the label above it.

| The text | Result |
| --- | --- |
| confirms one reading | that day and time; the offset is the device's, or `+00:00` where the item writes it |
| confirms neither or both, and prints one of the UTC day and the days around it | that day, without a time |
| confirms neither or both, and prints none or several of those days | nothing |

Clocks are read as the phrase finder reads them: "20:00", "8 pm", "20h", "20 Uhr". "20.00" needs a
word of time beside it, such as "um" or "at", and is no amount.

Midnight in the item means a day without a time. For a booking other than a stay, it is a time when
"0:00", "00:00", "0 Uhr", or "midnight" is printed beside the day.

**Bounds.** A start before the day the mail arrived, or more than five years after it, gives
nothing. A length of more than 60 days, or an end that is not after the start, is left out. A
flight, train, bus, or boat has a length only between two offsets other than `Z` and zero, or two
ends read on the device's clock, since its two local clocks can lie in two time zones.

**One booking.** Each entry of `reservationFor` is a reservation of its own. Those with the same
start and title, such as two passengers on a flight, make one date.

`booking` names the same booking in a later mail: the `reservationNumber`, else the `reservationId`,
with the leg of the trip. A flight's leg is the digits of its number, without the airline's code and
leading zeros. A train's or bus's leg is its number. Without a leg the title stands in, and with
neither there is no key. `calledOff` names the key and the day the item writes, and leaves out a
booking that keeps a date that day in the same mail.

## Calendar files

A ticket often comes with an `.ics` file. The open mail shows its invite card, and an event to keep
also gives the mail a date for its row, the top of the Inbox, and Upcoming.

**Which files.** The mail's first calendar file, the one the card shows, up to 128 kB, from a
verified sender, and not on a forward unless forwards count. The server reads it with
`CalendarEvent/parse`; the app has no iCalendar parser. A server without that capability, or an
account without calendars, gives nothing and is asked nothing.

**An event to keep** is one event in the file, neither repeating, by a rule or by listed
occurrences, nor a single occurrence, neither cancelled nor tentative, without a method or with
`publish`, and with no participants besides its organizer, where one without an address counts
(`FileEvents.kt` in `core/calendars/data`, which the card reads too). A meeting invitation gives no
date, whatever its answer. The card offers **Add** for some files that give no date, such as a
repeating event.

**The date** holds the event's day, time, length, and offset, its title up to 200 characters, and
its uid, with `ics:` and the uid as its booking. A named time zone keeps that place's clock. A time
in UTC names no place, so it is read on the device's clock, as on the card. A start before the mail
arrived or more than five years after it gives nothing, as do an unknown time zone and a uid over
1,000 characters.

**A file beside words that take a visit back.** A cancelled visit loses the file's date when the
words name its day or no day. A moved one keeps it, since the file has the new time, also on the day
the words name, as when only the hour changed. "Moved", "rescheduled", and "cancelled and
rescheduled" say so by themselves. "Postponed" needs the mail to
say where the new time is: something attached, or a new day. A mail that says the new date is still
to come, or asks the reader to arrange another day, loses the file's date. A booking that what is
attached replaces keeps it. The older mail of the conversation loses its day either way (see
[Which date shows](#which-date-shows)).

**Booking data and file.** When booking data names the same event, one date stays, as the data reads
it, with the file's uid. The two are the same event when they start at the same time, or up to 15
minutes apart on one day under titles that agree, or with a booking that has no title. Where only one
of them has a time, the day and the titles must agree. Titles compare without case and accents. A
file that cancels such an event contradicts the data, so the mail gives nothing for it. Data that
only calls a booking off adds no date from the file.

**Later mail.** A file of the same sender with the same uid moves the event, and one with the
method `cancel` or a cancelled status calls it off, by the rules of
[a later mail](#a-later-mail-about-the-same-booking).

**One event in the calendar.** The card and the date sheet use the file's uid, so what one saves
the other finds, on every device. The card records what it adds, at the file's day and time, and
in the file's time zone. After **Change date** the date is apart from that event, so the sheet
offers **Add to calendar**, which moves the one event. A change from the sheet makes an open card
look again.

**When it is read.** After a body is saved or read ahead, up to five files a request. The record
keeps the file waiting until the server answered, so a finder that reads the body again keeps the
answer and asks nothing. A server out of reach leaves it waiting: it is asked again after a later
list load once nothing else runs, the login whose last such turn lies longest back first, and
after the next launch. A file whose answer cannot be read
three times is left until the next launch, but when the server reads none of several, that counts
against none. An error for the method itself, such as `serverFail`, says nothing about the file and
counts against none, so that file is asked about again. A file the server stopped answering at is asked for after the others too, and on its own.

## Trying to break it

`BreakingDatesTest` holds sentences that look like a date and mean something else, and
`HostileDatesTest` holds input made to slow or crash the finder. The four `…CorpusTest` classes
hold whole mails in each language, every bill with the footers senders put under one. When a real
mail reads wrongly, add it with made-up names to the corpus of its language, and fix the rule
rather than the sentence.
