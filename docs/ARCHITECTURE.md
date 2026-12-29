# Architecture

| Part | Task |
| --- | --- |
| `ShadeService` | An accessibility service. Holds the status bar and the window of the shade. Switches Android's own ones off and on |
| `NotificationReader` | Android's notification listener. Keeps the current notifications in memory and uses their buttons |
| `Notes.kt` | The rules: groups, order, waiting times. No Android inside, so they are unit tested |
| `Device` | Reads and changes the phone. Each call can be refused and then says so |
| `StatusBar`, `BarParts.kt` | The bar and what a finger on it does. `BarParts.kt` has the rules, without Android inside, so they are unit tested |
| `LockPage`, `LockParts.kt` | The lock page. `LockParts.kt` decides what may be shown and when the page steps aside, without Android inside |
| `LockGate` | Asks Android to unlock and opens what was tapped |
| `WindowReport` | Asks Android whether the page behind the bar is light, and whether an app fills the whole screen |
| `ShadeWindow`, `Buttons`, `Look`, `Symbols` | The pages, written with Jetpack Compose and GoreeCloud UI |

## Decisions
- **An accessibility window instead of a changed Android.** It works with the official LineageOS, so updates keep coming. The price: Shade must be a part of the system for one hidden call, `StatusBarManager.disable`.
- **Android takes a pull over after a short way.** Shade therefore opens after 24 dp, or when the touch is taken away, and does not follow the finger the whole way.
- **The color of the status bar comes from Android's own decision.** Shade reads the report of the window manager for it, with the permission `DUMP`. The other way would be a picture of the screen every second, and Shade must never see the screen. The report names windows, but Shade keeps only two answers from it: light or dark, shown or hidden. Without an answer Android's bar stays.
- **The bar looks every one and a half seconds,** and at once when another page comes to the front. A video that fills the screen inside the same page can therefore keep the bar for a moment.
- **The lock belongs to Android.** The lock page is only a window in front of Android's lock screen. An app on top of the lock was the other way, but then Android stops listening for a finger. This way it keeps listening, and a fault in Shade leaves the phone locked.
- **On the lock page the shade stays closed,** so that nobody reads messages there.
- **Nothing is stored.** The first version has no settings and no files.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-28T01:31:47+00:00 |
