# ADR-001: Monorepo, Kotlin on both ends
**Status:** Accepted · **Date:** 2026-10-22 · **Feature:** overtime-v1 · **Author:** 10x-Team (Architect + Staff Engineer)

## Context
Android (Compose) first, iOS (Swift) later, one backend. One person/team, needs speed and a contract the iOS app can reuse.

## Decision
Monorepo: `android/`, `server/`, `docs/api/contract.md`, `design/`. Android and server are separate Gradle builds. Server: Kotlin + Ktor + Exposed, H2 (PostgreSQL mode) in dev/test, PostgreSQL in prod. API contract is markdown, JSON over HTTPS plus one WebSocket. No shared Kotlin module.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Node/TS Fastify | Fast to write, huge ecosystem | Second language, no code reuse with Android | Gains nothing here; Kotlin is already required |
| Go | Tiny binary, great concurrency | Third skill set, more boilerplate for JSON/DB | Throughput isn't the constraint |
| Kotlin Multiplatform shared module | Share models | iOS will be Swift, KMP adds build weight now | Contract doc covers it; revisit if models drift |
| Supabase/Firebase | No server to run | Blackjack must be server-authoritative; pool ledger needs transactions | Logic would sit in edge functions anyway |

## Consequences
+ One language for app and server, typed JSON models, one toolchain.
- Two Gradle builds to keep in sync (versions, wrapper).
- Contract drift risk between three clients; mitigated by a single `contract.md` and server tests against it.

## Risks
JVM memory footprint on small hosts (mitigate: Netty + small heap, fine for this load).

## Dependencies
Constrains ADR-002 (server owns game state).
