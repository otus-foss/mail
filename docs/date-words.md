# Dates in the words of a mail

How the device reads a date from the text of a mail, and when a later mail takes one back. [Dates in
mail](dates.md) says what happens to a date once it is found.

`findWrittenDates` takes a `DateMail`: the subject, each body part as text, the day the mail
arrived, and whether a mailing list sent it. It reads English, German, French, and Italian. It gives
a date only beside a phrase or a sentence that says what the date is for, or for an event when the
whole mail says the reader has something (point 12). Words match without case or accents, and an
umlaut also as "ae", "oe" or "ue" (`foldedRegex` and `wholeWords` in `core/text`). It gives the
soonest first and at most one of each kind. A wrong date is worse than none, so any doubt gives
nothing. A mail that gives nothing here can still go to the optional [date model](date-model.md).

The caller passes the sender's own words. It leaves out quoted mail and forwards, and decides
whether the sender can be trusted.

1. **Reading.** A source is read up to 64,000 characters, and a line the cut may have broken is
   dropped. The first eight bodies are read, 128,000 characters between them. The reader cuts each
   part before it looks for quoted mail or a code: text at 128,000 characters, at a line's end, and
   HTML at 200,000, which is what booking data reads, between tags. A line past 2,000 characters is
   read in pieces. A source with more than 100 dates is a table or a calendar and gives nothing. A
   line that stands many times is read once, and judged once wherever a rule does not ask where it
   stands. The subject of a reply or a forward is not read.
2. **Paragraphs.** A plain text's line breaks are the writer's or the wrapping's, and width tells
   them apart, not words (`WrappedLines.kt`, shared with sign-in codes). A text is wrapped when
   several lines come close to one longest width, between 50 and 100 characters. There a break is
   the wrapping's when the first word of the next line would not have fitted. A line that ends in
   one space goes on, as `format=flowed` writes it, and so does a long line that ends in a lowercase
   letter or a comma and goes on in lowercase, or in a number and more lowercase words. A blank
   line, a bullet, a label at the start, a table's cells, a quote and a signature end a paragraph. A
   long line that ends on "by", "bis" or their like, with a weekday under it, goes on too. HTML read
   as text was never wrapped, so its widths are not looked at.
3. **Written dates.** `2027-01-29`, dotted day first (`29.01.2027`, `29.01.`), slashed or dashed
   with a four-digit year, and month names. `10/12/2027` keeps both readings until another mention
   or a weekday settles it. A date without a year is the next such day within 184 days, or 366 for a
   renewal and for a date with its weekday. A renewal date without a year that passed within the
   last 31 days gives nothing. A date before the arrival, more than five years after it, or on the
   wrong weekday does not count. "Do" and "So" are German weekdays only before a day written with a
   dot ("Do, 22. Januar"), since "we'll do 22 January" is English. How far ahead one of the two readings lies does not settle them, so
   "10/12/2031" stays open too. A weekday and a day of the month with no month ("Thursday the 14th",
   "den 29.") is the next such day that falls on that weekday (`WeekdayDates.kt`). A list of days
   that writes its month once ("5, 12 et 19 mai", "March 4, 11 and 18", `ListedDays.kt`) is one date
   whose days come one after another: the first still to come speaks, and never the last. A sentence
   that calls such days off takes back each of them. Two days need "and" or its like, and a stretch
   ("between 5 and 12 May") is no list. "May" is the month before a number and behind "for", "in",
   "your" and their like ("your May invoice is due"), and else the verb, as it is wherever "be",
   "have" or "not" follows (`MAY_VERB`).
4. **Phrases.** Each kind has its own phrases, in `DuePhrases.kt`, `LimitLabels.kt`,
   `RenewalPhrases.kt`, `TrialPhrases.kt`, `EventPhrases.kt`, `TravelLabels.kt`, and
   `ComingPhrases.kt`. Only a colon, a dash, a weekday, an amount, a time, and up to three small
   words may stand between a phrase and the date after it. Some phrases may follow the date, in the
   same clause: no comma, colon, "and" or "or" between them, and at most five words. "On 3 February,
   your plan renews" keeps its comma.
