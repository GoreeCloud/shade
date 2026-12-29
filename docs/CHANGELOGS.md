# Changelogs

## 0.3.0-dev, in development
- New: an own lock page, in front of Android's lock screen. Only Android can unlock, with the PIN or a finger.
- Candidate fix: accumulate lock-page drag distance before asking Android to unlock, so the release does not read an outdated animation position. The twice-size font test now also checks the PIN page and locked state. The next hosted run passed the large-text swipe and locked-state checks but failed the normal swipe. Keep the parent drag and scroll-edge drag distances independent so cancellation of one cannot erase the other; the next hosted run still failed the normal swipe, while large text and locked-state checks passed. Debug-only diagnostics now distinguish delivery of touch events, gesture release and threshold, page removal and Android gate callbacks. They contain fixed lifecycle labels and booleans only; no coordinates, notifications, app names, or credentials. Release diagnostics are a no-op. The existing assertions and Android authentication remain unchanged; the trace then confirmed a complete normal swipe, threshold, successful activity start and resume, followed by Android cancelling the credential request before a PIN was entered. The gate now waits for its own window focus before making one Android request, or returns to the lock page after three seconds if focus never comes. It does not retry a cancelled request, supply a PIN, or bypass Android. Focus, pause and stop labels distinguish the next failure. See [Android KeyguardManager](https://developer.android.com/reference/android/app/KeyguardManager). Hosted verification is needed.
- Changed: the brightness in the status bar is written as 58%, so that it fits.

## 0.2.0-dev, in development
- New: an own status bar. It shows the apps with something new in their colors, and a call, trouble, a timer, music or charging in one place.
- Changed: blue instead of purple, called Clear sky.
- New: slide along the status bar for the brightness, tap it twice to lock the phone.
- Fixed: the VPN button always looked switched off, because Shade was not allowed to see the network.
- Fixed: after unlocking with a PIN, Shade could stay away until the screen went off and on again.

## 0.1.0-dev, in development
- First version: notifications in groups, answers, bring back later, music, five buttons with the brightness, and a page with all buttons.
- The checks keep the release version without a signature, so that it can be signed with Shade's own key. The release version is tried on the test phone too.
- Fixed: a notification without words was left out. It is shown with the app's name now.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.8 |
| External document version | 1.0.0 |
| Last edited | 2026-12-29T12:03:00+00:00 |
