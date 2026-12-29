# Implemented features

Built up to version 0.3.0-dev. The evidence is the check of the pull request that added each part: unit tests, a check of the finished app file, and a walk through every page on an Android 17 emulator. Version 0.2.0-dev runs on a OnePlus Nord N200 since December 27, 2026. **The lock page has not been on a real phone yet.**

| Area | What it does |
| --- | --- |
| Opening | One pull from the top edge, two fingers for the buttons. Back, a pull up or the home button closes it |
| Android's shade | Off while Shade runs, back when it stops or the phone is locked |
| Notifications | People, GoreeCloud and other apps, silent ones folded together, progress bars, up to two buttons of the app |
| Answers | The last messages, suggestions of the app and a text field |
| Later | 15 minutes, 1 hour, tonight or tomorrow |
| Remove | Swipe right, or all at once |
| Music | Title, back, pause or play, next |
| Buttons that switch | Wi-Fi, Bluetooth, quiet hours, mobile data, light, rotation, dark theme, brightness, volume |
| Buttons that open something | Alarm, hotspot, airplane mode, battery saver, VPN, screenshot, lock, power, settings |
| Status bar | The time, a moon in quiet hours, up to three apps with something new, Wi-Fi or mobile data, and the battery with its number. Turns dark on a light page and leaves when an app fills the screen |
| What is going on | One of these in the bar, the most important first: a call, trouble that a GoreeCloud app reports, a timer, music, charging with the time when it is full. A tap opens it |
| Fingers on the bar | Down opens the shade, along it changes the brightness, two taps lock the phone |
| Lock page | Clock, date, the next alarm of the next 24 hours, music with its progress, up to four lines with people and apps, flashlight and camera. A swipe up or a tap on a line asks Android to unlock |
| Stepping aside | For a call, an alarm, the camera and the power menu |
| Look | Clear sky, blue, in light and dark, Figtree, larger letters, no movement when animations are off |

## Known limits
- The December 28 hosted walk-through failed the twice-size font swipe check; regular PIN, wrong PIN, camera and fingerprint checks passed. The December 29 run passed the twice-size font swipe and locked-state checks, but failed the normal-size swipe; the separate drag-path candidate still needs hosted verification.
- The lock page hides Android's volume slider. The buttons still change the volume.
- The shade does not open on the lock page.
- The status bar shows no signal strength, and no sign of its own for Bluetooth, vibration, VPN or location.
- A timer or call shows only when its app gives Android the time in the usual way. GoreeCloud Notify does not mark server trouble yet.
- Airplane mode, hotspot and battery saver open Android's page.
- A change on a button can take up to one second to show.
- English only.
- Not tried with a work profile, tablets, foldables or a screen reader yet.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.5 |
| External document version | 1.0.0 |
| Last edited | 2026-12-29T10:32:00+00:00 |
