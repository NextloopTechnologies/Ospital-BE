# OSpital backend documentation

Keep documents here in the same pull request as the code they describe.

| Path | Contents |
|---|---|
| `migration/plan.md` | Phase 1 plan: NestJS (larisha) to Java 25 + Spring Boot 4.x |
| `migration/inventory.md` | Stage 1 inventory: 41 routes, behaviour notes, data model, decisions log (section 11) and frontend comparison (section 12) |
| `architecture/patterns.md` | Dependency injection instead of singletons, ports and adapters ("plugins") for AWS and other services, how to add a new external service |
| `architecture/docker-and-hosting.md` | Docker Desktop vs Docker Engine, Phase 1 hosting on EC2, image and deploy layout |
| `architecture/module-walkthrough.md` | Step-by-step flow of a request through the leads module and the platform code, using the folder layout |
| `modules/_template.md` | Checklist for adding a module |
| `release.md` | Release stages: the manual process today and the AWS pipeline it maps to |
| `standards.md` | Coding, testing, review and build rules for the Java service |
| `api/README.md` | OpenAPI as source of truth, generated Postman collection, how to import and regenerate |
| `api-conventions.md` | Error body, list/paging rules, date format and headers the Java service must keep |
| `configuration.md` | How environment variables and `.env` work in Java, mapping from the NestJS variables, list of keys |
| `modules/`| One page per module: identity, hospitals, claims, files, comms and audit |
| `migration/data-import.md` | How the PoC data moves into the Java schemas: Neon dump steps, running the tool, table mapping, money rules |
| `migration/schema-and-sample-data.md` | Table ownership, relationships and sample rows of the Java schema |
| `migration/schema-changes.md` | How a schema change becomes a Flyway migration and who may run migrate on a shared database |
| `adr/` | New decision records: ADR-014 (Java 25 and Spring Boot 4, spike results), ADR-015 (parity scope), ADR-016 (Docker runtime, proposed), ADR-017 (data ownership between modules), ADR-018 (package layout and shared kernel), ADR-019 (IaC deferred, accepted), ADR-020 (CI/CD: Actions for pull requests, CodePipeline/CodeBuild/CodeDeploy for releases; accepted), ADR-021 (database hosting: RDS accepted, sizes proposed), ADR-022 (schema design and data migration), ADR-023 (file storage providers as plug-ins) |

The architect documents (ADR-001 to 013, architecture guide, migration guide) and the requirement documents live in the project's shared drive folder, not in this repo. Where one of them conflicts with an ADR in `adr/`, the ADR in `adr/` wins.

The Java project is in `../backend/` (see its README). The root `README.md` still describes the NestJS PoC and will be replaced when the Java project skeleton is added.

Also here: `../test/golden/` (recorder, recordings) and `../contracts/openapi.yaml` (linted, generated from recordings).

Planned, not yet written: `modules/`, `runbooks/`, `onboarding.md`, `migration/inventory.xlsx`.
