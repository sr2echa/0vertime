# DevOps: overtime-v1
`server/Dockerfile` (multi-stage, JRE 17) and `server/docker-compose.yml` (server + postgres:16) exist but were never built: the Docker daemon was down. Android: `./gradlew :app:assembleDebug`. No CI yet. Next: GitHub Actions running both test suites, a signed release build, Postgres integration run, a deployed staging URL for the app's `-PapiBase`.
