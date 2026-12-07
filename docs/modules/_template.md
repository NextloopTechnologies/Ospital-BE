# Module checklist (copy for each new module)

Name: `<module>`   Schema: `<module>`   Owner: ______

1. Package `com.nextloop.ospital.<module>`: public events or lookup interfaces only (ADR-017).
2. `internal/web`: controller, request, query and response records. Validation messages use the PoC wording.
3. `internal/service`: business logic, `@Transactional`; no HTTP types; separate small records for inputs.
4. `internal/persistence`: entities (plain ids for other modules), repositories.
5. `internal/<capability>`: ports and adapters for outside services (AWS and similar); vendor SDK imports only in adapters.
6. Flyway migration `V<n>__<module>.sql` creating the schema, tables, check constraints and indexes. `hospital_id` on tenant data.
7. Permissions: `@PreAuthorize("hasAuthority('...')")` using the PoC permission names.
8. Tests: integration test on Testcontainers; golden replay test for the module's recordings (`GoldenReplay`); `ModularityTests` and `ArchitectureTests` stay green.
9. Docs: add the module to `docs/architecture/module-walkthrough.md` if it introduces a new pattern; update `docs/migration/inventory.md` route status.
10. Negative cases from `docs/standards.md` (wrong method, content type, mistyped field, special characters, unknown route, statement count).
11. Entities extend `platform/persistence/BaseEntity` (single INSERT on create).
12. Pull request under about 400 lines.
