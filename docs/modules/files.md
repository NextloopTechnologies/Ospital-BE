# Module: files

No tables: files live in the storage provider (ADR-023); other modules keep only file names (keys) in their own tables. Ported from PoC routes 35 and 36; routes 37 (download link) and 38 (bulk delete) need claim documents and arrive with the claims module.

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

## Not built yet
Downloads of claim documents (`GET /file/download-url`) and `DELETE /file/bulkDelete` (which also removes the matching document rows) come with claims. Bulk delete will return `{ "deletedFiles": [keys] }` (decision Q15).

## Testing
`FileUploadIntegrationTests` covers PoC recordings 054 to 069 (the multipart sizes in the recordings cannot be replayed byte for byte), `FileNamingTests`, `S3StorageProviderTests` (S3Mock container), `LocalStorageProviderTests`, `StorageSelectionTests`.