5. **Sentences and labels.** A label with its value ("Due date:", "Zahlbar bis:", "Check-in:") is a
   clear statement and needs little more. A sentence needs more: a deadline has to ask (6), and a
   visit has to show what it is, whose it is, and when (10). Only a visit without a time is still
   read against an allow list, where an unknown word means no date (11). A cell's border is a colon
   (`Cue.kt`): a label that ends its cell, with another cell behind it, is read as "Label:" is,
   whichever rule reads it, and so is a label alone on the line above its value.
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
   transfer it by …?", "Schickst du mir … bis …?", "Me li mandi entro …?"), which may end in a colon
   when a list follows. "It must be paid" asks when the sentence before names the bill, or the
   subject does when the sentence opens its paragraph. The same holds for "pay by", "reply by", "no
   later than", and their kin when they are no label. In "let us know by Friday if you are coming"
   and in "whether … and if", "if" asks nothing, "if possible" and "even if" are no condition, and
   "if you could … that would be great", "wäre super, wenn ihr … könntet" and their French and
   Italian kin ask, as "we'd be grateful if you could" does. An asker, the asked, and "to" ask with
   any adverb between ("le chiedo gentilmente di", "nous vous invitons à"). What is left to pay ("il
   reste CHF 40 à payer") is owed. "jusqu'au" and "fino al" are limits only after a verb of paying,
   sending, or handing in. German "bis" is "until" too, so a request beside it has to name something
   done once (`DoneByThen.kt`): "bitte senden Sie … bis", not "bitte parken Sie … bis" or "wir
   bitten um Geduld bis". In every language, what a request wants kept, left free, or done by nobody
   goes on until the day and is not due on it. A paper needed back, "ich ersuche um" and an Italian
   command with its object ("rispediscilo") ask. "You can pay …" after a question instructs and
   answers nothing. A purpose ("so the kitchen can order", and any "so that") belongs to nothing that
   is asked, and a request does not reach past a semicolon, in either order. "Pay for your order"
   speaks of an order that is placed and lures nobody. A parted German verb may end past a comma ("bis Freitag
   wieder mit"). A questionnaire counts when the mail says what cannot happen without it, or asks to
   have it handed back and seeks no opinion and offers no prize. These ask nothing:
   - "please note that" and its likes, and a day until which the sender stays closed;
   - someone else who acts ("we will send it by", "must be paid by the landlord by"), a condition, a
     word for cancelling, or a negation beside the verb;
   - "must be filed" and its likes without "your", "this", or a form in the sentence;
   - a reward for acting early ("nous vous offrons"), which makes the day an offer's;
   - a question that the mail answers right after it, or one about a survey, feedback, a review, a
     demo, or a call.

   "Could you … by … please." asks with a full stop too, and "please let us know by … if you can
   come" asks. "I need your", "ich brauche eure", "il me faut votre", and "mi serve il" ask when a
   paper or an answer and then a word for the limit follow in the same sentence (`NeededBy.kt`).
   What the reader is asked to tell somebody else ("tell Anna that she has to pay") is not theirs. A
   wish to be rated and a lure ask nothing.

   "can" and its kin grant when no question mark ends the sentence, and silence a date only when
   they govern the verb asked for. An "or" or "and" before another "can" starts a new clause, as in
   "pay by 1 February or we may take action".

   An Italian bill may say what can be done: "Può pagare con bonifico entro il" asks, when a word
   for how or what stands before "entro" and no discount comes with it. Papers that are "à renvoyer"
   or "da inviare" by a day are due, also those of an application that the reader's own title names.
   So is a paper or a fee that "va consegnato", "vanno presentate", or "devono essere versate" entro
   a day, also after "si ricorda che". One that is nobody's ("nessun modulo"), a firm's, handed in
   by somebody else ("va compilato dal medico"), or coming back to the reader ("a voi") is none, and
   neither is a parcel that "va consegnato".
7. **Something due.** "due", "payable", "fällig", and their kin need a word for a bill or a form
   unless they label, since a baby and a version are due too. A day fixed for the reader's own paper
   is due ("le délai pour déposer votre déclaration est fixé au", "il termine per presentare la
   dichiarazione è fissato al"), one for a candidature or an offer is not. "Faites votre déclaration
   avant le" commands, and "senden Sie uns den Fragebogen bis … zurück" asks for a form back, unless
   the mail seeks an opinion. A sum earlier in the sentence names what is due ("£40 for February,
   due on"), and a sum beside "Échéance" makes it a bill's. "deadline" needs something to hand in or
   answer, also with words between ("the deadline to enroll is"). "return by", "register by", and
   "sign up by" need something borrowed, filled in, or attended, and a petition asks nothing. A word
   for what is due and a word for the limit count as one phrase ("due no later than", "zahlbar bis
   spätestens", "à régler au plus tard le"), and say nothing of what is due by themselves. A "filing
   deadline" or a "deadline for" something is told to everyone, and counts only as a label, or when
   its sentence names the reader or a request stands in it or the next. "You have until … to" counts
   before paying, returning, replying, sending, enrolling, or submitting, not before claiming.
   "scadenza" needs a word about a bill in the sentence, beside it, or in the subject. "Échéance:"
   with its colon is a bill's unless a contract or a card is named ("assurance" beside an amount "à
   payer" or "à régler" names what the bill is for), and without a colon it needs the
   bill. A job advert's closing day is no due date. Nor is a day that "was due" ("était à régler",
   "era da pagare"), a bill the sender says they have to pay ("J'ai une facture à payer"), a birth's due date,
   an "Einsendeschluss" with nothing to hand in, goods of an order to send back, or work someone
   else takes on ("Our accountant is on it", "Dora pays it"). Nothing is owed for a survey, a
   contest, a gift in return, a donation, a vote, or a call for papers, for a reminder or a task
   that is someone else's, for money that comes to the reader, or for the day a term deposit
   matures. A subject that names a bill names what was billed, so "Invoice: building survey" keeps
   its deadline. "Amount due: 29.01." and "Betrag fällig: Fr. 29.01." are sums, while in "Fällig am
   29.01. CHF 120.00" the currency opens a sum of its own. A short label that ends in a word for a limit is a deadline too, whatever it names
   ("Unterlagen bis", "Documents needed by", "À rendre avant le", "Consegna entro"), with the date
   after it or in the next cell. It has at most two words before the limit, or a colon after it,
   which a sentence has not. One of an offer, a delivery, opening hours, validity, an order, a job
   application, or a contract's term is none, and neither is one that says who did something. A day
   until which the reader may cancel for free is never a day to pay or to keep ("Kostenlos
   stornierbar bis", "Cancellazione gratuita entro").
8. **Dates a phrase never takes.** A date that its sentence gives as an example ("for example", "per
   esempio") is none. A phrase followed by a term ("due within 14 days", "zahlbar innert 30 Tagen",
   "due upon receipt") gives nothing. A document's own date ("invoice date", "Rechnungsdatum",
   "émise le", "Invoice #1021 (20 January 2027)") is never used. A date led by a start or a last day
   ("from", "since", "until", "bis", "à partir du", "dal") is no renewal and no end of a trial.
9. **Renewals and trials.** A phrase that says "renew" needs nothing more, except that "auto-renews"
   needs "your", a word of a subscription, or a plan. A phrase about a charge ("next payment", "will
   be charged", "we'll charge your card … on") needs a word that only a subscription has, anywhere
   in the mail, or a word such as "plan" or "Tarif" in the same sentence or the subject. A trial may
   carry its length or the product's name. One that only may end ("If your free trial ends on …")
   gives nothing, and neither does "période d'essai" or "periodo di prova" beside an employment
   contract with no word for something free. "The last day of your trial is …" ends one. "You're
   trying … free until" and "Du testest … bis … gratis" end a trial too, when the clause says it
   costs nothing. "The trial ends" needs a mail about an account, an app, or a subscription, since a
   court holds trials too.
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
      bekommen"). The "vous" of "j'ai rendez-vous" addresses nobody, and a parents' evening is no
      parents' visit. A pet or a child is the reader's when the subject calls their visit booked
      ("Biscuit's appointment") and the mail looks forward to seeing them, or confirms it and asks
      to bring something or to say when they cannot come. A sentence that states the visit as a fact
      ("The interview will take place …", "First lesson is …") is the reader's when the mail says
      they booked or applied (`StatedOfTheirs.kt`). The reader's kin ("your brother's appointment",
      "votre sœur") and a relative ("mamie", "Oma") who has or is given it, and "le premier cours de
      Julie", are somebody else's, but a visit "with your sister" or "for you and your mother" is
      the reader's;
    - when: the only day ahead in the sentence, not counting the old one before "replaced by", with
      a time beside it, or a part of the day ("in the morning", "um halb fünf"), which gives no
      time, as a time written for another clock ("10:00 CET") gives none;
    - nothing against it (`VisitAgainst.kt`): a question, a condition or a "could", a "maybe", a
      proposal, a visit that is finished ("ist abgeschlossen", not a booking that is complete), a
      word for cancelled or moved, an offer, a price or free slots, a limit or a start right before
      the date ("by", "until", "from"), the past tense, a day given to something else (a call, an
      email, a payment, a draw), an order asked first ("Book now and our fitter will come"), or a
      parcel.

    Everything that keeps such a date from showing is in that one file, so a word it does not know
    changes nothing. A line that is only a date and a time is read as part of the sentence above.

    Between people, no word for a visit is needed either (`Gathering.kt`). The sentence says that it
    is agreed ("we're still on for", "es bleibt dabei"), that the reader is expected ("on vous
    attend", "vi aspettiamo", "ich lade euch"), or that the sender hosts it ("dinner is at ours",
    "wir feiern"). "Comme prévu" and its likes need a meal or a home beside them. A proposal ("at
    mine?"), a day open to everyone, a firm's anniversary, and "on vous invite à répondre" are none.
    What was agreed before needs no hour when it is a meal or a celebration at the sender's home. A
    remark on what not to bring ("bring nichts mit", "non portate niente") takes nothing back.
11. **Visits without a time.** Here the rule is strict (`VisitSentence.kt`, which reads a sentence
    with a time too). The sentence is an opening of confirming or reminding, the booking, small
    words and names, and the date (`VisitWords.kt`), or the date first ("On … you have an
    appointment"). The booking has to be the reader's: "your", a confirmation, "you have", a booking
    that is settled, or a sentence that opens with it. A German compound counts when its first part
    is a visit's (`VisitParts.kt`), so a "Zustelltermin" is none.

    The sentence is read to its end. When it has said what it says before the date (a verb stands
    before it, the reader "has" the visit, or the opening confirms it without "that"), the rest may
    say anything but a negation or a word for cancelled, moved, delayed, pending, waiting list,
    declined, provisional, full, or reduced. Otherwise the rest has to be known: a time, a place, a
    name, a number of people, or "is confirmed". What the reader is asked not to do ("please do not
    eat", "kommen Sie nicht früher"), "non-refundable", and "full service" say nothing about the
    visit.

    Where a mail confirms a booking, "we look forward to welcoming you on …", "nous vous attendons
    le …" and their like give the day without a time (`EventPhrases.kt`).

    A sentence with a verb of coming and a phrase for the reader's home ("at your property", "bei
    Ihnen vorbei") gives its day. A parcel, a courier, or a driver is a delivery and gives nothing,
    and so do a rule that "comes into effect" and "incoming calls". A visit that waits for the
    reader's consent ("if you agree") gives nothing anywhere.

    A visit said in the active voice needs no time either (`PromisedVisits.kt`): "We've booked an
    engineer … on Wednesday", "I'll be with you", "Ich komme bei dir vorbei", "je passerai chez
    toi", "passerò da te". The whole mail must name one day ahead and no advert. A bin or a
    collection round, the weather, a later or earlier time than planned, and somebody else's home
    give nothing. An answer to an enquiry or an application may offer a time ("Thanks for your
    enquiry. You can view it on … at 11am", "Kommen Sie am …", "Je vous propose de venir le …", "I
    can show you round on … See you there"), and that is the appointment, not something still
    pending. A time that asks back, or offers a second day ("jeudi à 18h ou le samedi"), is a
    proposal and gives nothing.

    Somebody of the sender's who comes to the reader is read by its parts (`ComingToYou.kt`): "our",
    "unser", "notre" or "il nostro" with a name, a coming, and where to ("in your flat", "zu Ihnen",
    "chez vous", "da lei"). So is a sender who comes ("we'll come to you", "wir kommen … zu Ihnen",
    never "come back to you", "to you for advice" or "zu euch nach" a town) or does the job ("Vengo
    io a montarla", "Wir montieren Ihre Küche"). Checking the reader's things ("we will check your
    documents") brings nobody, and neither does writing to them. "New" in such a sentence advertises nothing, and
    "Passt Ihnen der Tag nicht?" below is small print.

    Other ways to say a visit: the reader is put down for it ("we've got you down", "habe ich Sie …
    eingetragen"), someone passes by to do the job ("je passe poser", "passeremo a ripararla"), the
    reader comes over ("you're coming to us", "vous venez chez nous"), or the sender names the first
    one ("our first lesson is", "unsere erste Stunde ist").

    A sentence that stops short of its date, which stands on a line of its own, and goes on in
    lowercase under it, is read as one.
12. **A settled mail** (`SettledDates.kt`). When no phrase or sentence names a visit's day, the
    whole mail may. Its subject or a sentence states that the reader has a booking, a place, a
    table, or an invitation ("you're in:"), and exactly one day ahead carries a time in the mail:
    beside the date, on the line below, in the next sentence ("The coach leaves at 8.45"), or on a
    line such as "Beginn: 20:00 Uhr". Days without a time do not count against it. A mail that
    offers or advertises ("book your table", "from CHF 20"), one about a parcel or an order without
    a ticket or a seat, an invoice, a payment, a sign-in, a survey, a support case, or a waiting
    list is none, unless the reader is off the list or the sender only says it has a long one. A
    numbered seat settles a mail as such a statement does, and so does an appointment card. A stay
    written from day to day, under a line that says the reader was entered, starts on its first day.
    So does a stay written beside a word of booking ("your room from 3 to 10 July", "Ihre Buchung
    vom 3. bis 10. Juli", `StayedDays.kt`): the booked thing right before the days, or at most three
    words between them in a sentence that says it is confirmed or held, at most 31 nights, and
    nothing in the sentence that reads as a term, such as free, possible, closed, an offer or a
    fair, or that asks to confirm the stay. A "Check-out:" line that repeats the last day of such a
    stay leaves the date on the first. A car, a house or a studio needs that "confirmed or held"
    however close it stands. A host's "we have you", "nous vous attendons" or "vi aspettiamo" right
    before the days counts too,
    and so does "you arrive on … and stay until …". Such a sentence, one that confirms the reader's
    own stay or its days, and a line that only says "Reservation confirmed" settle the mail without
    a further word, unless they ask for the confirmation or make it a condition. The last day of
    such a stretch is never a date of its own, for a visit or for a deadline. A course's numbered
    dates and a tour's numbered days start on the first still to come (`SeriesDays.kt`): numbered
    from one, each with a time beside it or opening the next line, and nothing in words after the
    time. A row whose day has passed still counts, and a session with a time on the day the mail
    arrives is still to come. A table headed "Session", "Kursteil", "Séance", "Lezione" or the like has a row for each
    session: its rows need no time, may go on in words, and count as days in turn. A list of days
    starts a settled mail's series when its sentence speaks of sessions ("we meet on", "die
    Kursabende sind") and not of opening days, closures, holidays or a choice. A date after "please
    note" or "also" is beside what the mail is about, and one whose sentence has something against
    it (10) does not count. The German "Also: Freitag" means "so" and counts.

    An outing is asked before this (`Outings.kt`): a class, a club or a group goes somewhere on one
    day, and the mail tells its reader where to be, what to bring, or when they are back. The hour
    is the one of setting off ("Besammlung um 8.15 Uhr", "départ à 9h"), never that of coming back
    ("returns at 15:30", "ist um 16 Uhr zurück"), and two hours of setting off beside the day give
    none. Without that it is news,
    and an advert, a trip that is off or in doubt, and one the mail names no group for give nothing.
13. **Event labels.** "When", with a colon or as a table's cell, and its likes give only a day after
    the arrival, and only where a visit is named: in the subject, in the first three lines, or on a
    line beside it. A water cut, maintenance, and a parcel name none. They give nothing in a mail
    about a sign-in, a new or unknown device, a password, a payment, a card, or a transaction, which
    report when something happened, nor in one that asks to sign up or says that the place is
    closed. The labels of a stay or a trip form one group whose earliest day is the date. When it
    leaves and arrives on one day, the time of leaving or checking in counts. A return is no start.
    "Departure:" and "Arrival:" need a word of a trip or a stay, or a second label, and "Pick-up:"
    needs a car. A hire with a timed pick-up and a timed return below it starts at the pick-up, and
    its return day is no second date, while a payment due that day on its own line stays
    (`HireDays.kt`); a quote, an offer, a parcel and a library's
    loan are no hire. A time or a station may stand between a trip's label and its date ("Departs:
    09:30, Saturday"), and the date line under a trip's heading may run on to a station. A block's
    hour may also stand under "Horaire", "Treffpunkt", "Meeting point", "Gates open", "Ritrovo",
    "Fascia oraria" or "Arrival window" and their likes; a window gives its start. "Horaire" and
    "Arrival" count only as the whole label, so "Horaires d'ouverture" are none. A day label may say
    that it is new ("New appointment", "Neuer Termin", "Nouvelle date"), so a moved visit takes the
    hour under it. A day under a heading with "From £49. Book now." below it is sold, not booked. An
    "order" silences no trip in a mail that speaks of a ticket, a seat, a train, or a flight. A date
    alone under a name counts in a mail about tickets, a booking, or a registration, or one that
    names the reader's seat, when it is the only day ahead and nothing else names a visit. A line
    that confirms a booking, or says that one was entered, and ends in a colon heads the date under
    it.
14. **Moved visits.** "Rescheduled to" or "for", "now takes place on", "verschoben auf", "reporté
    au", or "spostato al" with a day gives that day, also in a mail that says the visit is off, and
    the mail's other event days go. So does the present ("we are moving your appointment to", "wir
    verschieben das Gespräch auf", "spostiamo a"), "I'll come on Thursday instead", and a label such
    as "Your new appointment is:" or "Neu haben wir für Sie eingetragen:", and "It is now on" after
    the day it was. So does a day alone on
    the line under "Dafür kommen wir …:" and its kin, when the text above it calls something off.
    "Wir müssen Ihren Termin auf … verschieben" counts too. A move needs no word for a visit when
    the sentence says that it is the reader's ("your check", "spostiamo Pepe") and keeps a time of
    day or "same time", while "we've moved our newsletter to Thursday" is none. A move in doubt
    ("might be moved", a question) and a new day that is only proposed or waits for a yes give no
    new day, and a moved deadline, payment, or delivery is no visit, also under a label such as
    "New date:" when the words name no visit. What stands before a colon is
    an answer and leaves no doubt ("Sì, si può fare: vi ho spostati a domenica"). A booking stated
    again ("your new time is", "is replaced by") gives its day the same way, past words that took
    the old one. A table's row "New visit" or "Neuer Beginn" needs no colon. A block's day stands as
    the new one, with its hour, under or beside a line that announces it ("Neues Datum", "Ecco il
    nuovo appuntamento", "New visit", "Nouvelle date"), when the subject or a line says that
    something moved (`MovedBlock.kt`). "Est repoussé au" is such a word. A day asked about, offered,
    or called the old one is not marked, and neither is a block whose subject or text moves a
    deadline, payment, or delivery. A mail that gives a visit one new day in words no phrase knows
    ("that works for me, so it's Thursday at 11:00") has that day as its own (`NewDay.kt`), when it
    speaks of meeting the reader and states no other event day. "We have made a change to your privacy
    settings" speaks of nobody to meet unless the mail names a visit. An offer ("can see you"), a day
    that is full, and a day the mail calls off give none. When a later sentence cancels the new day in
    its turn, also at its new hour, that day goes too. A subject alone can also say that the visit moved ("Appointment
    rescheduled", "Terminverschiebung").

    A day someone booked, paid, or must change by is no visit, and neither is the day a booking was
    confirmed or, without a time, the day the mail arrived. Thanks in the same clause as that day
    ("Thank you for your booking on") date the booking even with a time. The hour of a call ("please
    call us at 08:00") in a clause without the date is not the visit's. An event's time is read from
    right after its date, for a trip or a sentence also from before it, or from the "Time" row under
    a "Date" or an "Appointment" row. In French, "à 14 heures" and "à 8 heures 30" are hours, as
    "14h" is. Hours without "à" count an amount, as does "heures de", "heures avant", or "heures à
    l'avance", and "à dix heures" in words gives no time. A visit that another rule read without a
    time takes the one a label puts right under its day ("Date", the day, "Heure", "15h00"), or the
    one on the line right below the day's line, under a start's label or alone, when the day has one
    such time. Italian "alle 13" after an Italian date is 13:00; German "alle 13" counts heads. In
    "Doors 7pm, show 8pm" the show is the start. A range after "between", "zwischen", "entre", or
    "tra" is one time, "4 o'clock in the afternoon" is 16:00, and "alle 8 e mezza" is 8:30
    (`SpokenHour.kt`). A time zone, by its short name, in words or as an offset ("+05:30"), drops
    the time, also in small letters where the name spells no word ("pst"). "12:00 AM New York" is
    midnight; only a small "am" is the German preposition. A later time in the same sentence after
    "now", "neu", "désormais", or "ora" is the start ("09:40 now leaves at 07:05"), and after "or"
    the event keeps only its day.
15. **Tables.** A label alone on its line may take the date on the next line. It does not when the
    line above is another date's label, or could be a label while a second date stands under no
    label of its own within the next eight lines (`LabelColumns.kt`), and it never takes the first
    of a column of dates. A cell may hold the label without a colon when the line has nothing but
    the date and a time. A library prints "Due date:" once for each book, or "due" beside each
    title, so in a mail about a loan the earliest counts.

    A table's headings over its rows are read too (`HeadedRows.kt`, and `CellRows.kt` where the
    cells are known). The finder's reading of the HTML marks where each cell ends, empty ones and
    each column of a `colspan` or a `rowspan` included, and in plain text a tab or two spaces end
    one. The text the rules see is the same as without the marks, and no text the app shows has
    them. A cell that runs over more lines than one keeps them to itself: the next cell starts its
    own line. A heading is one of the listed headings of dates, or a phrase that a date is read by
    anyway, as "Verlängert sich am". Where the headings have cells, the value under a heading is the
    one in its column: an empty cell or one without a date gives nothing, and a row with more or
    fewer cells ends the table. A trip's row may name its day under "Date" and only a time under
    "Departure". Only a plain "Date" heading is the row's day, not "Booking date", and an empty
    "Departure" beside an "Arrival" leaves the day without a time. Beside "Current due date", "New
    due date" counts. Where the headings have no cells, the dates of a row go to the headings of
    dates in their order, and a row with one date under more headings counts only for a trip. Of the
    bills or renewals in several rows, the earliest day that is not past counts, however far down the
    table it stands, and rows of different kinds give nothing. A due date from a table needs a bill, a fee, money, a loan or a
    request to the reader somewhere in the mail, so the "Due" column of a project plan says nothing.
    A cell that lists days ("June 2, 4 and 11") names no one of them. A bare "By" or "Entro il" says
    nothing, but beside a sum to pay, in the row under it or in a column next to it, it heads the
    day to pay by (`BareLimit.kt`). Of several such rows the earliest that is not past counts. A row
    that is paid gives nothing there, nor does a sum of zero, a refund or an amount paid.

    A block of labels and values gives a visit, a trip or a show (`BlockDates.kt`, its words in
    `BlockWords.kt`): "Date" with a time within six lines, in any order, one per line, side by side,
    or as headings over rows, with a form's row of dots or a part of the day ("vormittags") between
    a label and its value. "Start", "Beginn", "Début", "Inizio" and "Departure" beat "Time", and
    both beat "Doors" or "Einlass". On a journey, "Arrival:" is no
    start: without a time to leave at, the day stands alone. Under "Outbound" and "Return" headings
    each leg keeps its own day and time, and the way out is the date. A trip's line may name its two
    ends and its weekday before the day ("Outward: A to B, Monday 2 August, departs 09:00"), and an advert's line that does is none.
    "Abflug: Zürich, 11:50" and "Ab: Freiburg Hbf 15:36" give the time of leaving. A total under a
    table of trips hides no leg, and a freight's departure is no trip. A time beside the day or
    alone under it counts too, under a start's label or in a mail about a ticket or a journey, where
    it stands after the arrival day. A "Departure" time also goes with the one day a mail names, but
    a receipt prints the day it arrives: a day with no label, or with a time only beside it, says
    nothing when it is that day. After a time's label "16.34" is a time, and a station may stand
    between. Of the days a trip leaves on, and of the rows of one day, the first is the one. A leg
    is read however its cells were cut (`TripLegs.kt`): a heading such as "Outbound" with its day
    over the first time within three lines, under a flight number or a table's headings (where those
    head hours, only the time under the departure's column counts); or a word
    for leaving, such as "Depart", "Collect" or "Andata", over a day of its own and then its time.
    Where a table has no column of times, the column of the place a trip leaves from ("Von", "From",
    "Da") has it. Where the way back is headed the same way, also with its own day in the same cell,
    or two ends stand side by side, as "Pick-up" and "Drop-off", that is a trip whatever the mail
    says of orders. Where the departures stand in one column beside a column of arrivals, the first
    row under them gives the time of the day the mail names. A flight's number and place may stand
    between its day and its time ("Sat 27 Mar, SK 418, Manchester 07:05 to Lisbon"). "New
    departure", "Your new train" and their kin (a "New train" that is not yours is news) give the
    new day when a time stands with it, and "New departure time" the new time. A line ruled under
    headings ends no table, and a first row that a break inside a cell cut short is still read. The
    subject, the first lines or the rows must name a visit, a trip or a show. The subject and the rows
    speak of no goods, payment, sign-in, survey, maintenance or numbered support ticket, the first
    lines of no "Ticket #34710" or new sign-in, and the mail asks its reader to sign up to nothing. A
    gift voucher ("billet cadeau") is no ticket. An order or a total counts
    against it unless a ticket, a seat, a venue or the like stands there too, or the table says
    where the trip leaves from and where it goes. Headings over rows are judged with the whole
    table, not with the rows beside one, and a row that says it is off gives nothing. A first row with
    more cells than the headings gives nothing, since nothing tells which of its times is meant. A day
    that its own line marks as cancelled or still to be confirmed ("12 March (provisional)",
    "tentative 12 March") gives nothing.

    Of a table that sets "Before" beside "Now", only the "Now" column is read (`FormerColumns.kt`).

    A status (`Statuses.kt`) speaks of its own row, and a "Status:" ends where a dash leads to the
    next label. A row is left out when its "Status" cell, or a
    cell that is one such word, says paid, complete, refunded, or cancelled, and "not paid" or
    "open" or a part payment ("part paid", "50% paid") keeps it. Where a mail lists one item as
    "Status: Paid" and another as "Status: Open", the settled line is not read at all.
16. **Doubts.** These give nothing:
    - an offer in the date's sentence, also something the reader would get for paying early, but not
      a discount that is denied ("ohne Skonto") or that a total comes "after";
    - a due date beside money that comes in or is taken without the reader, a moved deadline, or
      turned round ("nothing is due");
    - a due date on a bill that was cancelled or voided, needs no payment, or is taken back by a
      credit note named in the subject or a heading that leaves no amount open. A subject that names
      a bill as well ("Rechnung mit Gutschrift") keeps a date that the mail asks to pay by. It counts
      for this bill only: another number, or "this one replaces it", leaves the new bill due, while
      "no replacement is needed" does not;
    - a due date on a paid bill, also one that still prints a due date ahead (see [Paid](#paid));
    - a due date in the minutes of a meeting, as the subject or a heading names them. "Recap" and
      "Zusammenfassung" name minutes only beside a word for a meeting;
    - a renewal or trial that was cancelled or will not renew, whoever ended it, also in a label
      ("Auto-renewal: Off") or a noun ("la résiliation de votre abonnement"). An order or a booking
      the reader cancelled ends no plan. A line such as
      "Status: Cancelled" counts in a mail that speaks of a plan. "You can turn off auto-renew" ends
      nothing;
    - an event that was cancelled, not confirmed, or said not to take place ("findet nicht statt",
      "won't go ahead", "there is no class", "Friday's session is off"), unless the mail names its
      new day. "We have cancelled" counts when the booked thing is what was cancelled, not a fee or
      a setting beside it, and "the late fee has been cancelled" says nothing of the visit. A sender
      who asks for another day and says why (illness, "unfortunately")
      calls it off too, while "To arrange another day, call us" does not. A fee for missed visits
      is no such reason. A delay leaves the day. A
      practice that moved and the sender's own party silence nothing;
    - an event from a request, an offer, a quote, a price alert, a basket, a booking left unfinished
      or one that waits for a yes. The subject or heading must say so, or a sentence about this
      booking. A mail that says it is confirmed keeps its day beside any offer. A promise to be in
      touch about something else, such as results, holds nothing open, and beside a stated appointment
      neither does a thank-you for the request;
    - an event that a shop or a host waits for anybody at (`PublicOccasion.kt`): an opening, a sale,
      a tasting for customers, an open day, a webinar, a stand at a fair, a gift for the first ones.
      A subject that names one over "free entry" or "everyone is welcome" is enough.
      The reader's own booking ("your appointment", "you're registered") keeps its day, and so does
      a visit to a shop for a thing of the reader's ("for the fitting of your dress", not "to pick
      up your free gift"). A shop's word in passing ("after I close the shop") is no occasion;
    - from a mailing list, any event, and any deadline unless the subject speaks of a bill, a
      payment, a subscription, or a trial.

    A line beside the date takes back nothing that it does not speak of: when replies can be
    expected ("wir melden uns in der Regel innert zwei Arbeitstagen"), a support act that is off, an
    option or an add-on that ended, or a price list below an appointment. A booking the reader
    started and never finished gives nothing, and neither does another person's rent ("Sarah's rent
    is due"), also when "just so you know" or "comme tu sais" comes before it. A month is no tenant
    ("February's rent").
17. **Agreement.** All mentions of a kind must fit one day. Of two instalments, each named as one
    ("Prima rata" over "Seconda rata"), the earlier counts. Two different times leave an event
    without a time. A trial and a renewal on the same day are the trial.

Each date keeps the words it was read from, at most about 120 characters, with the place of the date
in them. A body is quoted before the subject.

Raise `DATE_FINDER_VERSION` when a rule changes, so mail on the device is read again.

The reader takes direction marks and other hidden characters out of the subject and the bodies, so a
quoted date cannot reorder what the app shows around it.

## When a sentence hides a date

A real bill or a confirmed booking that disappears is the worst mistake, so a sentence hides or
takes back a date only when it states why. Paid, cancelled, ended, and nothing owed all ask the same
check (`Statement.kt`). These state nothing:

- a question, also one without a question mark ("Wurde die Rechnung bezahlt");
- anything asked, wished, hoped, allowed, or still to come before the fact ("please make sure",
"bis", "veuillez", "receipt to follow", "kann kostenlos storniert werden");
- a condition or a rule ("if", "sobald", "au cas où", "when", "es sei denn", "außer eine Vorstellung
  fällt aus", a cancellation policy);
- anyone's case ("a booking that is cancelled", "passengers whose flight");
- a part of the whole ("partly paid", "£50.00 is missing").

A condition reaches over the rest of its sentence, a wish over its clause, so "Your booking is
cancelled, please call us" is stated. A condition after a comma that closes the sentence
("cancelled, if you do not pay the deposit") holds the fact back too, unless it leads to a request.

## When a sender calls a visit off

A visit is also called off without a sentence that says "is cancelled" (`SenderCallsOff.kt`). In a
later mail, a removal or a place given to someone else that is denied ("we have not removed you")
takes nothing back, and "we've taken your reservation" accepts it (`GivenUp.kt`):

- the sender **must** call it off: we, I, "wir", "ich", "nous", "je" or an Italian verb form, a word
  for must, need to, forced to or regret to, then a word for cancelling or moving. The words between
  do not matter;
- the sender, or somebody the sender sends, **cannot** keep it (`CannotKeep.kt`): cannot, unable to,
  "nicht wahrnehmen können", then seeing, keeping or holding the visit or the reader, or coming on a
  named or written day ("nobody will be coming on 5 March", "non riusciamo a venire da lei").
  Another hour or another way ("not before noon", "not by car") leaves the visit. A question that
  follows ("could we do Friday?") leaves the news as it is;
- the **visit had to go**: "has had to be cancelled", "muss ausfallen", "a dû être annulé", "deve
  essere annullato";
- the reader is told to **stay away** from a closed house: "do not come on 11 March, we are closed".
  Without the closing it may only say not to come by car, and "not by car" says that also beside a
  closed car park.

"We are moving your appointment" and its kin take the old day back too. A meal the sender shares
with the reader ("our lunch") is a visit. What does not take place on a written day is one, whatever
it is called, except a lift, the power, or "viele Züge" that fail. The whole date may stand between
the parts of a verb ("fällt … aus", "sagen … ab", "call … off", `NotHappening.kt`), and "fällt gut
aus" and "ab wann" are no such verb. After the clause of a "cannot" stands only a reason, so "uns
fehlt noch ein Teil" is no part paid.

A reader who must or may cancel is none of these, and neither is a rule with its notice ("24 hours",
"vorher", "without a deposit"), a denial, or a sentence that says the reader's visit is not
affected. A possibility ("we may have to") calls nothing off, and [leaves the date
open](#left-open).

What a sentence calls off can also be something else (`AnotherVisit.kt`): an older visit ("your last
appointment", but not "your last appointment on 12 March", which names the one that is off), somebody else's ("den Termin von Herrn Meier", "has cancelled his lesson"), an
option, an extra, a booking fee or the shuttle bus, the sender's train, or only the room, which
leaves the day. A visit next door or in the neighbouring house is a neighbour's, while a fire next
door is only the reason. A "request for a cot" is what was asked on top of the booking, while
"following your request" is a reason too.

In the mail that states the visit, two more leave it (`OffBeside.kt`), each only when the mail names
the thing nowhere else: an extra or another service (a cot, a sunshade, a parking space, breakfast,
a blood test) beside no word for a booking, a flight, or a visit, and another practitioner's whole diary ("Dr
Coste is away, her appointments are cancelled"). A later mail cannot tell whether that was all the
older one booked, so there the older date goes.

In a later mail, a condition and a rule for any one of them are no news (`NoNews.kt`): a German
sentence that opens with its verb and goes on after a comma ("Wird das Zimmer anderweitig vergeben,
entfällt die Gebühr"), and a sentence that opens with "every", "any", "each", "jeder", "ogni" or
"tout" before a visit or a booking ("Tout rendez-vous annulé ou non honoré est dû"), also behind a
word that announces it ("Rappel :", "please note"). The second is news all the same when it
names a day, says what has happened, apologizes, says how long it holds ("this week", "bis auf
weiteres"), or names what the reader has with the sender. The fee for a plural with no "your" before
it ("Missed or cancelled appointments are charged at £20") is such a rule too.

A sentence that points at one session and names no day ("Dieser Kursabend fällt aus", "that
evening", "cette séance", "questa serata") is about the one day of the sentence before, so the rest
of the series stays (`OneSession.kt`). "Dieser Kurs", "ce cours" and "this appointment" may be all
of it, and a day somebody wrote or signed up on is none, nor is the day the sender is back.

A later mail also takes a visit back in these ways:

- a train, coach, flight, ferry, departure, or other **service** is withdrawn, suspended, not
  running, or "supprimé", with a day, a time, or a word of the reader's beside it (`ServiceOff.kt`).
  A phone or internet service is none, and "your service" alone needs a day or a time. What is served on board, and "many" or "some" of the services, say nothing of the reader's;
- a **table or a place is given back** ("I've let your table go", "ho disdetto il tavolo"). "Nothing
  more for you to do" beside it denies nothing;
- somebody else who **cannot come**, or an **extra** of the evening (a support act, the cloakroom),
  leaves the reader's visit (`OthersOff.kt`). A sentence with "I", "we", or a word of the reader's
  is not such a one, but a count of who is left ("…, so we're eight now") is no such word. An extra
  given as the reason ("because the support act is ill") or named with the show ("the concert and the
  support act") does not keep the visit;
- a **whole day** is called off ("annullare la giornata di martedì", "den Dienstag leider absagen",
  `DayFails.kt`);
- something **on board** that is off ("the buffet car is not running on your train") leaves the
  trip, and a bus or a train leaves the visit when the mail speaks of the way to the sender ("to get
  to us", or more time beside a bus, tram, or metro). A sentence that names an appointment or a
  booking still counts.

A call-off can also leave the reader's visit where it is (`Standing.kt`), in the mail that states it
and in a later one:

- it is a **rule** for a holiday ("während der Herbstferien findet kein Unterricht statt") or for
  bad weather ("nur bei Sturm müssten wir absagen", "bei Gewitter müssen wir die Tour absagen");
- another sentence says that the **reader's own stands** ("yours is still confirmed", "für Ihre
  Buchung ändert sich nichts"). A call-off then counts only when it names a day or the reader's own
  visit. A plain "is confirmed" says nothing of this, since it may head a mail that goes on to
  cancel;
- another sentence says that **the rest stands** ("everything else stays as booked", "alle anderen
  Abende finden statt"). What then names another thing and no day takes nothing ("we have to cancel
  the sunshade"), and trouble in the mail takes nothing either;
- the mail states that the reader was **rebooked**, not only supposes it, and leaves no day open: the cancelled train and the
  new one may run on one day, and the new one stays. This holds for the mail's own dates only.

## Left open

A date also goes when a sentence leaves open whether it still holds and names nothing that holds
instead (`LeftOpen.kt`). The mail that states the date, a later mail of the conversation, and the
[date model](date-model.md) all ask.

A visit is left open by:

- a change that only may come: "we might have to move it", "Eventuell müssen wir ihn verschieben",
  "nous devrons peut-être le reporter", "forse dovremo spostarlo", or a new day that may be needed
  ("we may need a new date");
- the sender not knowing whether the day works: "I'm not sure Thursday still works", "ich weiss noch
  nicht, ob es am Donnerstag klappt";
- somebody who may not make it or may be away, or a day that is "looking doubtful" or "may not be
  possible".

A bill is left open when it is called wrong, when the reader is told not to pay it yet, when a
corrected one is to follow, or when its due date is being changed. A new bill alone replaces nothing,
since it may be next month's. A renewal is left open when its date may change, and a trial when the
sender is extending trials.

These leave the date: a question, a condition ("if you need to move it"), an offer to the reader
("you could also reschedule online"), how things go in general ("occasionally we might have to",
"events may be cancelled"), what comes of being late or of not confirming ("patients who arrive late
may have their appointment cancelled"), a change that is not allowed ("this appointment may not be
rescheduled"), what it may cost the reader ("cancelling may result in a fee"), and a
doubt about something else ("we might move our reception desk", "we may ask you to move your car",
"the party may move indoors"). A delay, certain or only possible, moves the hour and leaves the day.
A wrong payment leaves the bill, since the bill is what stands.

## Paid

A mail asks for money when an amount above zero stands beside a label for what is owed or for a new
bill, or when it asks the reader to pay. Such a mail keeps its bill unless a sentence states that
this bill is paid:

- by "this invoice" or "your bill", or "damit ist die Rechnung beglichen";
- by its number, which the mail also gives elsewhere;
- by the sum it asks for, told in the past below that sum ("£84.17 went through"). The sum may be
  told below the payment as well, and thousands may be set apart by a space. Money that went back or
  paid something else does not count, and neither does a payment that falls short or leaves a
  labelled rest ("Remaining balance: 40.00"). A payment for "this invoice" falls short when it names
  none of the sums asked for, or names no sum and an amount is asked for below it;
- by its state ("Payment status: Completed", "No payment needed"), though not by "no payment is due
  today" or "for shipping";
- by a payment the reader has set up ("your payment is scheduled"), unless the mail asks to pay.

What a bill says beside itself is not about it. A block headed by the last bill ("Last month",
"Letzte Rechnung: …") is left out with all the lines of its payment, up to the line that comes
back to this one or says what is owed.
The sentence after a question about having paid ("Already paid? Then there's nothing to pay")
answers that question and states nothing.

Sums in two currencies are never the same sum, so a payment in euros leaves a bill in pounds.

A mail that asks for nothing is also paid by news of a payment: a receipt, "paid in full", "Paid on"
with a day that is past, a balance of zero, or an amount paid that equals the total. News that names
another time ("last month", a month, "Quittung Dezember") is about an earlier bill, and so is a zero
or a payment that stands before the amount owed now, or a paid day before the bill's own day. A
subject follows the same rules and gives way to a body that asks for money. "Not paid" is the
opposite of paid. In a later mail, the subject of a reply or a forward states nothing: "Re: Payment
received" may answer anything. It still tells which bill the mail is about. A sentence that numbers another bill than the
subject does is not about this one, and beside money that is asked for, a month's receipt counts only
for the month the subject names.

A later mail of the conversation can say it in more ways (`MoneyArrived.kt`): the reader's money
came in ("your transfer landed", "your £185.70 landed", "I've seen your transfer"), an insurer paid,
the account is clear or even, with or without its number, the reader is up to date ("lei è in
regola", `UpToDate.kt`; with something other than payments only in a mail that names money), nothing
is owed, a credit note covers the whole sum, or the bill was a mistake and can be ignored. A sum may
stand behind an article ("die 640 Franken"), also without its currency when it cannot be an hour
("die 184,30"). A sum that prices a document ("your £200 invoice") is no money that came in.
"Nothing to do" counts only in a mail that names money. A question ("your account is
clear?"), a payment that is only supposed or still owed ("may have been paid already", "payment must
be received"), a message about the payment ("we received your question about the payment"), "not
yet", money that goes to the reader, a part of the sum, a sum that is wrong ("but it is 20 short"), something on
top, one thing that is free ("nothing to pay for delivery, the rest is as invoiced"), and another
month's bill do not count, and nothing is taken back where a paper is still missing.

The month a bill is for need not be the month it is due in: a premium for May may be due on 30
April. A due date keeps that month when its mail names one (`BilledMonth.kt`: "Prämienrechnung Mai
2027", "your April invoice", "facture de mai", "invoice of £38 for May"), in its subject, or as the
one month of its text. A later mail that names one of the six months before it that way ("Ihre
Zahlung für den Monat April") leaves the date. A later month is the next bill's, so the thanks are
for this one. There the month counts only beside a payment, in the sentence about paying or the one
after it, so a bill the mail attaches for a month is not read, while an attached receipt leaves the
payment's month. Its subject counts only
when no such sentence names a month, since a reply keeps the subject of the bill. "Paid in April"
and "12 April" name the day of paying, and a sentence about the next bill or one the reader has or
gets with the mail is not counted. "Already" beside a payment is about the payment ("we have already
received your April payment"). When either mail names no month, the later one takes the date as
before.

A deadline need not be money (`PaperSettled.kt`). A later mail also takes it back when it says that
the paper or form **came in**, that it is **no longer needed**, or that the earlier message is
**void**. It stays when the mail asks for money, when something is still missing, when another way
of handing it in is named ("an email will do"), when it is asked for again ("please sign it and
send it back"), when what came is a question about it or the thanks are in advance, when what need
not be sent is no paper ("a packed lunch"), when only some forms came in ("lots of forms"), or when
the void message is about something else. A paper that came in pays nothing, so it takes back only a
deadline whose quoted words name a paper: "we have received your registration form" leaves the
course fee due.
