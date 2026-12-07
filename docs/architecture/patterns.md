# Architecture patterns for the Java backend

Status: proposed (2 Dec 2026), applies from the first commit of the Java project. These are the patterns we use where the NestJS PoC used singletons and direct SDK calls. They keep the modular monolith (ADR-002) easy to scale and every outside service replaceable.

## 1. The three ideas

1. **Dependency injection replaces hand-written singletons.** In Node the code makes one `PrismaService` or one `s3` client at import time and shares it. In Spring the container creates each `@Component` or `@Bean` once (singleton scope is the default) and passes it in through the constructor. We never write `getInstance()`, static clients or static caches. Examples: one `DataSource` (HikariCP) bean, one `S3Client` bean, one `ObjectMapper` bean.
2. **Ports and adapters (the "plugin" pattern) for anything outside our process.** The business code depends on a small interface (the port) written in our own words. One class per provider implements it (the adapter). Configuration chooses which adapter is loaded. Swapping S3 for another store, or Ghostscript for a Java PDF library, is a new adapter plus one config value, with no change to business code.
3. **Configuration objects, not scattered `process.env`.** Every setting is read once into a typed, validated properties class (see `docs/configuration.md`). Business code never reads the environment.

## 2. Where things live

```
com.nextloop.ospital
  platform/
    storage/        FileStorage port + adapters (s3, local)
    media/          PdfCompressor, ImageCompressor ports + adapters
    config/         @ConfigurationProperties classes, one per concern
    ...             security, errors, tenancy, audit writer, outbox
  <module>/
    api/            interfaces, DTOs and events other modules may use
    internal/       controllers, services, repositories, entities
```

Rules (checked by Spring Modulith and ArchUnit):
- A **port** lives in `platform/<capability>/` (shared) or in the owning module's `api/` package (module-specific).
- An **adapter** lives next to its port in a sub-package named after the provider (`platform/storage/s3`). Only the adapter imports the vendor SDK. Nothing else may import `software.amazon.awssdk`; an ArchUnit test enforces this.
- Business code gets the port by constructor injection, never the adapter class.
- Every port has an in-memory or local fake for unit tests, and the real adapter is tested against LocalStack or a real container.

## 3. How an adapter is selected

Spring picks the adapter from configuration. Example for storage:

```java
public interface FileStorage {
  StoredFile put(String key, byte[] content, String contentType, Map<String, String> metadata);
  Optional<Map<String, String>> metadata(String key);
  void delete(Collection<String> keys);
  URI presignedGetUrl(String key, Duration validity, Optional<String> downloadName);
  URI publicUrl(String key);
}

@Component
@ConditionalOnProperty(name = "hms.storage.provider", havingValue = "s3")
class S3FileStorage implements FileStorage { /* the only class that touches the AWS SDK */ }

@Component
@ConditionalOnProperty(name = "hms.storage.provider", havingValue = "local")
class LocalFileStorage implements FileStorage { /* writes to a folder, for laptops and tests */ }
```

`HMS_STORAGE_PROVIDER=s3` in production and `local` on a laptop without AWS. This replaces the PoC's `ENABLE_FILE_UPLOAD` flag. A third adapter (another cloud, SFTP) is one new class.

## 4. Ports planned for Phase 1 and later

| Port | Phase 1 adapter | Why a port | Future adapters |
|---|---|---|---|
| `FileStorage` | `S3FileStorage` (AWS S3, same key layout, same `owner-scope` object metadata, presigned URLs, public URLs for `profiles/`) | Keeps the AWS behaviour exactly as the PoC; the rest of the app never sees the SDK | `LocalFileStorage` (dev/tests), other clouds, S3 Mumbai plus replication settings stay in config and Terraform |
| `PdfCompressor` | `GhostscriptPdfCompressor` (runs `gs` as today, 60 s timeout, max 2 at once, falls back to the original) | Decision Q13: keep `gs`, but replaceable by a Java library | `PdfBoxCompressor` |
| `ImageCompressor` | WebP re-encode at quality 85, as `sharp` does today | Java has no built-in WebP writer; the engine is the open spike item | `cwebp` command, native-backed library |
| `NotificationDispatcher` | `InAppNotificationDispatcher` (writes `Notification` rows; no e-mail or SMS today) | Lets SMS, WhatsApp or e-mail be added without touching claim code | SMS, WhatsApp, e-mail adapters, driven by the outbox |
| `TokenStore` | database table of issued tokens (decision Q3) | The allow-list can move to Redis later | `RedisTokenStore` |
| `Clock` | system clock bean | Tests control time; dashboard windows use it | none |
| `IdGenerator` | UUID v4 (decision Q11) | One place to move to UUID v7 | `UuidV7Generator` |
| `LeadIntakeKeyVerifier` | constant-time compare of `x-leads-key` | Isolates the website-integration secret | signed requests |

Later phases follow the same shape: ABDM, NHCX, IHX, SMS, WhatsApp and eSign are adapters in `integration/`, never called from clinical or billing modules (architecture guide rule 8).

## 5. Other patterns we use

| Need | Pattern | Notes |
|---|---|---|
| Shared database access | Spring Data JPA repositories as beans; jOOQ for report queries | One `DataSource`, pool settings in config |
| Cross-module follow-up work | Application events plus a transactional outbox table | Notifications and audit written in the same transaction as the change (decision Q2) |
| Module boundaries | `api` / `internal` packages, verified by Spring Modulith and ArchUnit | Break the build on a violation |
| Permission checks | One permission table and a `@PreAuthorize`-style check per endpoint | Same permission names as the PoC (`CLAIM_CREATE`, ...) |
| Errors | One `@RestControllerAdvice` producing the PoC's error body | No internal text in 500 bodies (decision Q8) |
| Request context | A request-scoped holder filled by a filter: request id, user id, hospital scope | No static "current user" |
| Caching | Caffeine behind Spring's cache abstraction | Can move to Redis without code changes |

## 6. How to add a new external service (checklist)

1. Name the capability, not the vendor (`SmsSender`, not `Msg91Client`).
2. Write the port in `platform/<capability>/` using our own types.
3. Write one adapter per provider in a provider sub-package; only it imports the vendor SDK.
4. Add `hms.<capability>.provider` to the properties class and `docs/configuration.md`.
5. Add a fake for unit tests and an integration test for the real adapter (LocalStack, WireMock or a container).
6. Add an ADR if the vendor or the pattern is new.

## Sharing data between modules
Each module owns its tables, references other modules by plain id, and reads their data through a small interface in their `api` package. Full rule and the claims-list example: [ADR-017](../adr/ADR-017-module-data-ownership.md).

Claims list (summary): query `claims.claim` for the page, collect the patient and hospital ids, call `PatientLookup.findSummaries(ids)` and `HospitalLookup.findSummaries(ids)` once each, assemble the response in the claims service. To filter by patient name, first ask the patients module for matching ids, then filter `claims.claim.patient_id IN (...)`.
