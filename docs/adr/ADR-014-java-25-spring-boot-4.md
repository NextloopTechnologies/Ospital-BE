# ADR-014: Java 25 and Spring Boot 4.x for the backend

| Field | Value |
|---|---|
| Status | Accepted (spike done 3 Dec 2026: see section 9) |
| Date | 30 Nov 2026 |
| Amends | ADR-001 (which named Java 21 and Spring Boot 3.x) |

## 1. What problem were we solving?
ADR-001 chose Java 21 and Spring Boot 3.x. The project starts on Java 25, an LTS release. Spring Boot 3.x is no longer the line to start a 10-year product on.

## 2. What options did we consider?
- A. Java 21 + Spring Boot 3.x (ADR-001 as written).
- B. Java 25 + Spring Boot 3.5.x.
- C. Java 25 + Spring Boot 4.x with Spring Modulith 2.x (chosen).

Boot 4.0 supports Java 17 up to 25. Maven Central on 30 Nov 2026 lists Boot 4.0.10, 4.1.3 and 4.2.0 (released 19 Nov 2026; 4.1.0 on 10 Jun 2026; 4.0.0 on 20 Nov 2025).

## 3. Why this one?
Longest supported runway from day one and no major-version jump during the 22 phases. Pin Boot **4.2.x** (move to 4.2.1 when released, before cut-over) rather than 4.1.x, because 4.1 would leave open-source support within months of go-live. Accept that 4.2.0 is a fresh x.0 release.

## 4. Library compatibility check (30 Nov 2026)

Checked from Maven Central metadata, POM files and release pages. **Nothing has been compiled or run yet**: the dev machine has JDK 21 and no Gradle. Status "Looks OK" means the published metadata shows support; the spike must confirm it.

| Library | Version to use | Status | Notes |
|---|---|---|---|
| Spring Boot | 4.2.x | Looks OK | Java 17 to 25. Spring Framework 7.1, Hibernate 7.4, Jackson 3.1, Micrometer 1.18 via the Boot BOM. |
| Spring Modulith | 2.2.0 | Looks OK | Modulith 2.x is built for Boot 4; the 2.2 line targets Boot 4.2. Confirm in the spike. |
| springdoc-openapi | 3.2.1 (`springdoc-openapi-starter-webmvc-ui`) | Looks OK | Use the 3.x line for Boot 4; 2.x is for Boot 3 only. |
| jOOQ | version managed by the Boot BOM (3.21.9) | Looks OK | Use `spring-boot-starter-jooq`. |
| Flyway | version managed by the Boot BOM (12.11.0) | Looks OK | Boot 4 needs the explicit `spring-boot-starter-flyway`. Do not override to 13.x. |
| Testcontainers | 2.0.5 (BOM) | Looks OK | v2 renamed artifacts: `testcontainers-postgresql`, `testcontainers-junit-jupiter`, `testcontainers-localstack` (all exist). |
| ShedLock | 7.12.0 | Looks OK | Its POM is built against Boot 4.2.0. |
| HAPI FHIR | 9.0.0 | Looks OK | Built against Spring Boot 4.0.x, Hibernate 7.2 and Jackson 3 (`tools.jackson`). Not needed until Phase 6, so recheck then. |
| BouncyCastle | 1.87 (`bcprov-jdk18on`) | Looks OK | Plain library, no Spring dependency. |
| Nimbus JOSE + JWT | 10.11 | Looks OK | Plain library. |
| Bucket4j | 8.23.0 (`bucket4j_jdk17-core`) | Likely OK | Plain library; confirm Java 25 in the spike. |
| Caffeine | 3.3.1 (BOM) | Looks OK | |
| PDFBox / OpenPDF | 3.0.8 / 3.0.6 | Likely OK | Needed later (claim packs). |
| AWS SDK v2 S3 | 2.59.x | Likely OK | Replaces the Node S3 client. |
| MapStruct | **1.6.3** (stable) | Unverified | Maven Central's latest is 1.7.0.Beta2. Use 1.6.3 and confirm the annotation processor works on JDK 25. |
| ArchUnit, RestAssured | 1.5.1, 7.0.0 | Likely OK | RestAssured needs a Groovy/Jackson 3 check in the spike. |
| Spotless plugin | 8.12.0 | Unverified | Pin a Google Java Format release that supports Java 25 syntax. |
| Jib Gradle plugin | 3.5.4 | Unverified | Confirm it builds a Java 25 image; use a Java 25 base image. |
| Spring Batch | 6.1.0 (BOM) | Looks OK | Needed in Phase 4+. |

