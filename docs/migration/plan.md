# Phase 1 migration plan: NestJS (larisha) to Java 25 + Spring Boot 4.x

Status: **Decisions locked** (see `docs/adr/ADR-014` and `ADR-015`). Scope is a **pure parity migration**. Anything beyond what larisha does today goes on the "Phase 1 extras" list and starts only after cut-over.

Sources: the architect documents (ADRs, architecture guide, migration guide) and requirement documents kept in the project's shared drive folder (not copied into this repo), and the larisha code on `master`.

## 1. What the code contains

- 42 routes, about 4.4k lines of service and controller code, 10 Prisma models, 17 migrations, no cron jobs. This is under the migration guide's 60-route re-estimate threshold.
- Modules: `auth`, `users`, `patients`, `insurance-requests` (served at `/claims`) with `enhancements`, `queries`, `comments`; `file`, `documents`; `notifications`, `dashboard`; `leads` (not in the architect docs' module list).
- Roles: `SUPER_ADMIN`, `ADMIN`, `HOSPITAL_MANAGER`, `HOSPITAL`, enforced by a roles guard and a permissions guard.
- Global `/v1` prefix, a `PrismaExceptionFilter` that defines the error body, Swagger at `/api-docs`, strict CORS from `ALLOWED_ORIGINS`.
- Uploads: multer, sharp compression, S3 (presigned download, bulk upload and delete).
- Leads endpoint guarded by the `x-leads-key` header.
- Stage 1 inventory with 41 routes, side-effect map and 19 review questions: `docs/migration/inventory.md`.
- Largest and riskiest file: `src/insurance-requests/insurance-requests.service.ts` (565 lines).

## 2. Locked decisions

| # | Decision |
|---|---|
| 1 | Java 25 (LTS) with Spring Boot 4.2.x and Spring Modulith 2.2.x. Version checks are in ADR-014; the compile-and-run spike is still to do. Recorded in ADR-014 as an amendment to ADR-001. |
| 2 | API prefix stays `/v1/...` for Phase 1. Modules own a package and an OpenAPI tag, not a URL prefix. |
| 3 | Keep the 9 claim statuses. The 12-status state machine is a Phase 1 extra. |
| 4 | Money: `numeric(14,2)` in the database, serialized as a string in the API so the contract does not change. A conversion script reports values that do not parse. |
| 5 | Hospital: create a `hospitals` table and `hospital_id` columns in V2. Existing ids are kept so the API is unchanged. |
| 6 | Scope: parity only. Extras (MFA, break-glass, 12 statuses, new fields) are listed separately. |

## 3. Target module mapping

```
src/main/java/com/nextloop/ospital/
  platform/      errors, request-id, tenancy, security, audit writer, outbox, jackson, pagination, S3 client
  identity/      auth, users, roles and permissions
  hospitals/     hospital master, hospital switch
  claims/        insurance-requests, enhancements, queries, patients, dashboard (read-only)
  documents/     file, documents, S3, compression, virus-scan hook
  notifications/ notifications and comments feed
  audit/         ActivityLog
  leads/         website enquiries, admin notifications
```

Each module has `api/` (public) and `internal/`, its own Postgres schema, and no foreign keys across modules. Documents currently point at claims, enhancements and queries; that becomes `owner_type` + `owner_id`.

## 4. Timeline (about 20 BE working days, 30 Nov 2026 to about 12 Jan 2027)

| Stage | Days | Work | Done when |
|---|---|---|---|
| 1. Inventory and contract | 1-3 | Route and model inventory (Keep/Drop/Change plus behaviour notes). Export Swagger to `contracts/openapi.yaml` v1.0.0, lint with Spectral. Prism mock for the frontend. Golden traffic (HAR or recorded requests) against a database built from the schema and the PoC seed (no data copy). Java 25 / Boot 4 spike. | Frontend runs on the mock. |
| 2. Foundations | 3-7 | Walking skeleton (section 5), CI, platform pieces, Terraform for dev, staging, prod. | Empty service deploys to all three environments from one commit. |
| 3. Schema and seed | 5-9 | Final-shape Flyway migrations for all modules (V3 hospitals and identity, V4 claims, V5 comms and audit; ADR-022 replaces the baseline plus cleanup idea), local-profile seeder from the PoC seed, storage placeholders, and a one-way import tool for the PoC data (run after setup, first on a staging dump). | Empty database becomes a working environment from migrations and seed alone; the import tool passes on sample data. |
| 4. Port modules | 8-17 | Order: platform + identity, hospitals, leads (pilot), documents, claims, notifications + audit. Per module: unit tests, Testcontainers (Postgres, LocalStack S3), golden replay before moving on. | Every kept route passes contract tests and replay. |
| 5. Parity proof | 15-18 | Schemathesis, golden replay old vs new, Playwright journeys, k6 at 60 users with p95 under 2 s, OWASP ZAP, dependency scan. | Go/no-go checklist green. |
| 6. Go-live | 19-20 | No data to move, so no maintenance window or delta is needed. Deploy to production, create the first SUPER_ADMIN from the seed, point the frontend's API base URL at the new backend, smoke test, watch dashboards. Keep the old backend available for a short period only if it is deployed anywhere. | Frontend runs on the Java backend in production. |

Port notes:
- bcrypt hashes written by Node must verify with `BCryptPasswordEncoder`; test with the seed users by day 7 (it matters for the test dataset, not for a data move).
- Check how `User.tokens String[]` is used in `auth.service.ts` before deciding to keep it or move to a server-side refresh table.
- Map `PrismaExceptionFilter` behaviour to a `@RestControllerAdvice`; document each rule it applies.
- Replace `sharp` with `ImageIO` or Thumbnailator and compare output.
- Use AI to translate service code, but write tests from the inventory's behaviour notes, not from the new code.
- Spend the most inventory time on `insurance-requests.service.ts`.

### Stage 2 progress (3 Dec 2026)
- Done: walking skeleton in `backend/` (Gradle Kotlin DSL, version catalog, Boot 4.2.0, Modulith 2.2.0, Flyway, JPA, Security, springdoc, MapStruct, Spotless, Jib). One endpoint `GET /v1/system/info` and `/actuator/health`. `./gradlew build` passes with Modulith verify, ArchUnit and Testcontainers tests. Jib image builds. Results are in ADR-014 section 9.
- Location: the Java project is in `backend/` while the NestJS PoC stays in the repository root. When the PoC is retired, move `backend/` up one level in its own PR.
- Data rules between modules: ADR-017.
- Done (3 Dec, second pass): PoC error body (`ApiExceptionHandler`, 401 and 403 handlers), request-id filter, Jackson settings (UTC three-digit timestamps, unknown properties rejected), paging helper with the PoC's skip/take rules, and the `leads` reference module (create with shared key, list with filters and paging, status update, `LeadReceived` event, Flyway V2). 14 tests pass. Rules are in `docs/api-conventions.md`. CI workflow `.github/workflows/backend-ci.yml` (build and tests on Java 25, Spectral).
- Done (3 Dec, third pass): leads golden replay (13 recorded calls, no differences), packages split into web/service/persistence/intake (ADR-018), platform split into sub-packages as an OPEN shared kernel, module walkthrough (`docs/architecture/module-walkthrough.md`), module checklist, `backend/compose.yaml` for local Postgres. The packaged jar starts and answers health and system info with no AWS settings.
- IaC and AWS: no AWS account or deployment exists yet, so Terraform, ECR push and the "deploys to three environments" goal move to the stage in which AWS exists (ADR-019, proposed). Nothing in the code or CI needs AWS.
- Done (4 Dec, closing pass): ADR-019 accepted (no IaC until AWS exists); ADR-020 (proposed: GitHub Actions for pull requests, CodePipeline + CodeBuild + CodeDeploy for releases, as in the migration guide); `docs/standards.md`; pre-commit hook now runs the NestJS tests only when NestJS code changes and runs the Spotless check when `backend/` changes.
- **Stage 2 status: complete for everything that does not need AWS.** The service builds, passes 16 tests, runs from the jar and as a Jib image, and CI is defined. Moved to the stage in which AWS exists: ECR push, CodeDeploy release workflow, Terraform, deployment to dev/staging/prod (ADR-019, ADR-020). Husky itself stays until the NestJS code is retired.

## 5. Boilerplate, standards, documentation, scalability

**Boilerplate.** Gradle Kotlin DSL with a version catalog; Spring Boot Web, Validation, Actuator, Security, Data JPA, Flyway, MapStruct, springdoc, Modulith, Testcontainers, ArchUnit. One health endpoint deploying through CI first. `leads` is the reference module (controller, DTOs, service, repository, guard, event, migration, integration test). New modules copy it plus a checklist in `docs/modules/_template.md`.

**Coding standards.** From the architecture guide, copied to `docs/standards.md` and enforced in CI: Spotless (Google Java Format), Checkstyle, Modulith and ArchUnit boundary tests, OpenAPI drift check, coverage floor, OWASP Dependency-Check, a pre-commit Spotless hook replacing Husky and `scripts/guard`. PRs under about 400 lines.

**Documentation.** Markdown in `docs/`, updated in the same PR as the code: ADR log, route inventory, `api-conventions.md`, data migration record, parity report, cut-over runbook, then architecture overview, module guides, data dictionary (ER diagram generated in CI), integration specs, environments, release process, runbooks, compliance mapping, test strategy, onboarding. The OpenAPI spec and ER diagram are generated in CI so they cannot drift.

**Scalability.** Build only the cheap rules now: schema per module, no cross-module joins or foreign keys, `hospital_id` on every row, events through an outbox table, `Idempotency-Key` on create endpoints, stateless instances. Phase 1 builds WAF plus Bucket4j login limits, Caffeine cache, observability, outbox, file virus scan. Redis, SQS, read replica and search wait for the phases named in the architecture guide. Extracting a module is a 1-2 week job and needs a named trigger and an ADR.

## 6. Risks

- One backend developer: fixed scope and the 60-route re-estimate rule.
- Hidden behaviour in the claims service: write behaviour notes first.
- Shape mismatch (money strings, nulls, date formats): golden replay against the old backend on identical seed data.
- WebP encoding: Java has no built-in WebP writer. Spike a `cwebp` binary or a native-backed library, as with Ghostscript for PDFs (see `docs/architecture/patterns.md`, `ImageCompressor`).
- Schedule slip: go-live is already about 12 Jan 2027 per ADR-001.

## 7. Open items

- Java package root is `com.nextloop.ospital` (confirmed 30 Nov 2026).
- Confirm the product name used in artefacts (larisha, Lavisha, Ospital).
- JDK 25 (Temurin 25.0.5) and Gradle 9.9.3 are installed on the dev machine (2 Dec 2026). Run the compile-and-run spike for the library stack in ADR-014 next.
- Docker on developer machines and servers: see `docs/architecture/docker-and-hosting.md` and ADR-016 (proposed).
- Decisions on the 19 review questions: `docs/migration/inventory.md` section 11. Q2, Q8, Q9, Q10 and Q18 settled on 2 Dec 2026.

### Stage 3 progress (7 Dec 2026)
- Done: V3 to V5 migrations (hospitals, identity, claims, comms, audit), `SchemaAndSeedTests`, local-profile `DevDataSeeder` (HMS_SEED_*), `StorageProperties` placeholders (provider NONE), `tools/data-import` with money rules and a sample data set (dry-run and real run checked on a throw-away Postgres), `scripts/guard/migration-check.mjs` and CI job, ADR-022, `migration/data-import.md`, `migration/schema-changes.md`.
- Waiting for: the live staging dump (or the sample steps in `data-import.md`) to rehearse the import on real data; the GitHub Environment branch restrictions (repository setting, see `schema-changes.md` section 3).

### Stage 4 progress
- identity (started 11 Dec 2026): login, register, users routes, JWT with a 1-day expiry, role-permission table, hospitals API (`HospitalApi`) for hospital data, bearer-token filter and Swagger Authorize button. Details in `docs/modules/identity.md`. Next: hospitals (patients), claims with the comms write side, enhancements and queries, comms routes, dashboard.
- hospitals (13 Dec 2026): patient routes (create, dropdown, list, get, update, delete), `PatientClaimSummaries` port for the claims module, golden replay of recordings 070 to 091, 220 and 221. Details in `docs/modules/hospitals.md`. Order from here (decided 13 Dec): claims (with enhancements, queries, dashboard and the upload, download and delete routes), then comms. Claims publish events for the comments and notifications they cause; comms handles them when it is built.
- storage and files (14 Dec 2026): `FileStorage` port with `none`, `local` and `s3` providers chosen by name (ADR-023), upload and bulk upload routes, file clean-up on user and patient delete. S3 tested against S3Mock; the real bucket `ospital-mock` is to be tried from Swagger. Download link and bulk delete come with claims. See `docs/modules/files.md`.
- claims PR A (15 Dec 2026): claims core built (create, list, detail, assign, edit, delete), reference sequence, events for comms and audit, `PatientApi` and `UserDirectory`, V9 and V10. 100 tests pass. Next: file routes (download link, bulk delete), then enhancements and queries, then dashboard. See `docs/modules/claims.md`.
- claims PRs B, C and D (16 Dec 2026): file download link and bulk delete, enhancements and queries, dashboard. 117 tests pass. All inventory routes except the comment and notification routes are built; next is comms (its write side listens to the claim events). See `docs/modules/claims.md`.
- comms and audit (17 Dec 2026): comments, notifications, the claim news listeners, lead notifications and the activity log. All inventory routes are now built. Remaining before cut-over: the S3 trial with real keys, contract and Postman refresh, the data import rehearsal, deployment (needs AWS). See `docs/modules/comms.md`.
