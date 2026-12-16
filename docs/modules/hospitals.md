# Module: hospitals

Schema `hospitals` (`hospital`, `patient`). Ported from PoC routes 10 to 15 (patients). The hospital row itself is created and read through `HospitalApi` (used by identity).

## Routes
| Route | Permission | Notes |
|---|---|---|
| `POST /v1/patients` | `PATIENT_CREATE` | Hospital = the caller's (HOSPITAL) or its hospital (manager). Admins must send `hospitalId` (400 "HospitalId is required for ADMIN/SUPER_ADMIN"); an unknown hospital is 404. name 3 or more characters, `age` a whole number. |
| `GET /v1/patients/dropdown` | `PATIENT_LIST` | 20 newest in scope, `{id, name, hospital:{name}}`. Filters `search`, and `hospitalId` for admins. |
| `GET /v1/patients` | `PATIENT_LIST` | `{total,data}`, filters `name`, `age`, `hospitalId` (admins only; ignored for hospital users). Each row adds `claimCount`, `singleClaimRefNumber` (only when exactly one claim) and `isClaimStatusDraft` (only when that one claim is a draft). Sort by createdAt, name or age. |
| `GET /v1/patients/{id}` | `PATIENT_READ` | Inside the caller's hospital, otherwise 404. Admins see all. |
| `PATCH /v1/patients/{id}` | `PATIENT_UPDATE` | Same scope. `hospitalId` is accepted and ignored. |
| `DELETE /v1/patients/{id}` | `PATIENT_DELETE` | 400 "Cannot delete patient with existing claims". The patient's stored file is removed with the upload work. |

A manager without a hospital gets 400 "HOSPITAL_MANAGER should have hospitalId" on every route (fail closed).

## Claims data comes through a port
The patient list needs claim counts, but claims belongs to the claims module (ADR-017). `PatientClaimSummaries` is an interface in this module; the claims module will implement it, so claims depends on hospitals and not the other way round. Until then every patient shows zero claims and the delete check always passes. Tests stand in for claims with a fake implementation.

## Differences from the PoC
- An unknown `sortBy` is a 400 (D5); `age` must be a whole number (no decimals or text).
- Delete checks the patient is in the caller's hospital before it counts claims, so another hospital's patient is a 404, not a 400 about claims.
- A hospital id given by an admin must be an existing hospital (the PoC connected to any user).

## Testing
`PatientIntegrationTests` (scope, validation, claim facts through the fake port) and `HospitalsGoldenReplayTests` (PoC recordings 070 to 091, 220 and 221, after the logins and user creates they depend on). Recordings 223 to 228 (delete with claims) are replayed with the claims routes.
