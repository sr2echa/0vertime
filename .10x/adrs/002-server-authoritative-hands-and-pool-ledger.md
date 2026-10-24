# ADR-002: Server-authoritative hands, ledger-backed pool, server-side responsible-play
**Status:** Accepted · **Date:** 2026-10-22 · **Feature:** overtime-v1 · **Author:** 10x-Team

## Context
Minutes won on a hand raise a real limit and feed a shared pool. A client-side shuffle would be trivially cheatable; local-only caps/pauses vanish on reinstall.

## Decision
The server shuffles with `SecureRandom`, stores hand state, and settles in one DB transaction that also appends to the pool ledger. Cap, pause, one-open-hand and abandoned-hand-is-loss are enforced server-side per account. The client sends `appId`, `remainingMinutes`, `stakeMinutes`, then `hit`/`stand`, and applies the returned `delta` to its local limit.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Client deals, server records | Works offline, simple | Cheatable; pool numbers meaningless | Defeats shared pool |
| Commit-reveal RNG | Provable fairness | Complex for a minutes game | Overkill, server is trusted |
| Mutable pool counter | Simplest | No audit trail, races | Ledger is one extra table |

## Consequences
+ Cheat-resistant, rules hold across devices and reinstalls.
- Play needs network and an account (matches the design: limits work without either).
- `remainingMinutes` is client-reported, so a modified client can stake minutes it doesn't have; only the cap and pool bound the damage.

## Risks
A paid-out pool can go dry: hands are refused when `pool < stake`, seed value configurable.

## Dependencies
ADR-001. Contract in `docs/api/contract.md`.

## Amendment 2026-10-23: solo play is local
Only **pool** hands are server-authoritative. Solo hands run on the phone (same rules, `core/Blackjack.kt`), with the cap, pause and an open hand persisted locally, so Play works with no account and no network. A solo hand changes only that app's limit for the day. Trade-off accepted: local rules can be reset by clearing app data or reinstalling; that only hurts the person playing against their own limits. Pool hands keep the server rules above, and server pause/cap data is merged in without ever shortening a local pause.

## Amendment 2026-10-23 (2): pools are per app and chosen on purpose
A pool hand can only be started from an app's page in the Pool tab; there is no solo/pool switch on the commit screen. Each app has its own pool (ledger rows carry `appId`, balance = seed + sum for that app), so Chrome minutes and YouTube minutes never mix, and `pool_low` is judged against that app's pool. The phone-time pool stays a single global display number.