## 5. Boot 4 changes that affect this migration
- **Jackson 3** is the default (`tools.jackson` packages). Pin date format (ISO 8601 with +05:30), null handling and unknown-property behaviour explicitly in `api-conventions.md`, and cover them with golden-replay tests. Libraries still on Jackson 2 need `spring-boot-jackson2` or a pinned workaround.
- **Modular starters:** `spring-boot-starter-webmvc` (not `-web`), `spring-boot-starter-flyway`, `spring-boot-starter-webmvc-test`, `spring-boot-starter-opentelemetry`.
- **Hibernate 7 / JPA 3.2**, **Spring Framework 7** (including `@MockitoBean` in place of `@MockBean`).

## 6. Disadvantages
- Newer ecosystem: examples and answers online are often written for Boot 3.
- 4.2.0 is days old; expect patch releases during the migration.
- The architect docs still say Java 21 and Boot 3.x; this ADR takes precedence.

## 7. Next step
Day-1 spike: install JDK 25 and Gradle, generate the skeleton with the versions above, and build one endpoint with Flyway, JPA, Modulith verification, ArchUnit, Testcontainers Postgres and a Jib image. Update the "Unverified" rows here with the result.

## 8. What happens at 10x traffic or data?
No change. The runtime does not limit scale; the database becomes the limit first (ADR-003).

## 9. Spike result (3 Dec 2026, `backend/`)
Built on JDK 25.0.5 with Gradle 9.9.3. `./gradlew build` passes: compile, Spotless check, 6 tests (Modulith `verify()`, 2 ArchUnit rules, 3 MockMvc tests on Testcontainers Postgres 16 with Flyway and JPA). `jibDockerBuild` produces a 606 MB image on `eclipse-temurin:25-jre`.

| Library | Result |
|---|---|
| Spring Boot 4.2.0 | Works on Java 25 (webmvc, validation, actuator, security, data-jpa, flyway starters). |
| Spring Modulith 2.2.0 | Works; `ApplicationModules.verify()` passes. |
| springdoc 3.2.1 | Resolves and starts with Boot 4.2.0. |
| MapStruct 1.6.3 | Annotation processor runs on JDK 25 (stable release is enough). |
| Testcontainers (BOM) | `testcontainers-postgresql` and `testcontainers-junit-jupiter` work; `@ServiceConnection` works. |
| ArchUnit 1.5.1 | Works on Java 25 class files. |
| Jib 3.5.4 | Builds a Java 25 image. |
| Spotless 8.12.0 | Works only with google-java-format 1.30 to 1.32 on JDK 25. 1.28 is refused and 1.37.0 fails inside the formatter. Pinned to **1.32.0**. Needs `--add-exports jdk.compiler/...` in `gradle.properties`. |
| WebP | `com.github.usefulness:webp-imageio:0.11.0` encodes and decodes WebP through `ImageIO` (native library bundled). Verified on Windows and on Linux x86-64 (Temurin 25 container): same 308-byte output for the same image. Needs the JVM flag `--enable-native-access=ALL-UNNAMED` and the Kotlin stdlib (pulled in by Gradle). ARM (Graviton) is not tested; check before choosing ARM instances. |

Boot 4 differences found while building: test annotation `@AutoConfigureMockMvc` moved to `org.springframework.boot.webmvc.test.autoconfigure`; the `-test` starter is `spring-boot-starter-webmvc-test`.
Not yet verified: Bucket4j, ShedLock, RestAssured, PDFBox, AWS SDK (none used by the skeleton; verify when first used).

Still to decide: the encoder lives behind the `ImageCompressor` port (see `docs/architecture/patterns.md`); `cwebp` in the base image stays the fallback if the native library causes problems.
Decision taken during the spike: the Java project lives in `backend/` inside this repository while the NestJS PoC is still present (see `docs/migration/plan.md`).

Jackson 3 findings (second pass): the package is `tools.jackson`; a custom `SimpleModule` bean with a `StdSerializer<Instant>` is picked up by Boot, and `spring.jackson.deserialization.fail-on-unknown-properties=true` plus `UnrecognizedPropertyException` (wrapped in `HttpMessageNotReadableException`) reproduces Nest's `forbidNonWhitelisted` message. `InvalidFormatException` gives the enum-value message. Spring Security 7 method security (`@EnableMethodSecurity`, `@PreAuthorize("hasAuthority(...)")`) and `@RecordApplicationEvents` work as before.
