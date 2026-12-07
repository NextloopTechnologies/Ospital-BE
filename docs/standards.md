# Coding and delivery standards (Java service)

Checked by the build where marked [CI]. A rule that is not checked is a review item.

## Code
- Java 25, `java.time` only, no `Date` or `Calendar`. [review]
- Format: google-java-format 1.32.0 through Spotless; run `./gradlew spotlessApply`. [CI: `spotlessCheck`]
- Constructor injection only; no field injection, no hand-written singletons. [CI: ArchUnit]
- Module layout and dependency direction as in ADR-017 and ADR-018: `web` to `service` to `persistence`; no module imports another module's `internal`. [CI: Modulith `verify()`, ArchUnit]
- Vendor SDKs (AWS and similar) only inside adapters behind a port (`docs/architecture/patterns.md`). [CI: ArchUnit]
- Configuration through typed `@ConfigurationProperties` records, never `System.getenv` in business code (`docs/configuration.md`).
- Controllers contain no business logic; services contain no HTTP types; services take their own input records.
- Errors: throw `ApiException` or `RecordNotFoundException`; never return raw exception text. Bodies follow `docs/api-conventions.md`.
- Validation messages copy the PoC wording so error bodies stay identical.
- Money is `BigDecimal` and a string in the API; timestamps are `Instant`, `timestamptz` in the database.
- No hard deletes of clinical or financial rows from new code (D10 is the PoC exception being replicated).
- Database changes only through Flyway files `V<n>__<name>.sql`, never edited after merge; one schema per module; `hospital_id` on tenant data.

## Tests
- Each route has an integration test on Testcontainers Postgres. [CI]
- Each ported module has a golden replay test against the recorded PoC traffic with zero differences, or a listed and signed-off difference. [CI]
- Unit tests for rules with branches (paging, status changes, calculations). Write tests from `docs/migration/inventory.md`, not from the new code.
- Test names say the behaviour. No test depends on another test's data.

## Negative-case checklist (every route, every module)
Tests so far prove the happy path; these prove what a client can get wrong. `backend/src/test/java/com/nextloop/ospital/NegativeCaseTests` shows each one.
- Guarded routes (shared key, login, permission): a missing or wrong credential gives 401 or 403 even when the body is invalid. Check credentials before validation (filter or interceptor).
- Lists: paging stays stable across pages (`PageQuery` adds `id` as the last sort key).
- Wrong HTTP method on a real path: 405, never 500.
- Wrong content type or malformed JSON: 415 or 400, never 500.
- Missing, extra, or wrongly typed field (a number where text is expected): 400 with the PoC wording.
- Special characters in search and filters (`%`, `_`, `\`, quotes): matched as plain text.
- Unknown route without login: 404; known route without login: 401.
- Data of another hospital (once tenancy lands): not visible.
- A create or update runs the expected number of statements (Hibernate statistics): no SELECT before INSERT.
- A public or read endpoint changes nothing in the database.
- Client mistakes must not appear as errors in the log.

## Pull requests
- Under about 400 lines of changes; one module or one concern.
- Same pull request updates the docs it touches (`docs/` rule) and the inventory status of the routes it ports.
- Required checks: Backend CI build, Spectral contract lint. At least one review.
- Commit titles: `type(scope): summary` (`feat`, `fix`, `docs`, `test`, `chore`, `ci`).
- Decisions that are hard to reverse get an ADR (what problem, options, why, disadvantages, what at 10x).

## Security
- No secrets in the repository; `.env` is git-ignored. Test credentials only in `.env.sample` blocks marked local test.
- New dependencies: check licence and the Boot BOM first; record version choices in ADR-014's table.
- Dependency and image scanning are added with the first deployment pipeline (Stage 5: OWASP Dependency-Check, ZAP).
- Binary and script files are blocked by `scripts/guard`. The only exceptions are listed in `scripts/guard/guard.config.json` under `allowedBinaries`, by exact path and SHA-256: the Gradle wrapper (`backend/gradle/wrapper/gradle-wrapper.jar`, `backend/gradlew.bat`). A changed wrapper fails the guard. Update the hash only after comparing the jar with the checksum Gradle publishes at services.gradle.org (`gradle-<version>-wrapper.jar.sha256`). The Gradle download itself is pinned with `distributionSha256Sum` in `gradle-wrapper.properties`.
