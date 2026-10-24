# ADR-003: Android enforcement via usage access, overlay and device admin
**Status:** Accepted · **Date:** 2026-10-22 · **Feature:** overtime-v1 · **Author:** 10x-Team

## Context
Design requires counting minutes per app, locking at zero, uninstall protection, 15-minute alerts, 06:00 reset, essentials never locked.

## Decision
- Count: `UsageStatsManager.queryEvents` since the last 06:00, summing ACTIVITY_RESUMED to PAUSED per package.
- Watch: foreground service (`specialUse`, persistent low-key notification) polls the front app about once per second while the screen is on.
- Lock: when remaining <= 0 for a limited app, start `LockActivity` (allowed from background thanks to the "display over other apps" grant) and send the user Home. No accessibility service.
- Protect: `DeviceAdminReceiver`; an active admin blocks uninstall. Our own "turn off" action enforces a 24h wait and the admin's disable prompt explains it.
- Alerts: notification at <= 15 min if the per-app toggle is on.
- Reset: exact-ish alarm + WorkManager fallback at 06:00; usage is recomputed from events so a missed reset self-heals.
- Essentials: dialer, SMS, maps, banking, OTP, health packages resolved at runtime; excluded from the picker and never locked.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| AccessibilityService | Instant detection, can block in-app | Heavy Play policy scrutiny, scary permission | Policy and trust cost |
| Overlay view in a service | No activity flash | Lifecycle plumbing for Compose, no real back-stack control | LockActivity is simpler |
| DevicePolicy/Device Owner | Real lock | Requires provisioning, not consumer-viable | Not shippable |

## Consequences
+ Three permissions the design already explains; no accessibility.
- Detection latency up to ~1s; lock screen can flash the app briefly.
- Device admin can be deactivated by the user from system settings: documented, the 24h wait is only on our toggle.
- Foreground service may be killed by aggressive OEM battery managers; surface a warning in Settings.

## Risks
Android 14+ foreground-service type rules, background activity launch rules. Mitigated by overlay grant and `specialUse`.

## Dependencies
ADR-001.

## Update 2026-10-23
The in-app "turn off protection after 24h" control was removed. Device admin now simply blocks uninstall while active; users can still deactivate it in system settings, and the admin disable prompt warns that limits go with it.

## Implementation note (2026-10-22)
Reset is not an AlarmManager/WorkManager job. `OvertimeApp.closeDayIfNeeded()` runs on every watcher tick, on app start and on boot; it rolls the day when the 06:00 key changes, so a missed reset heals itself. Upload of yesterday's stats happens there too. Revisit if the service is killed for long stretches on aggressive OEMs.
