# Module: claims

Schema `claims` (`claim`, `enhancement`, `query`, `document`; migrations V4 and V8 exist). Ports PoC routes 16 to 25, 34 (dashboard) and the two file routes that need documents (37 download link, 38 bulk delete). Plan written 14 Dec 2026; PR A (claims core) built 15 Dec 2026, the rest follows the plan below.

## Delivery in four pull requests
| PR | Routes | Notes |
|---|---|---|
| A. claims core | `POST /claims`, `GET /claims`, `GET /claims/{refNumber}`, `PATCH /claims/assign/{refNumber}`, `PATCH /claims/{refNumber}`, `DELETE /claims/{refNumber}` | Documents, ref-number sequence, hospital scope, events, the `PatientClaimSummaries` implementation for hospitals |
| B. file routes | `GET /file/download-url`, `DELETE /file/bulkDelete` | Need claim documents; also finishes the files module |
| C. enhancements and queries | `POST/PATCH /enhancements`, `POST/PATCH /queries` | Same document rules as claims |
| D. dashboard | `GET /dashboard` | Read-only, formulas copied exactly |

## Rules carried over (inventory section 2 and decisions section 11)
- **Ref numbers** `CLM-00001` come from a database sequence seeded from the current maximum (Q1, D1). A new migration creates the sequence; the data import sets it from the highest imported number.
- **One transaction per request** for claim, enhancement and query create and update (Q2, D2). Input is checked up front.
- **Scope:** HOSPITAL sees its own claims, MANAGER those of its hospital, admins all. A manager without a hospital is refused (403, fail closed) on list and detail (Q5, D3).
- **Create:** needs a super admin to exist; the patient must be in the caller's hospital ("Invalid patient ID"); `assignedTo` in the body is ignored; SETTLED sets `settlementDate` and `updatedSettlementDate`; documents must be a non-empty array. Response `{id, refNumber, doctorName, tpaName, insuranceCompany, documents:[{id, insuranceRequestId, fileName, type}]}`.
- **Update:** all fields optional; "Assign User first!" unless `isBasicClaimUpdate`; any status allowed (no state machine); documents without `id` are created, with `id` must belong to the claim ("Invalid document ID").
- **Assign** (admins only), **delete** (DRAFT in scope; a claim that has enhancements or queries is a clean 409, Q10; stored files removed afterwards, errors logged only).
- **Enhancements and queries:** status limits, "resolvedRemarks/isResolved not allowed on create", the query's enhancement must belong to the same claim, activity target type "Enhancement" kept for queries (Q9). An enhancement on an unassigned claim works; the notification is skipped (D15).
- **List:** filters refNumber, patientName and hospitalName are OR-ed; doctorName, insuranceCompany, tpaName, assigneeName AND-ed; `status` repeated or comma list; createdFrom and createdTo; sort by an allowed field (unknown is 400, D5); rows carry patient (with hospital and download links for its rate list) and assignee.
- **Dashboard:** admin and hospital variants as in the inventory; percentages are two-decimal strings; month buckets count hospital users created within N months before `toDate`; a date-only `toDate` is midnight UTC (that day excluded); dates in Asia/Kolkata terms follow D16.

## How it fits with other modules (ADR-017)
- claims depends on **hospitals** (patient lookups, hospital names and rate lists) and **identity** (assignee name, the super admin id). Neither depends on claims. Hospitals asks claims for claim counts through `PatientClaimSummaries`, which claims implements.
- New small public interfaces: `PatientApi` in hospitals (patient by id with hospital, ids by name, names by ids) and `UserDirectory` in identity (user names by ids, ids by name, the super admin).
- **Comments, notifications and activity entries are not written by claims.** Claims publishes events describing what happened (claim created, documents uploaded, pre-auth marked, assigned, status changed, enhancement raised or updated, query raised or resolved), with claim, hospital, assignee and actor ids. The comms and audit modules turn them into the PoC's comments, notifications and activity rows. Until comms is built, those rows are not created; tests check the events.

