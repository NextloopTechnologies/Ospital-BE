# Module: files

No tables: files live in the storage provider (ADR-023); other modules keep only file names (keys) in their own tables. Ported from PoC routes 35 to 38.

## Routes (built)
| Route | Permission | Notes |
|---|---|---|
| `POST /v1/file/upload` | `FILE_SINGLE_UPLOAD` | Multipart `file` and `folder` (`profiles`, `claims` or `hospitals`). 201 with `{key}` (and `url` for profiles). |
| `POST /v1/file/bulkUpload` | `FILE_BULK_UPLOAD` | Multipart `files` (1 to 6) and `folder`. All files are checked first; nothing is stored unless all pass. 201 with an array of `{key}`. |

## Rules
- Types: jpeg, jpg, png, webp, pdf, xls, xlsx (the type the client declares, as in the PoC; no scanning). Up to 10 MB exactly; more is 413 "File too large".
- Key: `folder/<name without extension, only A-Z a-z 0-9 _ -, at most 50 characters>_<uuid><ext>`. Images are re-encoded to WebP (quality 85) and the key ends in `.webp`.
- PDFs go through Ghostscript (`gs`) when it is installed (2 at a time, 60 seconds each); otherwise the original is stored (decision Q13: `gs` is installed in the container image).
- Every file records `owner-scope` metadata: the uploader's hospital id, or `admin`. It is checked on delete.
- A manager without a hospital cannot upload (403 "No hospital assigned to this user").

## Routes added with claims
| Route | Permission | Notes |
|---|---|---|
| `GET /v1/file/download-url?key=` | `CLAIM_READ` | A 300-second link that saves a claim document under its original name; 404 unless the caller can see that claim. |
| `DELETE /v1/file/bulkDelete` | `FILE_SINGLE_UPLOAD` | Body `{fileNames: [1 to 10 different keys]}`; answers `{deletedFiles: [keys]}` (Q15). Hospital users: only their own hospital's files (403 otherwise). Document records of deleted files are removed. |

The files module asks other modules through three ports it defines (`ClaimDocumentAccess`, `FileOwners`, `FileRecords`); claims, hospitals and identity implement them.

## Testing
`FileDownloadAndDeleteIntegrationTests` covers recordings 206 to 216; `FileUploadIntegrationTests` covers PoC recordings 054 to 069 (the multipart sizes in the recordings cannot be replayed byte for byte), `FileNamingTests`, `S3StorageProviderTests` (S3Mock container), `LocalStorageProviderTests`, `StorageSelectionTests`.
