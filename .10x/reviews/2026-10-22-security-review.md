# Security review, 2026-10-22
**Scope:** server auth/hands/pool, Android manifest, enforcement, local storage.

| # | Finding | Severity | Status |
|---|---|---|---|
| 1 | JWT was kept in plain SharedPreferences inside the state blob | Medium | **Fixed 2026-10-23**: AES-GCM with a non-exportable Android Keystore key (`TokenVault` in `Store.kt`); blob no longer carries it and is scrubbed on start. Verified on emulator: ciphertext only, survives restart |
| 2 | No email provider: outside `OVERTIME_DEV` login codes are stored but never sent | High for launch | Open: add provider before release |
| 3 | `/auth/start` throttle is in-memory, keyed on socket IP, ignores `X-Forwarded-For` | Medium | **Partly fixed**: `OVERTIME_BEHIND_PROXY=true` installs `XForwardedHeaders` so the throttle sees the client IP. Still per-instance (shared store needed for >1 replica) |
| 4 | `remainingMinutes` is client-reported, so a modified client can stake minutes it lacks | Medium (by design, ADR-002) | Mitigated by cap, pool check, social-only board |
| 5 | Editing `tzOffsetMinutes` can shift the 06:00 boundary and the hands-today count | Low | **Fixed 2026-10-23**: `PATCH /v1/me` returns `409 tz_locked` when the new tz would lower today's hand count (test added) |
| 6 | Device admin can be deactivated from system settings; our 24h wait only gates our own toggle | Low | Documented limit (ADR-003) |
| 7 | `QUERY_ALL_PACKAGES`, overlay, usage access, `specialUse` FGS need Play declarations | Process | See docs/compliance.md |
| 9 | Solo cap/pause/hand state is local, so clearing app data or reinstalling resets it | Low (self-imposed limits) | Accepted (ADR-002 amendment); pool hands stay server-enforced |
| 8 | Cleartext HTTP allowed only for `10.0.2.2` / `localhost`; release must use https | Info | OK |

Checked and fine: codes hashed at rest, 5 attempts/10 min TTL, JWT secret must be 32+ chars outside dev, inputs validated at the edge, no stack traces to clients, `allowBackup=false`, receivers not exported except the admin receiver (system-permission protected), debug helpers gated by `BuildConfig.DEBUG`, dev-seed players only when `OVERTIME_DEV=true`.