## Decision needed: searching by names that live in other modules
The list filters `patientName`, `hospitalName` and `assigneeName` search data owned by hospitals and identity.
- **A (proposed):** ask those modules for the matching ids and filter claims with `IN (ids)`. Keeps the module rules; costs two small extra queries and needs a cap (say 5,000 ids) on very common search text.
- **B:** copy patient, hospital and assignee names into the claim row and keep them in sync through events. Fast search, but duplicated data that can go stale.
- **C:** a read-only database view across schemas. Simple and fast, breaks the "no cross-schema reads" rule and the later extraction of modules.

## Tests
Integration tests from the inventory behaviour notes (scope, every validation message, documents, sequence, events, delete rules, dashboard maths) and golden replays of the recordings: claims 54, enhancements 11, queries 8, dashboard 8, file download and delete 206 to 216, patient delete with claims 223 to 228. Links in responses are normalised in the replay.

## Status
| PR | State |
|---|---|
| A. claims core | Built: six routes, ref sequence (V9), events, claim counts for the patient list, name search through other modules (option A, cap 5,000 ids) |
| B. file routes | Built (16 Dec 2026): `GET /file/download-url`, `DELETE /file/bulkDelete` through the ports `ClaimDocumentAccess`, `FileOwners` and `FileRecords` that the files module defines |
| C. enhancements and queries | Built: `POST/PATCH /enhancements`, `POST/PATCH /queries`, events for comms and audit |
| D. dashboard | Built: `GET /dashboard` (admin and hospital variants) |

## Differences from the PoC found while building PR A (all intended)
- **Money** is checked: digits with optional decimals, no commas (400 otherwise, naming the field). It is stored as numeric(14,2) and returned as text with two decimals (`120000` becomes `120000.00`).
- A failed create leaves nothing behind. The PoC left a claim without documents (recording 097) because it did not use a transaction.
- A date alone (`2026-11-20`) is accepted as midnight in India (D16); the PoC answered 500 (recordings 100 and 130).
- An unknown `sortBy` is a 400 (D5). A draft claim with enhancements or queries is a 409 (Q10). Another hospital's patient cannot be probed through patient delete (404).
- Hospitals now keep both PoC names: `name` (shown on claims, patients and managers) and `hospital_name` (shown by the user routes), V10.
- Validation messages come in the PoC's field order, and nested items read `documents.0.type must be ...`.

## Tests
`ClaimIntegrationTests` (14 tests: create, scope, validation, dates and money, filters, detail, assign, update, delete, patient counts, events) and `ClaimsGoldenReplayTests` (recordings 054 to 136 and 217 to 228 with the setup they need; decided differences 115 and 228 are asserted; 100 and 130 are covered by the integration tests; 097's leftover claim is added to the replay data so later lists compare).

## Added with PRs B, C and D
- **Download link:** only for a document of a claim the caller can see (admins: any claim document), otherwise 404 "Document not found". The link lasts 300 seconds and saves the file under its original name. With no storage configured the answer is 503.
- **Bulk delete:** 1 to 10 different keys. Hospital users may delete a file their hospital uploaded or that one of their records points at (403 "Not allowed to delete file: key" otherwise); admins any. The matching document records go too. The answer is `{ "deletedFiles": [keys] }` (decision Q15).
- **Enhancements and queries:** the PoC's rules and messages; an enhancement on an unassigned claim is created and announced without an assignee (D15); the "Enhancement" activity label for queries stays with audit (Q9). The response keeps the PoC spelling `numberofDays`.
- **Dashboard:** admin and hospital variants as in the inventory; percentages are text with two decimals; the month buckets use JavaScript's month arithmetic (31 March minus one month is 3 March); a date alone is midnight UTC here (as the PoC), unlike the claim date fields (D16). A manager without a hospital gets 400 "Invalid HospitalID!".
- **Ordering:** rows created together (the documents of one request) keep their order because their times never repeat (`MonotonicClock`).

## Replay results
`ClaimsGoldenReplayTests` now covers recordings 054 to 157, 198 to 228 (claims, enhancements, queries, dashboard, file download and delete). Decided differences, each asserted: 115 (unknown sortBy), 142 (enhancement on an unassigned claim), 156 (claim detail: the PoC kept an empty enhancement from a failed create and listed rows in storage order), 157 (draft with enhancements: 409), 215 and 216 (bulk delete answer), 228 (another hospital's patient).
