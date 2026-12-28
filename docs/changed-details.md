# Show outdated details

In Settings → Mail behavior → Reading, turn on **Show outdated details**.
The switch starts off. It travels with the Reading section of a settings export.

When the latest reply explicitly replaces a time, room or gate, tap the crossed-out
value in the earlier message. The sheet shows the original and replacement values,
sender, date and the exact sentence. **Open email** goes to the source in the reader.

## What counts as evidence

Mail checks only complete, loaded plain text from a server conversation. The two
messages must have the same account and sender address, with a verified sender
domain on both. The last reference in the reply must match the earlier message ID.
Drafts, junk, local stacks, truncated bodies, HTML and quoted replies cannot provide
evidence. Each body is limited to 16,000 UTF-16 code units.

The original needs one matching field line. The new message must explicitly name
the field and both values in a supported sentence. For example, “Your flight
departs at 14:30.” and “Your flight has been rescheduled from 14:30 to 16:45.”
There are limited patterns in English, French, German and Italian. Extra text in
the correction, identical or repeated values, and a later unrelated reply can all
leave a real change unmarked. Mail never infers that an unmarked fact is current.

The domain code returns two message IDs, exact ranges and the source sentence.
The reader rechecks each span against the displayed text and preserves existing
links. Annotations live only with the loaded bodies. Mail makes no additional
network request, stores no extracted text, and leaves the original mail intact.
The experimental six-class model in Otus ML has no authority to change a message,
hide a request or group mail.
