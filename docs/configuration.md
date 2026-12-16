# Configuration and environment variables (Java)

Status: proposed (2 Dec 2026). Replaces the NestJS `.env` plus `EnvSchema` class-validator approach.

## 1. How it works in one minute

In NestJS you copy `.env.sample` to `.env` and the app reads `process.env`. In Spring Boot the same idea exists, with these differences:

1. Settings live in `src/main/resources/application.yml` as **defaults**, written like `url: ${SPRING_DATASOURCE_URL:jdbc:postgresql://localhost:5432/ospital}` (the part after `:` is the default).
2. Real values come from **environment variables** (OS, Docker, CI, AWS). Spring also maps any variable by name: `HMS_STORAGE_S3_BUCKET` sets the property `hms.storage.s3.bucket` ("relaxed binding").
3. For laptops, a **`.env` file in the folder the app is started from** (`backend/`, not the repository root) is imported at startup (`spring.config.import: optional:file:./.env[.properties]`). It is git-ignored, and `.env.sample` is committed. The `[.properties]` suffix tells Spring to read the extension-less file as `KEY=value` lines.
4. A **profile** (`SPRING_PROFILES_ACTIVE=local|dev|staging|prod`) selects extra files such as `application-prod.yml`. This replaces `NODE_ENV`.
5. Typed **properties classes** (`@ConfigurationProperties` records with Bean Validation) read the values once. If a required value is missing or invalid the application refuses to start and says which one, as `EnvSchema` does today.

Precedence, highest first: command-line arguments, OS environment variables, `.env` file, `application-<profile>.yml`, `application.yml`. So a value set on the server always beats the file.

## 2. Setting up a new machine

