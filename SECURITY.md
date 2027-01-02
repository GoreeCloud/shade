# Security and privacy

> In development. There is no release yet.

A notification shade sees private messages and can change the phone. That is why Shade does as little as possible and proves it.

## What Shade promises
1. No internet access. A check reads the finished APK and fails the build if the permission is there.
2. Notifications stay in memory while Shade runs. Nothing is saved, logged or sent.
3. Shade does not read what is on the screen, although Android calls its kind of service an accessibility service. It needs that kind only for its place above other apps.
4. On the lock screen Shade steps aside, so it cannot show a message to a stranger there.
5. When the screen goes off, an open shade closes.
6. When Shade stops, Android's own shade comes back.

## System permissions
Shade is a part of the system and holds eight permissions that a normal app cannot get. They are listed in [one file](system/privapp-permissions-com.goreecloud.shade.xml), and a check compares it with the app.

| Permission | Why |
| --- | --- |
| STATUS_BAR | Switches Android's shade off while Shade runs |
| DUMP | Asks Android whether the page behind the status bar is light and whether an app fills the screen. It would also open other reports of Android. Shade asks only for this one and keeps only these two answers |
| BLUETOOTH_PRIVILEGED | The Bluetooth button |
| MODIFY_PHONE_STATE, READ_PRIVILEGED_PHONE_STATE | The mobile data button |
| WRITE_SECURE_SETTINGS, MODIFY_DAY_NIGHT_MODE | The dark theme button |
| START_ACTIVITIES_FROM_BACKGROUND | Opens what you tap |

## What other apps can reach
Only two services can be reached from outside, and only by Android itself. Test builds have one more door for made-up notifications. A check refuses it in a release.

## Threats
| Threat | Answer |
| --- | --- |
| An app sends a huge text or a broken picture | Texts are cut, pictures are drawn at one fixed size, and errors leave the place empty |
| An app names itself like a GoreeCloud app | Only the exact package names count, and Android protects those by their signature |
| Android changes a hidden part | Shade leaves Android's shade on |

## Report a problem
Security problems in Shade go to **GoreeCloud Support**, like those of every GoreeCloud product. Please don't open a public issue.

1. Open the [private form](https://github.com/GoreeCloud/support/security/advisories/new). Only GoreeCloud can read what you write there. You need a GitHub account.
2. Write "Shade", and the version or the commit.
3. Say what happens and how to make it happen again. Leave out passwords, keys and personal data, yours and those of other people.

Support has no server of its own yet. Until it has, this form on GitHub takes its place.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T02:43:24+00:00 |
