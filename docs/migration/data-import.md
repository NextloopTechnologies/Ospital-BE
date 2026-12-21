# Data import (PoC database to the Java schemas)

Not run until the Java service is complete. Until then it is tested on the sample data and, when you share it, on a copy of the staging dump. Decisions: ADR-022.

## 1. Getting a copy of the PoC data (Neon)
Never point the tool at the live database. Work from a dump.
1. In the Neon console open the project, then **Connection details**. Choose the **staging** branch and the role that is allowed to read. Copy the connection string (it starts with `postgresql://`, uses the direct host, not the `-pooler` one, and ends with `?sslmode=require`).
2. Dump only the data and tables of the app (the `public` schema), in custom format:
```powershell
pg_dump "<neon-connection-string>" --schema=public --no-owner --no-privileges --format=custom --file=ospital-staging.dump
```
`pg_dump` comes with PostgreSQL; the version must be the same as Neon's or newer. If it is not installed, run it from the Postgres container: `docker run --rm -v ${PWD}:/out postgres:17-alpine pg_dump "<string>" --schema=public --no-owner --no-privileges --format=custom -f /out/ospital-staging.dump`.
3. Restore it into a scratch database on your laptop (this is the import's *source*):
```powershell
docker exec -i ospital-dev-pg psql -U ospital -c "create database poc_copy"
docker cp ospital-staging.dump ospital-dev-pg:/tmp/ospital-staging.dump
docker exec ospital-dev-pg pg_restore -U ospital -d poc_copy --no-owner /tmp/ospital-staging.dump
```
Use a separate container if you prefer to leave the dev database alone.
4. Do not commit the dump (it holds real data and password hashes). `*.dump` is git-ignored; keep it out of chat and tickets.

If you cannot dump staging, build a small sample instead: apply the 17 Prisma migrations to an empty database and load `tools/data-import/sample/sample-data.sql` (mixed-case emails, messy money, a hospital with a manager).

## 2. Running it
Start the Java service once so Flyway creates the target schemas (or run V1 to V5 with psql), then:
```powershell
$env:SOURCE_DATABASE_URL = "postgres://ospital:ospital@localhost:5432/poc_copy"
$env:TARGET_DATABASE_URL = "postgres://ospital:ospital@localhost:5432/ospital_import"
node tools/data-import/import.mjs --dry-run
node tools/data-import/import.mjs
```
- The target must be empty: the tool refuses if any imported table has rows (so do not run it with the local seeder profile active).
- `--dry-run` does everything, checks the counts, and rolls back.
- The source connection is read-only.
- A report is written to `tools/data-import/report-<time>.json` (git-ignored) with counts, every conversion and every skipped row. Share it for review before a real run.

## 3. What happens to each table
| PoC (Prisma) | Java | Notes |
|---|---|---|
| `User` role HOSPITAL | `hospitals.hospital` and `identity.app_user` | same id, and the login's `hospital_id` is set to that id (V7); `name` becomes the hospital `name` (shown on claims and patients) and `hospitalName` becomes `hospital_name` (V10, shown by the user routes); rate list moves to the hospital |
| `User` (all) | `identity.app_user` | email lower-cased and reported; bcrypt hash copied; `tokens[]` dropped; a manager whose hospital does not exist loses the link (reported) |
| `Patient` | `hospitals.patient` | `hospitalUserId` becomes `hospital_id` |
| `InsuranceRequest` | `claims.claim` | `hospital_id` filled from the patient; 7 money fields become `numeric(14,2)` |
| `Enhancement`, `Query`, `Document` | `claims.*` | `insuranceRequestId` becomes `claim_id` |
| `Comment`, `Notification` | `comms.*` | |
| `ActivityLog` | `audit.activity_log` | `timestamp` becomes `occurred_at` |
| `Lead` | `leads.lead` | a value longer than the new column limit is cut to the limit; the row is kept and the full original text is in the report |

Timestamps: Prisma stored UTC without a zone; the tool reads them as UTC, so values do not shift.

## 4. Money rules
`1,50,000` and `₹ 1,20,000/-` and `Rs. 750 only` are cleaned. More than two decimals are rounded. Anything that is still not a number (for example "about 2 lakh") becomes null and is listed in the report as `not a number, set to null` with the claim reference and original text, so someone can fix it by hand.

## 5. After the import
- The tool prints source and target counts per table and fails if they differ (skipped rows are counted).
- Check a few claims in Swagger or Postman once the claims routes exist.
- S3 files are not touched: only file names and URLs are stored.
- The final production run and any sync of rows that change meanwhile belong to the cut-over runbook (not written yet).

## 6. Do we need a real dump?
Not to build and test the tool: the sample set (`tools/data-import/sample/`) exercises every rule, and the dry-run plus count check runs the same way on any data. A real staging dump is only a rehearsal before cut-over, to find formats nobody thought of (odd money text, orphan links, long lead fields). All of them end up in the report, so a surprise costs a rule change, not a failed migration. Plan: finish and merge on sample data now; run one rehearsal on a staging dump before the production cut-over.
