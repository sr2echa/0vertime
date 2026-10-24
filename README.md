# Overtime

Per-app screen time limiter. Each app gets a daily limit and locks at zero (reset 06:00). An optional, separate twist lets you play one hand of blackjack with the minutes left on an app: win and the app's limit grows by the stake, lose and the stake is spent for the day. Minutes only, no money, no cash value. Hand cap, pause and lost-minutes-stay-lost are built in.

```
android/   Kotlin + Jetpack Compose app (native)
server/    Kotlin + Ktor API (auth, hands, pool ledger, friends, board)
docs/      api/contract.md (shared by server, Android, future iOS), compliance.md (copy + store rules)
design/    HTML design source of truth (Phone5.dc.html)
.10x/      spec, ADRs, decisions, status
```
iOS (Swift) comes later and reuses `docs/api/contract.md`.

## Run it
Server (dev: H2 file DB, seeded demo players, login code echoed in the response):
```bash
cd server && OVERTIME_DEV=true ./gradlew run        # http://localhost:8080/health
```
Android (emulator reaches the host at 10.0.2.2; override with `-PapiBase=https://...`):
```bash
cd android && ./gradlew :app:installDebug
adb shell am start -n app.overtime/.MainActivity
```
Tests: `./gradlew test` in `server/`, `./gradlew :app:testDebugUnitTest` in `android/`.

Physical phone instead of the emulator: `adb reverse tcp:8080 tcp:8080` and build with `-PapiBase=http://localhost:8080`. Solo play needs no server at all; only the pool, friends and the board do.

Debug builds only: "Demo:" links on Home, a prefilled login code, and `--es debug_screen <screen>` on the launch intent to jump to any screen.

JDK 17 required. Android SDK path goes in `android/local.properties` (`sdk.dir=...`).

## Status
See `.10x/status.md`.
