# Overtime: design spec

**Date:** 2026-10-22 · **Status:** approved by user · **Source design:** `design/Phone5.dc.html` (28 screens), board `design/Overtime v5.dc.html`

## What it is
A per-app screen time limiter (Android first, iOS/Swift later, same monorepo). Core value: daily limit per app, lock at zero, reset 06:00. Optional "twist": play one blackjack hand with the minutes left on an app. Win = that app's limit grows by the stake, lose = stake is gone for the day. Minutes only, never money. Cards are the hook; the product is the blocker.

Two addictions, one loop: the screen is limited, and the card game is limited harder (hand cap, pause, lost time stays lost, nothing can be bought back).

## Scope (v1)
| Area | In |
|---|---|
| Android app (Kotlin, Compose) | All 28 screens in the design, dark/light, 6 accents, motion ported; real enforcement |
| Server (Kotlin, Ktor) | Auth (email code), hands, pool ledger, day stats, friends, board, live pool socket |
| Multiplayer | Async social as designed: global pool, focus board, follow friends, friend profiles. No shared tables |
| Auth | Email code + display name. Google/Apple buttons are stubs until client IDs exist |
| Out | iOS app, real shared-table play, store assets beyond copy, payments (never) |

## Architecture
```
overtime/
  android/   Compose app, package-by-feature, manual DI
  server/    Ktor + Exposed, H2 dev / Postgres prod
  docs/api/  contract.md  (single source for server, Android, iOS)
  design/    HTML source of truth for visuals
```
- **Server is authoritative for hands.** It shuffles (`SecureRandom`), holds hand state, applies the minutes delta to the pool ledger in one transaction. Client sends `appId, remainingMinutes, stakeMinutes` and then `hit` / `stand`.
- **Pool = append-only ledger.** In-app pool pays bonuses and absorbs spent minutes; hands are refused when it is too low. "All phone time" pool is cumulative saved minutes (display).
- **Responsible-play rules live on the server**, so reinstalling or editing the app cannot dodge them: daily cap (raise applies next day), pause 24h/7d/30d with no early exit, one open hand, abandoned hand = loss.
- **Android enforcement:** `UsageStatsManager` counts foreground time since 06:00; a foreground service watches the front app; at zero a `LockActivity` covers it and sends the app home; device admin blocks uninstall; a 15-minute notification fires; essentials never lock; WorkManager/alarm handles the 06:00 reset and nightly stats upload.
- **Local-first:** limits, usage and hand history are on-device (Room/DataStore). The app works with no account and no network; only Play needs the server.

## Branding, PR, copy (the "not a gambling app" rule)
- Category: Productivity / Tools (digital wellbeing). Tagline: "Less screen. More day."
- Vocabulary: hand, commit, bonus minutes, spent. Banned in UI, store copy and server strings: bet, wager, stake (internal code only), casino, jackpot, win money, gamble.
- The twist is always labelled optional, separate from limits, minutes only, "no cash value".
- Built-in harm limits are product features and marketed as such: hands per day (default 3), pause play, lost minutes stay lost, support line in Settings and on the Pause screen.
- We do not hide the card game from stores. Content-rating questionnaires and listings disclose a simulated card game with no real-money wagering. Expect a simulated-gambling rating (likely 17+). Mislabelling is the fastest route to a takedown.

## Success criteria
1. Every screen on the board renders on the emulator and matches the design (spacing, type, colour, motion) in dark and light.
2. A limited app actually locks at its limit on the emulator; essentials never lock.
3. A full hand (commit, hit/stand, settle) round-trips through the server and moves the limit and the pool.
4. Cap, pause and lost-minutes rules hold when the client misbehaves (server tests).
5. `./gradlew test` passes in `server/` and `android/`.

## Risks
- Android can't stop a user deactivating device admin; our toggle enforces the 24h wait and the admin blocks uninstall, nothing more. Documented limitation (ADR-003).
- Usage minutes are client-reported; board is social, not competitive. Stake can't exceed declared remaining and the daily cap holds regardless.
- Play Store policy on accessibility/overlay/usage apps: use only usage access + overlay + device admin, no accessibility service.
