# DBA: overtime-v1
Schema created on startup by Exposed (no migrations yet). Tables: users, auth codes, hands, pool ledger (append-only; balance = seed + sum), day stats (unique per user+day), follows. Only H2 in PostgreSQL mode exercised; Postgres untested. Before production: add Flyway/Liquibase, indexes on (user_id, day) and ledger created_at, and run the suite against Postgres.
