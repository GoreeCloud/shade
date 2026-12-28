# Security and privacy

> In development. There is no release yet.

A notification shade sees private messages and can change the phone. That is why Shade does as little as possible and proves it.

## What Shade promises
1. No internet access. A check reads the finished APK and fails the build if the permission is there.
2. Notifications stay in memory while Shade runs. Nothing is saved, logged or sent.
3. Shade does not read what is on the screen, although Android calls its kind of service an accessibility service. It needs that kind only for its place above other apps.
4. The lock page never says what a message or notification is about. It shows who wrote and which app has something new, and less when Android's settings for the lock screen say so.
5. Only Android can unlock. The lock page lies in front of Android's lock screen, which stays active behind it. Shade never sees the PIN.
6. When the screen goes off, an open shade closes.
7. When Shade stops, Android's own shade, status bar and lock screen come back.

## System permissions
Shade is a part of the system and holds nine permissions that a normal app cannot get. They are listed in [one file](system/privapp-permissions-com.goreecloud.shade.xml), and a check compares it with the app.

| Permission | Why |
| --- | --- |
| STATUS_BAR | Switches Android's shade off while Shade runs |
| DUMP | Asks Android whether the page behind the status bar is light whether an app fills the screen, and whether something lies in front of the lock screen. It would also open other reports of Android. Shade asks only for these two and keeps only these answers |
| SUBSCRIBE_TO_KEYGUARD_LOCKED_STATE | Learns at once when the phone is locked or unlocked |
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
| Someone takes the lock page away | Android's own lock screen is behind it, and still locked |
| The page hides a call, an alarm or the power menu | Shade looks for them once a second and at every change, and steps aside. In doubt Android's lock screen stays |
| Android changes a hidden part | Shade leaves Android's shade on |

## Report a problem
Use [private vulnerability reporting](https://github.com/GoreeCloud/shade/security/advisories/new). Please do not open a public issue for a security problem.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-28T01:31:47+00:00 |
