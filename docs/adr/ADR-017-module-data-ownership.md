# ADR-017: Data ownership between modules

| Field | Value |
|---|---|
| Status | Accepted |
| Date | 3 Dec 2026 |
| Related | ADR-002 (modular monolith), ADR-003, ADR-005, ADR-015; `docs/architecture/patterns.md` |

## 1. What problem were we solving?
The NestJS code joins every table from any service. Claims reads patients and hospital users directly, so no module can be extracted or changed without reading all the others. Phase 1 needs modules that can be extracted later (ADR-002) without a rewrite of their data access.

## 2. Decision
1. **Each module owns its tables** in its own Postgres schema (`claims.*`, `patients.*`, `identity.*`, ...). Only that module's repositories read or write them.
2. **References across modules are plain ids.** Entities hold `UUID patientId`, never a JPA relation to another module's entity. Real database foreign keys between schemas are allowed in Phase 1 for integrity and are dropped at extraction. No joins across schemas in application queries.
3. **Reads go through a small public interface** in the owner's `api` package (for example `PatientLookup.findSummaries(ids)`, `existsInHospital(patientId, hospitalId)`). List screens fetch their own rows, then make one batch call per other module. Writes across modules use events (outbox) or the interface, inside the same request transaction in Phase 1.
4. **Filtering or sorting by another module's field** asks the owner for matching ids first (`claims.patient_id IN (...)`). Only if that is measured to be slow, keep a copy of the field in the reading module, updated by events.
5. **Reporting** (dashboard) is a separate read-only module that may query across schemas.
6. **Enforcement:** Spring Modulith `verify()` and ArchUnit tests fail the build on cross-module entity or repository use.

## 3. Options considered
- A. One shared model with JPA relations everywhere (the NestJS shape). Rejected: no extractable modules.
- B. Plain ids plus public lookup interfaces (chosen).
- C. Separate databases per module from day one. Rejected: transactions and operations cost far outweigh the benefit before an extraction trigger exists.

## 4. Disadvantages
- A list page makes two or three simple queries instead of one join.
- Filters on another module's fields need an extra step.
- Developers must follow the rule; the architecture tests are the safety net.

## 5. What happens at 10x?
A module whose load justifies it is extracted: its interface implementation becomes an HTTP or message client, the cross-schema foreign key is dropped, and its schema moves to its own database. Callers do not change.
