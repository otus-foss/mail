# The date model

The finder reads a date only beside [words it knows](date-words.md). Companies write the same words
again and again; people do not. "I've kept Thursday the 4th free for you, just bring the old keys"
names a visit in no phrase a list could hold. **Find more dates** in Settings › Mail behavior
downloads a small model that judges the days such a mail names. It is off by default. The model runs
on the device, and no mail leaves it. Core's [decision
0025](https://github.com/otus-foss/core/blob/main/docs/decisions/0025-date-model.md) says why.

## What it does

The finder still reads every written day, by its own rules for what a day is. Each day still to come
becomes one mark in the text, and every other day another mark. The model says for each marked day
whether it is a due date, an event, a renewal, the end of a trial, or nothing (`DateJudge`). It
never sees or writes a day itself, so it cannot name one that the mail does not have. What it finds
is a `MailDate` like any other: the strip, the sheet, the calendar and Upcoming treat it the same,
and the sheet quotes the sentence it came from.

`passages` in `core/dates/domain/MarkedMail.kt` marks a mail. A long mail is cut into parts of at
most 1,200 characters around its days, each with the subject in front. A mail that names more than
12 days ahead is a calendar or a price list and gives nothing.

The file says how sure the model has to be of a day, and that is set high, since a wrong date is
worse than none. Of several days of one kind, the soonest counts. An event's time is read beside its
day, by the finder's rules; when it stands elsewhere in the mail, the date has no time.

## Which mail it reads

The finder goes first, and the model gets only mail in which the finder found no date. Of that mail
it leaves out:

- mail from a sender the user's server did not verify, and forwards, which give no dates at all;
- mail from a mailing list;
- mail with a calendar file or booking data, which say more than words do;
- mail with a sign-in code, and mail that calls a booking off by its number;
- mail whose days are all over by now.

## When it runs

A mail takes about a second, so the model never runs while the user waits. `judgeLeftOpen` runs in
the quiet moments of [reading ahead](dates.md#reading-ahead): with Mail on screen, two seconds after
a list loaded, and only until the user does something. A mail that is opened gets its dates from the
finder at once and from the model in the next quiet moment. A step is one mail, so a tap waits for
at most one.

Mail that is read ahead for its dates alone goes to the model as it comes, since its body is not
kept. When the model is new on the device, the [first pass](dates.md#reading-ahead) runs again for
the mail it left open.

`DateRecord.judge` tells which model judged a mail, that none has yet, or that there was nothing to
judge. So turning the model on reads again only mail with open days, and a new version judges again
what an older one did.

## The switch and the file

The model is one file of 13.2 MB from this repository's [releases](network.md#the-date-model). It is
not part of the app, since most people would download it for nothing.

- **On** starts the download at once, on any network, since the user just asked for it. The row
  counts the percent. The download goes on when the user leaves the page.
- **A download that fails** leaves the switch on, and the row says so. It is tried again when Mail
  comes on screen, only on a network that is not metered. When the server had no file or a wrong one,
  it is tried again at the next start instead, so that megabytes do not come in vain each time.
- **Checked before use.** The app knows the SHA-256 of the file (`DATE_MODEL`) and keeps no other.
  So the app runs exactly the model it was tested with, whoever serves it. A file that no longer
  reads is deleted, and the row says that the download did not finish.
- **Off** deletes the file and hides what the model found. The records stay, so turning it on again
  shows the same dates once the file is back.
- **Find dates in mail off** makes the row wait. The file stays.

`DateModelKeeper` does this, one per process. The file is in the app's private folder `date-model`,
on Android and iOS outside every backup. The model leaves the memory a minute after its last mail.

## The engine

`core/datemodel/domain` runs the model in plain Kotlin on both platforms: a word-piece reader, and a
transformer encoder of 4 layers with one byte per weight. A ready-made runtime would add 8 to 15 MB
to an app of 6 MB for everyone, also for those who never turn this on. `DateModelTest` holds the
engine to the answers of PyTorch with the same weights.

## Making a model

[tools/date-model](../tools/date-model/README.md) trains, measures, and exports a model, and says
how to publish one. The model learned from made-up mail in English, German, French and Italian, never
from a real one. What `passages` gives is what the model learned to read, so a change there needs a
new model.
