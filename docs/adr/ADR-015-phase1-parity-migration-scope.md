# ADR-015: Phase 1 is a pure parity migration

| Field | Value |
|---|---|
| Status | Accepted |
| Date | 30 Nov 2026 |
| Related | ADR-001, ADR-002, ADR-005, ADR-014; `docs/migration/plan.md` |

## 1. What problem were we solving?
The larisha NestJS code already covers Phase 1 functionality. The architect docs also describe extra work (12-status machine, `/api/<module>` prefixes, MFA, break-glass). Mixing a rewrite with new behaviour makes parity impossible to prove.

## 2. Decision
Migrate first, with no behaviour change. The frozen API contract is the source of truth. Locked choices:

1. **Prefix:** keep `/v1/...`. Modules own a package and an OpenAPI tag, not a URL prefix.
2. **Statuses:** keep the 9 existing claim statuses. The 12-status state machine is a Phase 1 extra.
3. **Money:** store `numeric(14,2)`; serialize as strings in the API. A conversion script reports unparseable values.
4. **Hospital:** add a `hospitals` table and `hospital_id` columns in the V2 migration, keeping existing ids so the API is unchanged.
5. **Scope:** parity only. New features go on a "Phase 1 extras" list and start after cut-over.

## 3. Disadvantages
- Some schema and API shapes (string money, `/v1` prefix) are carried knowingly and need a later contract version to clean up.
- Extras are delayed until after about 12 Jan 2027.

## 4. What happens at 10x?
Unaffected. `hospital_id` on every row keeps the multi-tenant path of ADR-005 open.

## 5. Decisions added 2 Dec 2026
The full list with reasons is in `docs/migration/inventory.md` section 11. In short:
- Claim, enhancement and query create/update run in one database transaction per request.
- New ids stay UUID v4 in Phase 1 (this amends the UUIDv7 note in the migration guide).
- Claim references come from a database sequence, format `CLM-nnnnn`.
- The "Enhancement" activity label for query updates is replicated.
- Database errors no longer leak internal text in 500 bodies; paging quirks are replicated.
- No production data is moved; environments are built from migrations and the seed.
- AWS services stay as they are, behind adapters (`docs/architecture/patterns.md`).
