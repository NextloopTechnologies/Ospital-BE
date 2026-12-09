# How schema changes reach Flyway (and who may run migrate)

## 1. Rules
- The database is changed only by Flyway migrations in `backend/src/main/resources/db/migration/`, named `V<n>__<words>.sql`. Versions follow each other without gaps.
- A migration that is merged to the base branch is never edited, renamed or deleted. To change a table again, add the next `V<n>`.
- Each module's tables live in its own schema and its own migration file(s) (ADR-017). A migration only touches the schema of the module it belongs to, except for foreign keys to another module's id (Phase 1 only).
- Migrations are plain SQL and must be repeatable on an empty database (CI starts from empty on every run).
- Prefer additive steps: add a nullable column, deploy, backfill, then make it `not null` in a later migration. Dropping a column needs the old code to be gone first.
- Money is `numeric(14,2)`, timestamps `timestamptz`, ids `uuid`, enums `varchar` with a check constraint, tenant data carries `hospital_id`.

## 2. Making a schema change
1. Create a branch `feat/...` or `fix/...` and write `V<next>__<what>.sql`.
2. Run `./gradlew test`. Testcontainers builds an empty Postgres, Flyway applies every migration, and the schema tests and entity validation (`ddl-auto: validate`) fail if code and SQL disagree.
3. Run locally with `./gradlew bootRun`: Flyway migrates your own local Docker database only.
4. Open a pull request. CI runs the same tests and `scripts/guard/migration-check.mjs` (name, no gaps, existing files untouched).
5. After review the branch is merged to `staging`. Only then does a shared database change.

## 3. Who can run migrate on a shared database
Feature and fix branches cannot. Three layers enforce it:
1. **No credentials.** The pull-request workflow has no secrets for any shared database. It only uses throw-away Testcontainers databases.
2. **Environment protection.** The deploy credentials and database URLs of the shared environments are stored in GitHub *Environments* (`staging`, `production`) with **deployment branches limited to `staging` (staging) and `master` (production)**. A job from any other branch cannot read them. Production also needs the Product Lead's approval (ADR-020). This is a repository setting; it must be configured before the first shared deployment.
3. **Migrations run by the application on start-up, only where allowed.** Flyway runs when the service starts with `SPRING_FLYWAY_ENABLED=true` (the default). Shared environments get their database URL only from the release pipeline, so a migration reaches a shared database only through a release from `staging` or `master`. For a database that must never auto-migrate, set `SPRING_FLYWAY_ENABLED=false`.

Rule of thumb: a developer can migrate their laptop database; a release from `staging` migrates the staging database; a release from `master` migrates production after approval.

## 4. Moving schema changes from the NestJS PoC (until cut-over)
The PoC still uses Prisma. If its schema changes before cut-over (a new file in `prisma/migrations/`), the same pull request or a follow-up must:
1. add the matching Java migration (`V<next>`), translated to the final shape (snake_case, `timestamptz`, `numeric` for money);
2. update `tools/data-import/import.mjs` and the table in `docs/migration/data-import.md` for the new column;
3. re-run the import dry-run on the sample data.
After cut-over the PoC schema is frozen and Prisma is retired.

## 5. Rolling back
Flyway Community has no automatic undo. A bad migration is fixed forward with a new `V<n>`. Before a production release a snapshot is taken (ADR-021); restoring it is the rollback for a destructive mistake.

## 6. Settings that must exist (and ones that do not)
Needed before the first shared database is migrated from a pipeline:
| Setting | Where | Why |
|---|---|---|
| Environments `staging` and `production` | GitHub repo, Settings, Environments | Holds the database URL and deploy credentials as environment secrets, not repository secrets |
| Deployment branches: `staging` only for `staging`, `master` only for `production` | same screen, "Deployment branches and tags" | A job from `feat/*` or `fix/*` cannot read those secrets, so it cannot reach a shared database |
| Required reviewer on `production` | same screen | Product Lead approves a production release (ADR-020) |
| Branch protection on `staging` and `master` | Settings, Branches | Pull request and the CI checks (`Backend CI`, `migrations`) must pass before merge, so a migration is reviewed and checked first |
| Secrets stored as environment secrets, never repository secrets | Settings, Secrets | Repository secrets are readable by any workflow on any branch |
Not needed now: Flyway-specific settings (it is configured in the application), a separate database user per branch, or approvals on `staging`. When AWS is connected the same environments hold the AWS role (OIDC) instead of long-lived keys.