| Step | Command |
|---|---|
| Install JDK 25 and Gradle (or use the project's Gradle wrapper) | one-time |
| Copy the sample | `copy .env.sample .env` (PowerShell) or `cp .env.sample .env` |
| Fill in the values | edit `.env` (never commit it) |
| Start the database and fake AWS | `docker compose up -d` (see `docs/architecture/docker-and-hosting.md`) |
| Run | `./gradlew bootRun` |

Gradle's `bootRun` starts the app from `backend/`, so `backend/.env` is found (copy `backend/.env.sample`). The repository-root `.env` belongs to the NestJS PoC and is not read; its `DATABASE_URL` is a Prisma URL and would break the Java service. In an IDE, set the working directory to `backend/`. In IntelliJ, no plugin is needed for the `.env` import; environment variables set in a run configuration also work and win over the file.

## 3. Where values come from per environment

| Environment | Source | Notes |
|---|---|---|
| Laptop | `.env` file, plus Docker Compose for Postgres and LocalStack | Fake AWS keys are fine with LocalStack |
| CI | CI secret store as environment variables | Tests use Testcontainers, no real AWS |
| Dev, staging, prod (EC2) | Environment variables injected into the container from AWS Secrets Manager and SSM Parameter Store (non-secret values may live in Terraform) | No secrets in the image, the repo or `application-*.yml` |
| AWS credentials | The EC2 instance role (no keys) | Locally the optional static keys below are used |

Rules: no secret is ever written in code or committed config; the sample file holds names and harmless defaults only; the list of keys (never values) is kept in this file.

## 4. Mapping from the NestJS variables

| NestJS variable | Java variable | Property | Notes |
|---|---|---|---|
| `DATABASE_URL` (`postgresql://...`) | `SPRING_DATASOURCE_URL` | `spring.datasource.url` | **Different format**: JDBC, `jdbc:postgresql://host:5432/dbname` |
| `DB_USER`, `DB_PASSWORD` | `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | `spring.datasource.*` | `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_TYPE` are dropped (they were only used by the Node start script) |
| `JWT_TOKEN` | `HMS_SECURITY_JWT_SECRET` | `hms.security.jwt.secret` | HS256 needs at least 32 bytes; the app refuses a shorter secret. Token lifetime `HMS_SECURITY_JWT_TTL` defaults to `1d` |
| `ALLOWED_ORIGINS` | `HMS_CORS_ALLOWED_ORIGINS` | `hms.cors.allowed-origins` | Comma separated, same format |
| `ENABLE_FILE_UPLOAD` | `HMS_STORAGE_PROVIDER` | `hms.storage.provider` | `s3` or `local` |
| `AWS_REGION` | `AWS_REGION` | standard AWS | Same name, read by the AWS SDK |
| `AWS_BUCKET_NAME` | `HMS_STORAGE_S3_BUCKET` | `hms.storage.s3.bucket` | |
| `AWS_ACCESS_KEY`, `AWS_SECRET_KEY` | `HMS_STORAGE_S3_ACCESS_KEY`, `HMS_STORAGE_S3_SECRET_KEY` | `hms.storage.s3.*` | **Optional.** When both are set they are used (so the PoC's `.env` values keep working). When empty, the SDK's default chain is used (EC2 role, standard `AWS_ACCESS_KEY_ID`, and so on) |
| (new) | `HMS_STORAGE_S3_ENDPOINT` | `hms.storage.s3.endpoint` | Optional, set to the LocalStack URL on a laptop |
| `LEADS_API_KEY` | `HMS_LEADS_API_KEY` | `hms.leads.api-key` | Empty keeps lead intake disabled (503), as today |
| `PORT` | `SERVER_PORT` | `server.port` | Default 8000 to match the PoC |
| `NODE_ENV` | `SPRING_PROFILES_ACTIVE` | profile | |
| `SKIP_SEED`, `SKIP_DB_SETUP` | dropped | | Flyway runs migrations; the dev seeder runs only on the `local` and `dev` profiles |
| `SUPER_ADMIN_EMAIL`, `ADMIN_EMAIL`, `HOSPITAL_EMAIL` (+ `*_PASSWORD`) | `HMS_SEED_SUPER_ADMIN_EMAIL`, `HMS_SEED_SUPER_ADMIN_PASSWORD`, and the same for admin and hospital | `hms.seed.*` | The PoC needed pre-hashed passwords; the Java seeder takes plain test passwords and hashes them, and refuses to run on `prod` |

## 5. Properties classes (one per concern)

```java
@ConfigurationProperties("hms.storage")
@Validated
public record StorageProperties(
    @NotNull Provider provider,           // S3, LOCAL
    S3 s3) {
  public record S3(String bucket, String region, String endpoint,
                   String accessKey, String secretKey) {}
  public enum Provider { S3, LOCAL }
}
```

A cross-field rule (for example "bucket is required when provider is `s3`") is a validation method on the record, so a bad configuration stops the start-up with a clear message.

## 6. Keys that exist (names only)

`SPRING_PROFILES_ACTIVE`, `SERVER_PORT`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `HMS_SECURITY_JWT_SECRET`, `HMS_SECURITY_JWT_TTL`, `HMS_CORS_ALLOWED_ORIGINS`, `HMS_STORAGE_PROVIDER`, `HMS_STORAGE_S3_BUCKET`, `HMS_STORAGE_S3_ENDPOINT`, `HMS_STORAGE_S3_ACCESS_KEY`, `HMS_STORAGE_S3_SECRET_KEY`, `AWS_REGION`, `HMS_LEADS_API_KEY`, `HMS_SEED_*`. Update this list in the same pull request that adds a key.

## 7. Files that will exist in the repo

| File | Purpose | Committed |
|---|---|---|
| `src/main/resources/application.yml` | Defaults and `${VAR:default}` placeholders | yes |
| `src/main/resources/application-{local,dev,staging,prod}.yml` | Per-profile differences, no secrets | yes |
| `.env.sample` | Names and harmless defaults | yes |
| `.env` | Your local values | **no** (git-ignored) |
| `docker-compose.yml` | Postgres and LocalStack for laptops | yes |

## 7. Why every `.env` key is mapped in `application.yml`
`backend/.env` is read as a plain properties file. Real environment variables get "relaxed binding" (`HMS_SECURITY_JWT_SECRET` becomes `hms.security.jwt.secret`), but keys inside `.env` do not. So each key that may appear in `.env` is mapped in `application.yml` with a placeholder such as `secret: ${HMS_SECURITY_JWT_SECRET:}`. When you add a key, add its mapping in the same change, otherwise it works on a server (real environment variable) but silently does nothing on a laptop. `HMS_STORAGE_PROVIDER` is a provider name: `none`, `local` or `s3` (see ADR-023). An unknown name stops start-up and lists the valid ones. For `s3` set `HMS_STORAGE_S3_BUCKET` and `AWS_REGION`; the access and secret keys are both set or both empty (empty means the instance role).
