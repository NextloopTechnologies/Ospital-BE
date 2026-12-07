# How a request flows through the code (leads module and platform)

Read this with the files open. All paths are under `backend/src/main/java/com/nextloop/ospital/`.

## 1. The folder layout

```
platform/                      shared kernel: technical code every module may use
  error/    ApiException, RecordNotFoundException, ErrorBody, ApiExceptionHandler, SecurityErrorHandlers
  paging/   PageQuery, PagedResult, OffsetPageable
  security/ SecurityConfig
  web/      RequestIdFilter
  json/     JacksonConfig
  system/   walking-skeleton endpoint (GET /v1/system/info)
leads/                         one business module
  LeadReceived.java            PUBLIC: the event other modules may listen to
  internal/                    PRIVATE: no other module may import anything below here
    web/         LeadController, CreateLeadRequest, UpdateLeadStatusRequest, LeadListQuery, LeadResponse
    service/     LeadService
    persistence/ Lead (entity), LeadStatus, LeadRepository
    intake/      LeadIntakeKeyVerifier (port), SharedKeyVerifier (adapter), LeadsProperties
```

Rules (checked by `ModularityTests` and `ArchitectureTests`, so a wrong import fails the build):
- `web` calls `service`; `service` calls `persistence`; never the other way round.
- Only the module's own package (here `leads`) is visible to other modules. Everything in `internal` is private.
- A module never imports another module's `internal` packages. It uses that module's public types or events (ADR-017).
- `platform` is the shared kernel: it holds business-neutral technical code, and it never imports a business module (ADR-018).
- File names carry their role: `...Controller`, `...Request`, `...Response`, `...Service`, `...Repository`, `...Properties`.

## 2. Flow A: `POST /v1/leads` (website sends an enquiry)

```
Website server ──HTTP──▶ RequestIdFilter ──▶ SecurityConfig chain ──▶ LeadController.create
```
1. `platform/web/RequestIdFilter` reads or creates `X-Request-Id`, puts it in the log context and in the response.
2. `platform/security/SecurityConfig` lets `POST /v1/leads` through without a JWT (the shared key guards it instead).
3. Spring reads the JSON into `leads/internal/web/CreateLeadRequest`. The record trims text, turns empty optional fields into null and carries the validation annotations with the PoC's messages. `@Valid` runs them; a failure becomes the PoC's `400` body in `platform/error/ApiExceptionHandler`. An unknown property is rejected there too.
4. `LeadController.create` asks the port `intake/LeadIntakeKeyVerifier` to check the `x-leads-key` header. The adapter `SharedKeyVerifier` compares it in constant time with `hms.leads.api-key` (`LeadsProperties`, fed by `LEADS_API_KEY`). A wrong key throws `ApiException.unauthorized`; a missing setting throws 503.
5. The controller turns the request into `LeadService.NewLead` (a service-level type, so `service` does not depend on `web`) and calls `LeadService.create`.
6. `LeadService.create` (one transaction) saves a `persistence/Lead` through `LeadRepository` and publishes `leads/LeadReceived`. The notifications module will listen to this event in its own package and write the admin notifications in the same transaction.
7. The controller returns `201` with `{ "id": "..." }`.

## 3. Flow B: `GET /v1/leads?status=NEW&take=-2` (admin lists leads)

1. The security chain requires authentication; the JWT filter from the identity module will fill the user and their permissions. Until then, tests supply them.
2. `@PreAuthorize("hasAuthority('LEAD_LIST')")` on `LeadController.list` checks the permission. A missing permission becomes `403` with `Access denied: insufficient permission` (`ApiExceptionHandler` or `SecurityErrorHandlers`).
3. Query parameters are bound into `web/LeadListQuery` and validated (`take` from -50 to 50, allowed `sortBy` values, and so on).
4. `LeadListQuery.page()` builds a `platform/paging/PageQuery` (skip, take, sort). The controller calls `LeadService.list(filter, page)`.
5. `LeadService.list` builds the filter (status, text search) and calls `PageQuery.run(count, fetch)`. `PageQuery` applies the PoC rules: `take=0` gives no rows, a negative `take` reads from the end. It uses `OffsetPageable` so `skip` can be any row number.
6. The service returns entities in a `PagedResult<Lead>`; the controller maps each to `web/LeadResponse` and returns `{ "total": n, "data": [...] }`.
7. `platform/json/JacksonConfig` writes every timestamp as UTC with three fraction digits and a `Z`.

## 4. Flow C: an error anywhere
Any exception thrown by the controller, service or a validator ends in `platform/error/ApiExceptionHandler`. It returns the PoC error body: `ApiException` keeps its own status, `RecordNotFoundException` gives 404 `NotFoundError` with the path, Spring client errors (405 wrong method, 415 wrong content type, missing parameter) keep their own 4xx status, and anything unexpected gives a generic 500 and is logged with the request id. 401 and 403 raised inside the security chain are written by `SecurityErrorHandlers` in the same format. The rules are listed in `docs/api-conventions.md`.

## 5. Proof that it behaves like the PoC
`backend/src/test/java/com/nextloop/ospital/golden/LeadsGoldenReplayTests` replays the 13 recorded PoC calls named `leads ...` (`test/golden/recordings/229` to `241`) against these routes and fails on any difference in status or body. `LeadsIntegrationTests` covers the same rules in readable form.

## 6. Second example: platform's request id and system info
- `RequestIdFilter` is a servlet filter that runs first. Nothing else needs to know about it; the id appears in every log line through the log pattern in `application.yml`.
- `platform/system` shows the smallest full stack: `SystemInfoController` → `SystemInfoService` → `JdbcClient`, a read-only call (the public endpoint must never write). Entities extend `platform/persistence/BaseEntity` so a create is a single INSERT.

## 7. Adding a module
Copy the `leads` layout: public event or interface types in the module package, everything else under `internal/{web,service,persistence}`, adapters for outside services in `internal/<capability>/` behind a port, one Flyway migration creating the module's own schema, an integration test, and a golden replay test for the module's recorded calls. Checklist: `docs/modules/_template.md`.
