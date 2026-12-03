# OSpital backend documentation

Keep documents here in the same pull request as the code they describe.

| Path | Contents |
|---|---|
| `migration/plan.md` | Phase 1 plan: NestJS (larisha) to Java 25 + Spring Boot 4.x |
| `migration/inventory.md` | Stage 1 inventory: 41 routes, behaviour notes, data model, decisions log (section 11) and frontend comparison (section 12) |
| `architecture/patterns.md` | Dependency injection instead of singletons, ports and adapters ("plugins") for AWS and other services, how to add a new external service |
| `architecture/docker-and-hosting.md` | Docker Desktop vs Docker Engine, Phase 1 hosting on EC2, image and deploy layout |
| `configuration.md` | How environment variables and `.env` work in Java, mapping from the NestJS variables, list of keys |
| `adr/` | New decision records: ADR-014 (Java 25 and Spring Boot 4), ADR-015 (parity scope), ADR-016 (Docker runtime, proposed) |

The architect documents (ADR-001 to 013, architecture guide, migration guide) and the requirement documents live in the project's shared drive folder, not in this repo. Where one of them conflicts with an ADR in `adr/`, the ADR in `adr/` wins.

The root `README.md` still describes the NestJS PoC and will be replaced when the Java project skeleton is added.

Also here: `../test/golden/` (recorder, recordings) and `../contracts/openapi.yaml` (linted, generated from recordings).

Planned, not yet written: `standards.md`, `api-conventions.md`, `modules/`, `runbooks/`, `onboarding.md`, `migration/inventory.xlsx`.
