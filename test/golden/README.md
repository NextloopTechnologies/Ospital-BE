# Golden traffic

`record.mjs` drives every route of a running backend, including error cases, and writes one JSON file per call to `recordings/` (request, status, body). The recordings of the NestJS PoC are the reference the Java backend must match.

## Record
1. Start Postgres and the S3 stand-in (see `.env.sample`), seed the database (3 users and 1 patient).
2. Start the backend on port 8000.
3. `node test/golden/record.mjs` (set `GOLDEN_BASE_URL`, `GOLDEN_PASSWORD`, `GOLDEN_LEADS_KEY` if different).

Before recording, uncomment `AWS_ENDPOINT_URL_S3` in `.env`; comment it out again before committing, because the pre-commit unit tests (`file.service.spec.ts`) expect the real AWS host.

Reset between runs: `TRUNCATE TABLE "User" CASCADE;` then `npx prisma db seed`.

Tokens and passwords are masked. Ids, timestamps and file keys change on every run, so the comparison step must normalise them.

## Local S3 stand-in
`docker run --name ospital-poc-s3 -p 9090:9090 -e COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS=larisha-test -d adobe/s3mock`. The PoC builds virtual-hosted URLs, which the mock does not serve, so the compiled `dist/src/common/utils/s3.util.js` was patched locally with `forcePathStyle: true` (not in source).

## Behaviours found while recording (PoC, kept for parity unless noted)
- Date-only values (`2026-11-20`) for `dateOfAdmission` and `settlementDate` cause a 500; only full ISO timestamps work.
- Creating an enhancement on a claim that has no assignee returns 500 (notification create fails). Probably a defect; decide in inventory.
- `bulkUpload` returns 201 although Swagger says 200.
- Deleting a hospital user leaves its claims readable by id.
- `ghostscript` is absent on Windows, so PDFs are stored uncompressed (logged, not an error).
