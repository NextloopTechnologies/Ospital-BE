# ADR-018: Package layout inside a module and the shared kernel

| Field | Value |
|---|---|
| Status | Accepted |
| Date | 3 Dec 2026 |
| Related | ADR-002, ADR-017; `docs/architecture/module-walkthrough.md` |

## 1. What problem were we solving?
The first `leads` module kept every class in one `internal` package. That does not scale to modules with 30 classes, and it hides the direction of dependencies. We also needed a clear answer for code every module uses.

## 2. Decision
1. Inside a module: `internal/web` (controllers, request and response records), `internal/service`, `internal/persistence` (entities, repositories), and one `internal/<capability>` package per outside service (port plus adapters). Package by feature first, by layer second.
2. File names carry the role suffix (`Controller`, `Request`, `Response`, `Service`, `Repository`, `Properties`).
3. Direction is enforced by an ArchUnit layer rule: web to service to persistence, never back. Types used across the sub-packages are `public`; the module boundary is still `internal`, which Spring Modulith keeps private.
4. `platform` is a shared kernel declared as an OPEN application module, so its sub-packages (`error`, `paging`, `security`, `web`, `json`, `system`) can be used by every module. It holds only technical, business-neutral code and never imports a business module. Anything with business meaning goes in a business module.
5. The service layer has its own input records (for example `LeadService.NewLead`) so it does not import web types.

## 3. Options considered
- Flat `internal` package (first version): simple, does not scale.
- Layer-first packages for the whole app (`controllers`, `services`...): easy to start, breaks module boundaries.
- Feature first with layers inside (chosen).

## 4. Disadvantages
- More packages and `public` modifiers inside `internal`.
- A small mapping step between web and service types.
- `platform` can become a dumping ground; reviews must keep business code out.

## 5. What happens at 10x?
A module with its own layers and ports can be lifted into its own service by moving its package and replacing the public interface implementations with clients (ADR-017).
