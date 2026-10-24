# Status
Phase: **Verification done for the dev build; delivery not started** (2026-10-22)
- [x] Spec, ADR-001..004, role decisions
- [x] Server built, 17 tests green
- [x] Android app built, all 28 screens ported, 3 unit tests green
- [x] Real enforcement verified on emulator (lock over Chrome)
- [x] Full hand verified end to end against the dev server
- [ ] Notification delivery, 06:00 rollover, reboot restart: not verified
- [ ] Postgres + Docker run, CI, real email, Google/Apple sign-in
- [ ] Final icon, store listing, Play declarations
- [ ] iOS (Swift) app
Security items 1, 5 fixed and 3 partly fixed on 2026-10-23 (server 18 tests, Android 3). Email provider still open. 2026-10-23: admin revoke removed; Play now works offline (solo), pool needs account + server. 2026-10-23: real app icons everywhere; pools are per app and played only from the Pool tab (server 22 tests, Android 4). Nothing committed to git yet.
