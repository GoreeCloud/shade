# GoreeCloud Shade

**Your notifications, buttons and status bar and lock screen, in your own look.**

Shade takes the place of the notification shade on phones with LineageOS. One pull from the top edge shows your notifications, grouped by what matters: people first, then GoreeCloud, then other apps. The buttons that you use most stay at the bottom, in reach of your thumb.

It is free and open source. It has no internet access, no account, no ads and no trackers. Notifications stay in memory and are never saved, logged or sent.

> **In development.** There is no release yet. [What works](docs/IMPLEMENTED%20FEATURES.md) and what does not is listed honestly.

## What it does

- Notifications in three groups, silent ones folded together at the end
- Answering a message without leaving the app you are in, with suggestions when the app offers them
- Swipe right to remove, swipe left to bring it back later: in 15 minutes, in 1 hour, tonight or tomorrow
- Music with back, pause and next
- Wi-Fi, Bluetooth, quiet hours, light and rotation at the bottom, with the brightness
- All buttons on a second page: volume, mobile data, dark theme, screenshot, lock, power and more
- Your own status bar: the apps with something new in their own colors, and one place for what is going on now, such as a call, a timer, music or the battery
- Slide along the status bar for the brightness, tap it twice to lock the phone
- Your own lock screen: a large clock, the next alarm, music, who wrote and which app has something new, the flashlight and the camera. It never says what a message is about
- Light and dark, and no movement for people who switched animations off

## What Android does not allow

- Airplane mode, the hotspot and the battery saver open Android's own page. An app may not switch them.
- Only Android can unlock. Its own page asks for the PIN.
- On the lock screen the shade does not open.

## How it gets on a phone

Shade must be a part of the system, because only then may it switch Android's shade off. A normal installation is not enough. [LineageOS Mods](https://github.com/GoreeCloud/lineage-os-mods) puts it there through the recovery of the phone, and has done so on one phone since December 27, 2026.

If Shade stops or is switched off, Android's own shade and status bar come back by themselves. Switch it off under Settings, Accessibility, Shade.

## Setup for developers

You need JDK 21, Gradle 9.7.1 and the Android SDK with platform 37.1 and build tools 36.0.0.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
python3 ci/check_apk.py "$ANDROID_HOME/build-tools/36.0.0/aapt2" app/build/outputs/apk/debug/app-debug.apk
```

`ci/phone.sh APK` builds Shade into an Android 17 emulator, uses it and keeps a picture of every page. It refuses to run on a real phone.

## Find your way around

- [Roadmap](docs/ROADMAP.md)
- [Planned features](docs/PLANNED%20FEATURES.md) and [implemented features](docs/IMPLEMENTED%20FEATURES.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Integrations](docs/INTEGRATIONS.md)
- [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)
- [Security and privacy](SECURITY.md)
- [Changelogs](docs/CHANGELOGS.md)

## License

[Apache-2.0](LICENSE). It contains the Figtree typeface under the [SIL Open Font License](app/src/main/assets/licenses/Figtree-OFL.txt). The name and icon are not covered by the code license.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-28T01:31:47+00:00 |
