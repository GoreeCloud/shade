# Architecture

| Part | Task |
| --- | --- |
| `ShadeService` | An accessibility service. Holds an invisible strip over the status bar and the window of the shade. Switches Android's shade off and on |
| `NotificationReader` | Android's notification listener. Keeps the current notifications in memory and uses their buttons |
| `Notes.kt` | The rules: groups, order, waiting times. No Android inside, so they are unit tested |
| `Device` | Reads and changes the phone. Each call can be refused and then says so |
| `ShadeWindow`, `Buttons`, `Look`, `Symbols` | The pages, written with Jetpack Compose and GoreeCloud UI |

## Decisions
- **An accessibility window instead of a changed Android.** It works with the official LineageOS, so updates keep coming. The price: Shade must be a part of the system for one hidden call, `StatusBarManager.disable`.
- **Android takes a pull over after a short way.** Shade therefore opens after 24 dp, or when the touch is taken away, and does not follow the finger the whole way.
- **The lock screen belongs to Android.** Shade switches Android's shade back on there until its own lock page is approved.
- **Nothing is stored.** The first version has no settings and no files.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-27T06:19:03+00:00 |
