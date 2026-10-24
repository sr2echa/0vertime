# SDE: overtime-v1
**Built**
- `server/` (Kotlin, Ktor, Exposed, H2/Postgres): auth by email code + JWT, server-dealt hands, append-only pool ledger, cap/pause/abandon rules, day stats, friends, board, WebSocket pool feed. 17 tests.
- `android/` (Kotlin, Compose, no Material components): all 28 screens from `design/Phone5.dc.html`, dark/light, six accents, the design's motion (fadeUp, press-scale, floaty, orbit, deal-in, pop, shake, confetti, pulse). Fonts bundled (Instrument Serif, Geist, Geist Mono), Phosphor icons. Real enforcement: usage events, foreground watcher, `LockActivity`, device admin, 15-minute notification, essentials excluded. 3 unit tests.
- Permissions use the real system flows (usage access, overlay, device admin, POST_NOTIFICATIONS) instead of the prototype's mock dialogs.

**Deviations from the design / plan**
- Account screen gained an email field and a code step (needed for real sign-in). Google/Apple buttons are stubs.
- Pause screen needs a confirm tap before committing (long pauses are irreversible).
- Device-admin "Turn off" with a visible 24h wait lives on the permissions check screen.
- Phone-pool copy no longer claims bonuses are paid from it (they are paid from the in-app ledger).
- Coin stack compresses so 7 coins stay inside the felt slot.
- Reset is a self-healing check, not an alarm (ADR-003 note).
- Prototype "Demo:" links and `debug_screen` intent extra exist, debug builds only.

**Tech debt**
- Single `AppViewModel` is large; split per feature if it grows.
- App state is one JSON blob in SharedPreferences (JWT included, see security).
- No Room, no navigation library, by choice.
- Placeholder launcher icon (ring). `drawable/ic_launcher.xml` is now unused (could not delete in this session).

**Update 2026-10-23**
- Removed the in-app "turn off protection" (24h wait) control and its state; device admin only blocks uninstall.
- Solo play is fully local: `core/Blackjack.kt` engine, persisted open hand (15 min abandon = loss), local cap with next-day raise, local pause. Pool hands still use the server; Play intro, Pool and Friends tabs show a "Join the pool" card when signed out. Solo/Pool selector on the commit screen.
- Tests: Android 4 (adds solo engine rules).
- Real launcher icons replace the initials tiles everywhere (lists, picker, detail, bet pills, pool list); initials stay only as a fallback for apps that are not installed (welcome mock rows). Picker: selected = ring + check, unselected = greyed.
- Pool tab: App pools list (one per limited app) -> pool page -> "Play in the X pool". Solo/Pool switch removed from the commit screen. Server gained per-app pools (`GET /v1/pools`, `appId` on pool + live socket).
