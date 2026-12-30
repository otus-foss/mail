# Reactions

Some mail apps let people react to an email with an emoji, such as a 👍. The reaction travels as an
ordinary email that answers the one it reacts to. Mail reads two formats:

- [RFC 9078](https://www.rfc-editor.org/rfc/rfc9078): a `text/plain` part with
  `Content-Disposition: reaction` that holds the emoji. JMAP lists it in `textBody`.
- [Gmail's format](https://developers.google.com/workspace/gmail/reactions/format): a
  `text/vnd.google.email-reaction+json` part such as `{"emoji":"👍","version":1}`, beside plain and
  HTML stand-ins for apps that do not know it. JMAP lists it in `attachments`.

## What counts as a reaction

`core/messages/data/Reactions.kt` holds the rules, which every screen uses. An email is a reaction
when it has one of these parts, answers exactly one email by `In-Reply-To`, and holds nothing
else: no file, and no other text apart from Gmail's stand-ins. A message that carries a reaction
part beside its own text or files stays a message, so nothing in it is hidden.

The Read view shows a reaction as one only when its value is up to three emoji, each one emoji
and nothing else (`OneEmoji.kt`), it has a sender, and the email it answers is in the thread.
Otherwise it stays a page, such as when its value could not load offline.

## Where reactions show

- **Read view.** A reaction is no page of its own. Its emoji show in a pill beside the date of the
  email it answers, with the name of the one person who reacted or how many did, and the message
  details list everyone under Reactions. Each person's newest reaction to an email replaces their
  earlier ones, and an empty one takes them back, as RFC 9078 says. Filing a message from the Read
  view moves the reactions folded into it along with it.
- **List.** The row's count, date, and sender line leave reactions out, so a reaction neither moves
  a conversation to the top nor makes it wait for the user's reply. An unread reaction still marks
  the row unread, so opening the conversation marks the reaction read on the server too. Gmail's
  reaction part is no file and shows no paperclip.
- **Alerts.** A reaction gets no new-mail alert.

## Loading

The list asks for `inReplyTo` and `textBody` with every email, so it can tell a reaction apart
without its body. Emails the device saved before this kept neither, so a reaction among them
shows as mail until the list loads it again. The emoji themselves are in the part's value, which
the list does not load. When the Read view opens a thread with reactions, one more `Email/get`
brings the text values of only those emails, at most 256 bytes each.

Mail does not send reactions yet. Most apps show an RFC 9078 or Gmail reaction from another app as
a short email, so sending one would reach few people as a reaction.
