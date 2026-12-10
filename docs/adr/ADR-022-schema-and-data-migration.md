# ADR-022: Schema design and data migration (Stage 3)

Status: accepted (7 Dec 2026)

## Problem
The Java service needs a schema for all modules now, and the PoC's data (staging first, later production) must move into it once the service is ready. The plan in `migration/plan.md` proposed a Prisma-shaped baseline followed by an in-place cleanup migration.

## Decision
1. **One Flyway file per module group, final shape from the start.** `V3__hospitals_identity.sql`, `V4__claims.sql`, `V5__comms_audit.sql` (plus `V1` platform and `V2` leads). Each module owns its schema (ADR-017). The tables are snake_case, `timestamptz`, `numeric(14,2)` money, enums as `varchar` with check constraints, ids as `uuid`.
2. **No Prisma-shaped baseline and no in-place cleanup.** An empty database gains nothing from a two-step path, and the conversion work has to happen on data anyway. The conversion lives in the import tool, where it can be run, reported and repeated on a copy. Prisma's 17 migrations are not carried over; the mapping is in `migration/data-import.md`.
3. **Hospitals.** Each `HOSPITAL` user becomes a `hospitals.hospital` row with the same id; the login stays in `identity.app_user`. Managers point to it with `hospital_id`. `claims.claim.hospital_id` is filled from the patient's hospital. V7 ties the two rows together: the hospital login points at its own hospital (`hospital_id` = its id, enforced by a check constraint), so the existing cascade foreign key deletes the login when the hospital is deleted, and a second foreign key (`hospital.id` to `app_user.id`, cascade) deletes the hospital when its login is deleted. No trigger. The API must still show `hospitalId` as null for a hospital login, as the PoC does.
4. **Passwords.** The PoC bcrypt hashes are copied to `password_hash` unchanged, so users keep their passwords. `User.tokens[]` is not carried over.
5. **Data import is a separate, one-way tool** (`tools/data-import/`), run after the setup is complete, first on a copy of the staging dump. Source is read-only, everything is written in one transaction, row counts are verified, and every conversion is reported.
6. **Money is fixed during import** (commas, `₹`, `Rs`, `/-` removed; more than two decimals rounded; text that is not a number becomes null). Every change is listed in the report so nothing is silent. Other clean-ups (lower-cased emails, dangling links) are reported the same way.
7. **Cross-schema foreign keys** are allowed in Phase 1 (ADR-017) and dropped when a module is extracted. The activity log has none, so it outlives what it describes.

## Disadvantages
- Two cleanups that were folded into one step now depend on the import tool being right; its dry-run and count check are the safety net.
- Lead text longer than the new column limits is cut, with the full original kept in the import report.
- Money cells that are not numbers lose their text. The report lists each one so it can be fixed by hand if needed.
- Foreign keys across schemas couple modules at the database level until extraction.

## At 10x data
The import runs row by row inside one transaction, fine for tens of thousands of rows. Beyond that it would switch to `COPY` in batches; the rules and the report stay the same.
