# Overtime server

Ktor (Netty) + Exposed. Implements `../docs/api/contract.md`. JDK 17.

## Run

```sh
export JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-17.jdk/Contents/Home
OVERTIME_DEV=true ./gradlew run      # H2 file DB in ./data, seeds fake players
./gradlew test                       # in-memory H2
```

Docker (needs a daemon): `OVERTIME_JWT_SECRET=$(openssl rand -hex 32) docker compose up --build`

## Env

| Var | Default | Notes |
|---|---|---|
| `OVERTIME_DEV` | `false` | `true`: returns/logs `devCode`, seeds fake players, allows the built-in JWT secret |
| `OVERTIME_JWT_SECRET` | dev default (dev only) | required (>= 32 chars) when not dev |
| `OVERTIME_PORT` | `8080` | binds 0.0.0.0 |
| `OVERTIME_DB_URL` | H2 file `./data/overtime` | set to `jdbc:postgresql://host:5432/db` for Postgres |
| `OVERTIME_DB_USER` / `OVERTIME_DB_PASSWORD` | unset | for `OVERTIME_DB_URL` |
| `OVERTIME_POOL_SEED` | `5000` | starting minutes of each per-app pool (balance = seed + that app's ledger sum) |
| `OVERTIME_PUBLIC_URL` | `http://localhost:8080` | base of `/v1/invite` links |
| `OVERTIME_BEHIND_PROXY` | `false` | `true` behind a reverse proxy so rate limiting uses `X-Forwarded-For` (only set it when a proxy you control sets that header) |

Schema is created on startup (no migrations). Email delivery is not implemented: outside dev the code is stored but never sent.

## Smoke

```sh
B=localhost:8080; JSON='Content-Type: application/json'
CODE=$(curl -s -H "$JSON" -d '{"email":"me@example.com"}' $B/v1/auth/start | sed 's/.*"devCode":"\([0-9]*\)".*/\1/')
TOKEN=$(curl -s -H "$JSON" -d "{\"email\":\"me@example.com\",\"code\":\"$CODE\",\"displayName\":\"Me\",\"tzOffsetMinutes\":330}" $B/v1/auth/verify | sed 's/.*"token":"\([^"]*\)".*/\1/')
AUTH="Authorization: Bearer $TOKEN"
curl -s -H "$AUTH" $B/v1/me
curl -s -H "$AUTH" -H "$JSON" -d '{"appId":"com.example","remainingMinutes":30,"stakeMinutes":5}' $B/v1/hands
ID=$(curl -s -H "$AUTH" $B/v1/hands/open | sed 's/.*"id":"\([^"]*\)".*/\1/')
curl -s -X POST -H "$AUTH" $B/v1/hands/$ID/hit     # optional
curl -s -X POST -H "$AUTH" $B/v1/hands/$ID/stand
curl -s -H "$AUTH" $B/v1/pool
```
