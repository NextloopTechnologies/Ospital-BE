# ADR-023: File storage providers as plug-ins

Status: accepted (14 Dec 2026)

## Problem
Files (profile pictures, rate lists, claim documents) go to S3 today, but the vendor may change or be mixed (S3, Cloudflare R2, ImageKit ...). A closed enum of vendors would force a change in shared code for every new one.

## Decision
- `FileStorage` (platform) is the only thing modules use: put, metadata, delete, download link, public URL.
- A provider is a Spring bean implementing `StorageProvider` with an `id()` (`none`, `local`, `s3`). `HMS_STORAGE_PROVIDER` is a plain name; an unknown name stops start-up and lists the valid names.
- Each provider owns its settings under its own prefix (`hms.storage.s3.*`, `hms.storage.local.*`), and its `create()` runs only when it is chosen, so unused providers need no configuration.
- Vendor SDKs are allowed only in `..adapter..` packages (ArchUnit rule).
- `s3` serves AWS S3 and any S3-compatible service through an endpoint setting (MinIO, Cloudflare R2). A vendor with its own API (ImageKit) is a separate provider.

## Adding a provider
A new class `XStorageProvider implements StorageProvider` and a properties record in `platform/storage/adapter/x`, the keys mapped in `application.yml`, a test. No shared code changes.

## Disadvantages
Provider names are strings, checked at start-up and not by the compiler. Link and metadata features differ between vendors; a provider that cannot do one returns null or empty (as `local` and `none` do for links).
