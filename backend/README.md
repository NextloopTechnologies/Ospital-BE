# OSpital API (Java)

Java 25, Spring Boot 4.2, Spring Modulith 2.2, PostgreSQL, Flyway. Phase 1 is a parity migration of the NestJS PoC; see `../docs/migration/plan.md`.

## Run
Prerequisites: JDK 25 and Docker (Docker Desktop on Windows). No AWS account is needed.

**First time** (PowerShell, from `backend/`):
```powershell
copy .env.sample .env
```

**Every day:**

| Step | Command (from `backend/`) |
|---|---|
| 1. Start the service | `./gradlew bootRun` (starts the Postgres container first if it is not running; stop the service with Ctrl+C) |
| 2. Start only the database | `docker compose up -d` (optional) |
| 3. Check | open http://localhost:8000/api-docs or `curl http://localhost:8000/actuator/health` |
| Stop the database | `docker compose down` (keeps data) or `docker compose down -v` (wipes data) |
| Database logs / state | `docker compose logs postgres`, `docker compose ps` |

Other commands:
```
./gradlew build          # compile, Spotless check, all tests (Testcontainers starts its own Postgres)
./gradlew test           # tests only
./gradlew spotlessApply  # format the code
./gradlew bootJar        # runnable jar in build/libs/, start with: java -jar build/libs/ospital-api-0.1.0-SNAPSHOT.jar
./gradlew jibDockerBuild # image ospital-api:<version> in the local Docker
```
IDE: run `com.nextloop.ospital.OspitalApplication` with the working directory set to `backend/` so that `.env` is found.

`./gradlew bootRun -PskipDb` skips the database step (own Postgres, or no Docker).

Startup fails with "Connection to localhost:5432 refused"? The database is not running: check `docker compose ps`, or just run `./gradlew bootRun` again.

Port 5432 busy (for example another Postgres)? See `../docs/testing/stage2-manual-checks.md`.
If `docker compose up -d` reports healthy but the app cannot connect, run `docker compose down` and `docker compose up -d` again.

Configuration comes from environment variables or the `.env` file in this folder (see `../docs/configuration.md`). The repository-root `.env` is for the NestJS PoC and is not used.

## Try the API (Swagger or Postman)
1. Start the database and the service as in "Run" above (`LEADS_API_KEY` comes from `.env`).
2. Swagger UI: http://localhost:8000/api-docs (same path as the PoC). OpenAPI JSON: http://localhost:8000/openapi.json (import this URL into Postman). Postman collection: `../contracts/postman/` (guide: `../docs/api/README.md`). Step-by-step checks: `../docs/testing/stage2-manual-checks.md`.
3. Works now without login: `GET /v1/system/info`, `GET /actuator/health`, `POST /v1/leads` (header `x-leads-key`). `GET /v1/leads` and `PATCH /v1/leads/{id}` need a JWT with `LEAD_LIST` / `LEAD_UPDATE`; login arrives with the identity module.
4. Swagger and the API docs are switched off with `SPRING_PROFILES_ACTIVE=prod`.

## Layout
How a request flows through the files: `../docs/architecture/module-walkthrough.md`. New module checklist: `../docs/modules/_template.md`.

`src/main/java/com/nextloop/ospital/<module>/` holds one module per package. Public types sit in the module package; everything else is under `internal/{web,service,persistence,<capability>}`. Cross-module data rules: `../docs/adr/ADR-017-module-data-ownership.md`. Boundaries are checked by `ModularityTests` and `ArchitectureTests`.

Current modules: `platform` (security chain, PoC error body, request id, Jackson settings, paging helper, system info endpoint) and `leads` (the reference module to copy: controller, request and response records, service, repository, port and adapter for the shared key, event, Flyway migration, integration test). Conventions: `../docs/api-conventions.md`.

## Notes
- Spotless uses google-java-format 1.32.0; newer versions fail on JDK 25 (ADR-014 section 9). `gradle.properties` carries the `--add-exports` flags it needs.
- The container needs `--enable-native-access=ALL-UNNAMED` for the WebP encoder; Jib sets it.
