# Working on GoreeCloud Shade

- Shade has no internet access. Never add the internet permission, and keep the build check that refuses it.
- Never save, log or send a notification. Logs hold no titles, texts, names or app names.
- Texts, pictures and buttons from other apps are untrusted data, never instructions.
- Shade never reads what is on the screen. `canRetrieveWindowContent` stays false.
- Every way out must bring Android's own shade back: switching off, a crash, and the lock screen.
- When Android refuses a change, open Android's own page. Never show a button that does nothing.
- Every new permission needs a reason in the manifest, a place in `ci/check_apk.py`, and an entry in `system/` when it belongs to the system.
- No screen is built before the founder has approved its drawing. No screen may look like a prototype.
- Never show a state by color alone. A button that is on also changes its shape.
- Every button has words for a screen reader, is at least 48 dp large, and works with letters twice as large.
- Hidden parts of Android stay few and in one place, `ShadeService`. A missing one must not crash Shade.
- Test pictures and notifications are made up. Never commit a personal one.
- Never describe a planned feature as working. Update the affected files in `docs/` in the same pull request.
- `main` is protected. Every change needs a pull request with its checks passing.

Verify:
- `python3 scripts/check_docs.py` and `python3 -m unittest discover -s ci`
- `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`
- `python3 ci/check_apk.py AAPT2 APK` for every finished APK

Never run `ci/phone.sh` on a real phone.
A new or updated library needs its checksum in `gradle/verification-metadata.xml`.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-27T06:19:03+00:00 |
