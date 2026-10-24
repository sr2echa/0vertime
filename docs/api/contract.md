# Overtime API v1

Contract shared by `server/`, `android/` and the future iOS app. JSON over HTTPS, `Authorization: Bearer <jwt>` on everything except `/v1/auth/*` and `/health`. Errors: `{"error":"<code>","message":"<human text>"}` with the HTTP status noted below.

Wording rule (all user-facing strings, server included): "hand", "commit", "bonus", "spent". Never bet / wager / casino / jackpot / win money.

Card: `{"r":"A|2..10|J|Q|K","s":"♠|♥|♦|♣"}`. A hidden dealer card is `{"r":"?","s":""}`.
Dealer rule: hits below 17, stands on all 17s. Win = stake added to the app's limit, lose = stake removed, push = unchanged. Blackjack (21 on first two cards) auto-stands, no 3:2 bonus.

## Auth
| | | |
|---|---|---|
| `POST /v1/auth/start` | `{email}` | `200 {"sent":true,"devCode":"123456"?}` (`devCode` only when `OVERTIME_DEV=true`) |
| `POST /v1/auth/verify` | `{email, code, displayName, tzOffsetMinutes}` | `200 {token, user:Me}`; creates the account on first verify. `401 bad_code` |

Codes: 6 digits, 10 min TTL, 5 attempts. Display name: 2-14 chars, unique case-insensitive (`409 name_taken`).

## Me
`Me = {id, displayName, handCap, handsToday, pausedUntil: epochMs|null, tzOffsetMinutes}`

- `GET /v1/me` -> `Me`
- `PATCH /v1/me` `{displayName?, handCap?, tzOffsetMinutes?}`; `handCap` in `{1,3,5,0}` (0 = no cap). Lowering applies now, raising applies from the next day (`handCap` in the response is the *effective* cap).
- `POST /v1/me/pause` `{duration:"24h"|"7d"|"30d"}` -> `Me`. Cannot be shortened or removed. A longer pause may replace a shorter one.

Day boundary is 06:00 in the user's `tzOffsetMinutes`.

## Hands (server deals)
`Hand = {id, appId, stake, state:"player_turn"|"settled", player:[Card], dealer:[Card], playerTotal, dealerTotal|null, outcome:"win"|"lose"|"push"|null, delta:int|null, handsToday}` (`dealerTotal` is null while the second dealer card is hidden).

- `POST /v1/hands` `{appId, remainingMinutes, stakeMinutes}` -> `Hand`. Errors: `403 paused`, `403 hand_cap`, `409 pool_low` (that `appId`'s pool, minus stakes reserved by open hands in the same app, can't cover the stake), `422 bad_stake` (stake < 1 or > remainingMinutes), `409 hand_open` (finish the open hand first; the open hand is returned by `GET /v1/hands/open`).
- `GET /v1/hands/open` -> `Hand | 404`
- `POST /v1/hands/{id}/hit` -> `Hand`
- `POST /v1/hands/{id}/stand` -> `Hand` (dealer fully played, settled)
- An open hand abandoned for 15 min settles as a loss on next request (no walking away from a bad hand).

## Pool
Pools are **per app** (`appId` = Android package name). Pool hands are only played from the Pool section; solo hands never touch the server. A pool's balance = `OVERTIME_POOL_SEED` + the sum of its ledger rows (seeded lazily, so an app with no activity shows the seed).
- `GET /v1/pool?appId=<id>` -> `{inApp:{pool, spentToday, paidOutToday}, phone:{pool, savedToday, underLimitsPct}, feed:[{text, delta}]}`; `inApp` and `feed` are that app's pool. Without `appId` (fallback): `inApp.pool` = sum of balances of all pools that have ledger rows (seed counted once per such pool; `0` if none), spent/paid are global sums, `feed` is global. `422 bad_request` if `appId` is present but blank or > 128 chars.
- `GET /v1/pools?appIds=a,b,c` -> `[{appId, pool, spentToday, paidOutToday}]`, one entry per requested id, in request order (an app with no activity returns the seeded balance). 1-20 ids, each <= 128 chars; otherwise `422 bad_request`.
- `WS /v1/pool/live?token=<jwt>&appId=<id>` sends an initial snapshot, then pushes `{inApp:{pool}, phone:{pool}}` after every change to that app's pool and whenever `phone.pool` changes. Without `appId`, `inApp.pool` is the aggregate (as in `GET /v1/pool` fallback) and pushes follow every pool change.

`inApp.pool` is the hand ledger: a lost hand adds `stake` to that app's pool, a won hand removes `stake`. A hand is refused (`pool_low`) when its app's pool (minus open-hand reserves for that app) `< stake`. `phone.pool` is global and unchanged: cumulative minutes saved by everyone who finished a day under their limits.

## Day stats (client reports, server trusts only for social display)
`POST /v1/stats/day` `{day:"YYYY-MM-DD", usedMinutes, savedMinutes, underLimits}` -> `204`. Idempotent per `(user, day)`; the last write wins for that day.

## Social
`Friend = {userId, name, savedWeek, netWeek}`; `Profile = Friend + {following, days:[7 ints, oldest first], underLimitsDays:int, record:{w,l}}`.

- `GET /v1/friends` -> `{following:[Friend], suggested:[Friend]}`
- `PUT /v1/friends/{userId}` / `DELETE /v1/friends/{userId}` -> `204` (follow / unfollow)
- `GET /v1/users/{userId}` -> `Profile`
- `GET /v1/board?scope=all|friends` -> `[{rank, userId, name, savedWeek, isMe}]` (top 20 plus the caller)
- `GET /v1/invite` -> `{link}`

`savedWeek` / `netWeek` are the sums over the last 7 days (net = hands won minus hands lost, in minutes).
