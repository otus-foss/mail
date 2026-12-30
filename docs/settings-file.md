# Settings file

**Export settings** and **Import settings**, under **Settings › Privacy & security › This device**,
copy the settings of one device to another. The rows show where the platform can open and save
files: Android today.

## Format

UTF-8 JSON, saved as `Otus Mail settings.json`:

```json
{
    "format": "otus-mail-settings",
    "version": 1,
    "accounts": [
        { "id": "1", "address": "ada@example.org", "folders": { "1": ["Clients", "2024"] } }
    ],
    "sections": {
        "appearance": { "theme": "black #5B8CFF", "date_format": "..." },
        "reading": { "show_quotes": true },
        "folder_colors": { "1:1": "Orange" },
        "pinned_addresses": { "1": ["team@example.org"] }
    }
}
```

- `format` and `version` come first, so a file that was cut off still counts as a damaged settings
  file. Reading takes the keys in any order.
- `accounts` lists only accounts that a section names. Login ids and mailbox ids mean nothing on
  another device, so each account and folder gets a number instead. An account has its address, and
  a folder its names from the top level down.
- A folder in a section is `<folder>:<account>`, both by number.
- `sections` has one object per kind of setting. Values keep the text form of the device store.
  Text of several lines, such as the inbox pills, is a list of lines.
- Defaults are written too, so an import also resets what was changed on the other device. An action
  bar on its default is saved as `default` and follows later defaults.
- Unknown fields and sections are ignored. `version` goes up only when an older app can no longer
  read the file as it was meant.

To add a kind of setting, implement `SettingsPart` in the feature that owns it and list it in
`settingsParts` (`app/SettingsFileWiring.kt`). `BehaviorPartTest` fails when a new Mail behavior key
is in no section and has no reason to be left out.

## What is in the file

| Store | In the file | Reason |
| --- | --- | --- |
| Theme with custom themes, app icon, animation, font, date format | `appearance` | |
| Mail behavior: inbox, pills, filter panel, list, categories and their senders, Read later | `inbox` | |
| Mail behavior: sidebar, start page, letter index side | `sidebar` | |
| Mail behavior: swipes and action bars | `actions` | |
| Mail behavior: mark as read, quotes, highlight length and amount, download ahead, find dates and find more | `reading` | Only a recognized string replaces a highlighting choice. Missing or invalid values keep that choice on this device. |
| Mail behavior: signature in replies, undo send | `writing` | |
| Mail behavior: load images, photo details, avatars, screen, keyboard | `privacy` | |
| Mail behavior: alert buttons, update toasts | `alerts` | |
| Notification previews | `previews` | |
| Folder colors | `folder_colors` | |
| Pinned addresses | `pinned_addresses` | |
| Allowed senders | No | They would load images from hosts not allowed on the other device. |
| Keep mail for, on the Storage page | No | How much mail fits depends on the device. |
| Reminders | No | They name mail on one device. |
| Saved views and their sidebar pins | No | Views are not exported yet, so an import keeps the pins of this device. |
| Templates | No | Not exported yet; they stay on this device. |
| Newsletters the user left | No | A record of what this device sent. |
| Load images through | No | A relay is a host to choose on each device. |
| Icons from, Bulwark address | No | Also hosts to choose on each device. |
| Relay access token, relay tokens | No | Credentials. |
| Logins and passwords | No | Credentials. Import never signs in. |
| Addresses last written from | No | A history of use. |
| First run finished, color tips shown | No | State of one device. |
| Read later folder ids | No | Found again by name. |
| Mail cache, downloads, contacts, drafts, outbox, waiting changes, waiting folder changes | No | Mail and people, not settings. |
| Email states, image queue, states, facts, and cache | No | State of one device. |
| Push service, subscriptions, keys, push problems, device id | No | They belong to one device. |

Signatures are not in the file because the server keeps them.

## Import

A picked file is refused, with the reason, when it

- is not a settings file: not JSON, or JSON without the `format` above;
- is too large: over 1 MiB, or more than 10,000 entries in one list or object;
- is damaged: cut off, a wrong or missing field, or nested deeper than 32 levels;
- is from a newer version: `version` is higher than this app knows;
- cannot be read by the device.

The sheet then names what the file holds and lists its accounts. Each one suggests the account here
with the same address, and the user can pick another or **Don't import**. One account here takes the
settings of at most one account of the file.

- **Merge** keeps the entries here and adds the file's, which win where both have one. This covers
  custom themes, folder pills, category senders, notification previews, folder colors, and pinned
  addresses. Other settings take the file's value.
- **Replace** keeps only the file's entries. An account here that no account of the file goes to
  keeps its folder colors, folder pills, pins, and previews.

A folder is found by its path, ignoring case. A color or pill of a folder that is missing here is
skipped. A value this version cannot read keeps the one here.

Import changes stored settings only. It sends no mail, touches no Sieve script, and signs in to
nothing. Four settings have a limit:

- **Read later** stays off when it is off here, because turning it on creates a folder on the
  server. Its pill, swipes, and buttons are left out with it.
- **Load images** takes the file's choice only when it loads the same or less than the one here.
- **Website icons** stays off when it is off here.
- **Find more dates** stays off when it is off here, or when only the file turns Find dates in mail
  on, because using it downloads the [date model](date-model.md).

If a store refuses a change, the changes before it are undone and a toast says that nothing changed.

The sheet, the file, and its choices come back after Android ends the app, for files of up to 64K
characters. A longer file closes the sheet. A turn of the phone while the system's file dialog is
open keeps the picked file. A change that rebuilds the screen then, such as a switch to dark mode,
loses it, and the user picks it again.
