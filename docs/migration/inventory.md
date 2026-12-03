# Stage 1 inventory: larisha NestJS backend

Status: **DRAFT for review** (1 Dec 2026). Built by reading every controller, service, guard, DTO, util, script and the Prisma schema on `master` (commit e19fb1d). Nothing was run yet. The Keep / Drop / Change column is a **proposal**; the product lead signs off.

Legend for "Handling": **Replicate** = copy the behaviour exactly (parity). **Fix** = proposed behaviour change, needs sign-off. **Ask** = open question, see section 9.

## 1. Totals

| Item | Count |
|---|---|
| HTTP routes (all under `/v1`) | **41** (well under the 60-route re-estimate line) |
| Public routes (no JWT) | 2 (`POST /auth/login`, `POST /leads` with API key) |
| Prisma models / enums | 10 models, 5 enums |
| Roles / permissions | 4 roles, 34 permissions |
| Cron jobs, queues, e-mail/SMS senders | **None** (no mailer or SMS dependency in `package.json`) |
| External systems | AWS S3 (upload, delete, presign, HEAD), Ghostscript `gs` binary, `sharp` (WebP) |

## 2. Route inventory

All paths are prefixed with `/v1`. "Perm" is the `@Permissions` value; every route except the two public ones needs a valid JWT. Target module follows `docs/migration/plan.md` section 3.

### Auth (target: `identity`)

| # | Route | Perm / guard | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 1 | `POST /auth/login` | Public | Email lower-cased; bcrypt compare; wrong email or password both give 401 "Invalid credentials". JWT `{sub,email,role}` signed with `JWT_TOKEN` secret, **expires 1 day**. Token is also **pushed to `User.tokens[]`** in the database. Returns `{ user:{id,name,email,role,hospitalId}, access_token }`. | Keep. Ask Q3. |
| 2 | `POST /auth/register` | `USER_CREATE` (admins only) | Body: email, password (min 6), name, role in {ADMIN,HOSPITAL,HOSPITAL_MANAGER}. 400 "Email already in use". bcrypt cost 10. **Returns a login token for the newly created user** (not for the caller). No hospital fields, so it can create a manager with no hospital. | Ask Q4 (duplicate of #3). |
| 3 | `GET /` (`/v1`) | JWT only | Returns a hello string. Behind the global JWT guard, so it is not usable as a health check. | Drop. Add `/actuator/health` (Q12). |

### Users (target: `identity`, hospital parts to `hospitals`)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 4 | `POST /users` | `USER_CREATE` | Role in {ADMIN,HOSPITAL,HOSPITAL_MANAGER}. `hospitalId` required for HOSPITAL_MANAGER; `rateListFileNames` (array, may be empty) required for HOSPITAL. 400 "Manager already exists for this hospital" (one manager per hospital, checked only here). 400 "Email already in use". Response has no token. | Keep |
| 5 | `GET /users/dropdown` | `USER_DROPDOWN_LIST` | Filters `search` (name contains, case-insensitive) and `role`. **Takes the 20 newest first, then removes SUPER_ADMIN**, so a page can have fewer than 20. Returns `{id,name,role}`. | Keep, replicate order |
| 6 | `GET /users` | `USER_LIST` | Paginated `{total,data}`. Filters name, email (contains, insensitive), role. Each HOSPITAL row gets `rateListUrls` (presigned S3 URLs, 3 h); others get `[]`. Includes `hospital:{id,name}`. | Keep |
| 7 | `GET /users/:id` | `USER_READ` (**all four roles have it**) | Returns profile fields plus `profileFileName`, `profileUrl`, `rateListUrls`. **Any logged-in user can read any user by id** (no ownership check). 404 via `findUniqueOrThrow`. | Fix (Q6) |
| 8 | `PATCH /users/:id` | `USER_UPDATE` | Admins can edit anyone **except SUPER_ADMIN** (400 "SUPERADMIN role can't be modified!"). HOSPITAL/MANAGER may edit only themselves (403 otherwise) and their `role` and `hospitalId` are silently dropped. **`email` and `password` are ignored**, so there is no way to change a password. `rateListFileNames` replaced when provided. | Keep; password change is an extra (Q7) |
| 9 | `DELETE /users/:id` | `USER_DELETE` | Blocks SUPER_ADMIN. Hard delete; cascades to managers and notifications; patients of that hospital get `hospitalUserId=null`. Deletes profile and rate-list files from S3 afterwards (S3 errors are logged and ignored). Unknown id gives a 500 (null dereference), not 404. | Keep; fix 404 |

### Patients (target: `claims`)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 10 | `POST /patients` | `PATIENT_CREATE` | name (min 3), age (int), optional fileName/url. Hospital = caller (HOSPITAL), caller's `hospitalId` (MANAGER, else 400), or required `hospitalId` in body (admins, else 400). | Keep |
| 11 | `GET /patients/dropdown` | `PATIENT_LIST` | `search` filter; admins may pass `hospitalId`. Newest 20. Returns `{id,name,hospital:{name}}`. For an admin with no `hospitalId` the filter is absent (all hospitals). | Keep |
| 12 | `GET /patients` | `PATIENT_LIST` | Paginated. Filters name, age, hospitalId (admins). Each row adds `claimCount`, `singleClaimRefNumber` (only when exactly 1 claim), `isClaimStatusDraft` (only when exactly 1 claim and it is DRAFT); the claims array itself is removed. | Keep |
| 13 | `GET /patients/:id` | `PATIENT_READ` | Scoped to the caller's hospital; admins unscoped. 404 when not found. | Keep |
| 14 | `PATCH /patients/:id` | `PATIENT_UPDATE` | Same scoping. `hospitalId` is allowed in the DTO but not applied to an update (the field name does not match Prisma), so it is ignored or errors; check in golden replay. | Keep |
| 15 | `DELETE /patients/:id` | `PATIENT_DELETE` | 400 "Cannot delete patient with existing claims". Deletes the patient's S3 file afterwards (an S3 failure here is **not** caught and returns 500 after the row is gone). | Keep |

### Claims (target: `claims`)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 16 | `POST /claims` | `CLAIM_CREATE` | Needs a SUPER_ADMIN to exist (400 "No SuperAdmin found!"). Patient must belong to caller's hospital (400 "Invalid patient ID"). **Ref number `CLM-00001` generated from the newest claim's number + 1** (not atomic). If `status` is SETTLED sets `settlementDate` and `updatedSettlementDate`. `assignedTo` in body is ignored. Creates documents (400 if none created, so `documents` must be a non-empty array in practice). Writes: system comment + activity + notification to the creator, notification + activity to SUPER_ADMIN, same for "uploaded N document(s)", and an extra "marked pre-auth as done" entry when `isPreAuth`. Not in a transaction. Returns `{id,refNumber,doctorName,tpaName,insuranceCompany,documents:[{id,insuranceRequestId,fileName,type}]}`. | Keep; Q1 (ref numbers), Q2 (transaction) |
| 17 | `GET /claims` | `CLAIM_LIST` | Paginated `{total,data}`. Filters: refNumber/patientName/hospitalName are **OR-ed** together (contains, insensitive); doctorName, insuranceCompany, tpaName, assigneeName ANDed; `status` multi (repeat or comma list); createdFrom/createdTo. Sort by any `sortBy` field (default createdAt desc). Each row includes patient (id,name,hospital with `rateListUrls`) and assignee. Scope: HOSPITAL = own, MANAGER = their hospital, admins = all. **Manager with no hospitalId is not blocked here (filter is dropped, so every claim matches).** | Keep; Fix scope gap (Q5) |
| 18 | `GET /claims/:refNumber` | `CLAIM_READ` | Full detail: patient, hospital + `rateListUrls`, assignee, claim documents (only those not linked to a query or enhancement) with 3 h presigned `url`, top-level queries, enhancements with their own documents and nested `queries`. Same scoping and same manager gap. 404 via `findUniqueOrThrow`. | Keep; Fix scope gap (Q5) |
| 19 | `PATCH /claims/assign/:refNumber` | `CLAIM_ASSIGN` (admins) | Sets assignee (400 if body missing; unknown assignee id gives a Prisma error). Writes system comment + notification to the hospital and a notification to the assignee. Returns `{id,refNumber,assignedTo}`. Note the route must be matched before `:refNumber`. | Keep |
| 20 | `PATCH /claims/:refNumber` | `CLAIM_UPDATE` | All create fields optional. `isBasicClaimUpdate=true` skips the assignee requirement (uses SUPER_ADMIN as notified user); otherwise 400 "Assign User first!" if unassigned. Status can change to **any** value (no state machine). SETTLED sets `settlementDate` if not sent, always bumps `updatedSettlementDate`. Logs activity "updated claim". Notifies on status change and on `isPreAuth` change (assignee gets comment, hospital gets notification). Documents: items without `id` are created; items with `id` must belong to this claim (400 "Invalid document ID") and have fileName/type/remark updated. Returns same shape as create; `documents` only when sent. | Keep |
| 21 | `DELETE /claims/:refNumber` | `CLAIM_DELETE_DRAFT` | Only DRAFT claims in the caller's scope (400 otherwise). Deletes documents and claim in one transaction, then S3 files (errors logged only). Claims with queries or enhancements fail on the foreign key (Restrict) with a 500. Hard delete. | Keep; Q10 |

### Enhancements and queries (target: `claims`)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 22 | `POST /enhancements` | `ENHANCEMENT_CREATE` | `status` must be omitted on create (400). `numberOfDays` int. Claim must be in caller's scope. Notifies hospital (comment+notification) and assignee, again for the uploaded documents. Documents required non-empty (400). | Keep |
| 23 | `PATCH /enhancements/:id` | `ENHANCEMENT_UPDATE` | Status limited to SENT_TO_TPA, QUERIED, APPROVED, DENIED. Status change notifies assignee (comment) and hospital (notification). Same document create/update rules as claims. Activity log written. | Keep |
| 24 | `POST /queries` | `QUERY_CREATE` | 400 if `resolvedRemarks` or `isResolved` sent. Optional `enhancementId` must belong to the same claim. Same notification pattern as enhancements. Documents required non-empty. | Keep |
| 25 | `PATCH /queries/:id` | `QUERY_UPDATE` | When `isResolved` is true notifies hospital and assignee. Same document rules. Activity log target type is written as "Enhancement" even for queries (copy-paste in code). | Keep; replicate the label (Q9) |

### Comments (target: `notifications`)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 26 | `POST /comments` | `COMMENT_CREATE` | Types NOTE, QUERY, TPA_REPLY, HOSPITAL_NOTE (SYSTEM only created internally). Hospital id is derived from the caller (admins must send `hospitalId`, HOSPITAL role cannot send HOSPITAL_NOTE or `hospitalId`). HOSPITAL_NOTE cannot carry `insuranceRequestId`; other types require a valid claim. `isRead` is false for all four roles when a claim is given. | Keep |
| 27 | `GET /comments` | `COMMENT_LIST` | **Returns a bare array**, not `{total,data}`. Cursor pagination (`cursor` + `take`, newest first). HOSPITAL must send `insuranceRequestId`. Admins' `hospitalId` query means manager chat (forces type HOSPITAL_NOTE). **Side effect on GET**: for HOSPITAL_MANAGER, all unread comments of their hospital created by others are marked read. | Keep |
| 28 | `PATCH /comments/markRead/:hospitalId` | `COMMENT_MARK_READ` (admins) | Marks all unread comments of that hospital (not by caller) read; 400 "Invalid HospitalID!". Returns Prisma `{count}`. | Keep |
| 29 | `GET /comments/manager_chats_unReadCount` | `COMMENT_MANAGER_CHAT_UNREAD_COUNT` | Unread HOSPITAL_NOTE count (manager: own hospital; admins: all). Returns `{count}`. | Keep |
| 30 | `GET /comments/list_manager_comments` | `COMMENT_MANAGER_LIST` | Raw SQL: latest HOSPITAL_NOTE per hospital with `hospitalName`, `creatorName`, `profileUrl`, `unreadCount`, sorted newest first. Returns bare array. | Keep (native query) |
| 31 | `PATCH /comments/mark_read` | **none** (any logged-in user) | Body `{insuranceRequestId}`; admins mark hospital-authored comments read, hospital roles mark admin-authored. Returns `{updatedCount}`. | Keep; add permission (Q6) |

### Notifications (target: `notifications`)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 32 | `GET /notifications` | `NOTIFICATION_READ_LIST` | Caller's own only. Filter `isRead` ('true'/'false'). `skip`/`take` are **not applied** (the controller drops them), so all rows come back. `total` is the **unread count**, not the row count. | Keep exactly (Q8) |
| 33 | `PATCH /notifications` | `NOTIFICATION_MARK_READ` | `{markAllRead:true}` or `{markAllRead:false, batchRead:[uuid v4,...]}` (non-empty). Returns `{count}`. | Keep; note UUID v4 check (Q11) |

### Dashboard (target: `claims`, read-only)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 34 | `GET /dashboard?fromDate&toDate[&hospitalUserId]` | `DASHBOARD_READ` | Admins: `{monthlyClaims,totalSettlements,totalPatients,percentageSettled,percentageEnhancement,percentagePending,threeMonths,sixMonths,nineMonths,oneYear}`. Percentages are strings with 2 decimals ("0.00" when no claims). The month buckets count HOSPITAL users created within N months before `toDate` (cumulative, not per period). Hospital/manager: `{activeClaims,totalPatients,averageSettlementPercentage,percentage*,totalClaims,claimsByTPA,claimsByInsuranceCompany}`; active excludes DRAFT, DENIED, SETTLED; average uses `parseFloat` of the string money fields and skips unparsable or zero quotes. A date-only `toDate` is midnight UTC, so that day is excluded. | Keep (port formulas exactly) |

### Files and documents (target: `documents`)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 35 | `POST /file/upload` (multipart `file`, `folder`) | `FILE_SINGLE_UPLOAD` | `folder` in {profiles, claims, hospitals} else 400. MIME allow-list: jpeg, jpg, png, webp, pdf, xls, xlsx (client-declared type; no content sniffing, no virus scan). Max 10 MB (exactly 10 MB accepted; over gives 413). Key `folder/<sanitised name up to 50 chars>_<uuid><ext>`. **Images re-encoded to WebP (quality 85) and stored with `.webp`**; **PDFs compressed with Ghostscript** (`/screen`, 60 s timeout, max 2 at once, falls back to the original on error). S3 object metadata `owner-scope` = hospital id or `admin`. Returns `{key}` plus public `url` only for `profiles/`. | Keep; Q13 (gs), Q14 (public profiles) |
| 36 | `POST /file/bulkUpload` (multipart `files`, `folder`) | `FILE_BULK_UPLOAD` | 1 to 6 files, same rules; all-or-nothing validation before storing. Returns array of `{key,url?}`. | Keep |
| 37 | `GET /file/download-url?key=` | `CLAIM_READ` | Key must be a Document on a claim the caller can see, else 404. Returns `{url,fileName}`; URL valid 300 s with `Content-Disposition: attachment` and the original name (uuid suffix removed). | Keep |
| 38 | `DELETE /file/bulkDelete` | `FILE_SINGLE_UPLOAD` | 1 to 10 unique keys. Non-admins: allowed only if the object's `owner-scope` tag matches their hospital or the key is referenced by their documents, patient or user record (403 otherwise). Deletes from S3 **and deletes matching `Document` rows by file name**. Returns the raw S3 `DeleteObjects` result. | Keep; response shape is AWS-specific (Q15) |
| - | `DocumentsController` | JWT | Empty controller, no routes. | Drop |

### Leads (target: `leads`)

| # | Route | Perm | Behaviour to preserve | Proposal |
|---|---|---|---|---|
| 39 | `POST /leads` | Public + `x-leads-key` | Constant-time key compare; 503 "Lead intake is not configured" if `LEADS_API_KEY` is empty; 401 on a wrong key. Fields trimmed; name 2-100, hospital 2-150, phone regex `^[+\d][\d\s-]{7,}$` max 20, optional email/city/volume/message. Saves lead and creates one notification per SUPER_ADMIN/ADMIN in a transaction. Returns `{id}` with 201. No rate limit. | Keep (pilot module) |
| 40 | `GET /leads` | `LEAD_LIST` | Paginated; `status`; `search` across name/hospital/phone/email; `sortBy` limited to createdAt, updatedAt, name, hospital, status. | Keep |
| 41 | `PATCH /leads/:id` | `LEAD_UPDATE` | `{status}` in NEW, CONTACTED, CONVERTED, CLOSED. `:id` must be a UUID (400 otherwise). Unknown id gives 404 via the filter. | Keep |

## 3. Cross-cutting behaviour (the "invisible API")

| Area | Today | Notes for the Java port |
|---|---|---|
| Global prefix | `/v1`; Swagger UI at `/api-docs` (no prefix, no auth) | Keep `/v1`. Decide whether Swagger stays public in production (Q12). |
| Auth pipeline | 3 global guards in order: JWT (skips `@Public`), roles guard (decorator exists but **no route uses `@Roles`**), permissions guard (every role gets a fixed permission list from `role-permissions.ts`) | Port as method-level `@PreAuthorize`/custom permission check driven by the same table. |
| JWT validation | Signature + expiry, then loads the user and requires the raw token to be in `User.tokens[]` (so deleting a user or clearing tokens revokes access). Request user = `{userId,email,name,role,hospitalId (managers only)}`. | See Q3. |
| Validation | `whitelist:true, forbidNonWhitelisted:true`: unknown body properties give **400**; implicit type conversion for query params | Reproduce unknown-field rejection in Jackson 3 / Bean Validation. |
| Error body | Nest default `{statusCode, message (string or array), error}`. Prisma errors: not found 404 `{statusCode,message:"Record not found",error:"NotFoundError",path}`; unique 409 `{...,"ConflictError",path}`; every other DB error 500 with `error` = raw exception message. Missing JWT: 401 message from passport. | Write the exact bodies into `docs/api-conventions.md` and the contract tests. The 500 body leaks DB text; propose to stop that (Q8). |
| Pagination | Query `skip` (>=0, default 0), `take` (-50..50, default 10; **0 passes because of the `ValidateIf` trick**, negative values page backwards), `sortBy` any string (default createdAt), `sortOrder` asc/desc, `cursor` only used by comments. Response `{total,data}` (exceptions: comments are a bare array; notifications ignore skip/take). | Keep, but an unknown `sortBy` currently causes a 500; propose 400. |
| IDs | Prisma `uuid()` (v4 strings). Notification batch ids are validated as v4. | See Q11. |
| Dates | Prisma `DateTime`, stored as `timestamp(3)` without zone (UTC) and returned as `2026-01-31T10:00:00.000Z`. Several claim date fields (`settlementDate`, `updatedSettlementDate`) arrive as plain strings. | Output stays UTC with `Z`, not `+05:30` (Q16). |
| Nulls | Prisma returns `null` for empty columns and omits `undefined`. Responses of `GET`/`PATCH` echo whole entities. | Include nulls in Jackson; the contract must list every column. |
| Money | All amounts are `String?` (no validation, free text). | See decision 4 in the plan and Q17. |
| CORS | Allow-list from `ALLOWED_ORIGINS`; requests with no Origin allowed; other origins get an error (500). | Replicate allow-list, return 403. |
| Env | `DB_*`, `DATABASE_URL`, `JWT_TOKEN`, `ALLOWED_ORIGINS`, `ENABLE_FILE_UPLOAD`, `AWS_*` (static access keys), `LEADS_API_KEY`, `SKIP_SEED`, `SKIP_DB_SETUP`, `PORT`. Startup aborts when invalid. | Move AWS to an instance/task role (no keys in config). |
| Deploy | CodeDeploy to EC2, `start.sh` does `npm ci`, build, `prisma migrate deploy`, seed, then `pm2` | Replaced by the Docker/Flyway pipeline in the plan. |
| Seed | If the User table is empty: SUPER_ADMIN, ADMIN and one HOSPITAL (plus a patient) from env vars; passwords are inserted **as given** so the env value must already be a bcrypt hash | Flyway reference data + dev seeder. Production SUPER_ADMIN must exist (claim creation depends on it). |
| Background work | None. All notifications are rows in `Notification`; nothing is sent by e-mail, SMS or push. | The outbox is not needed for parity. |

## 4. Side-effect map (who is told what)

`Notification` = row for a user; `Comment` = SYSTEM comment in the claim chat; `Activity` = `ActivityLog` row.

| Event | Comment (SYSTEM, read) | Notification to | Activity |
|---|---|---|---|
| Claim created | to claim hospital | creator; SUPER_ADMIN (first one found) | yes |
| Claim documents uploaded at create | hospital | creator; SUPER_ADMIN | yes |
| Pre-auth marked at create | hospital | SUPER_ADMIN | yes |
| Claim assigned | hospital | hospital; assignee | yes |
| Claim updated | none | none | yes ("updated claim") |
| Claim status or pre-auth flag changed | hospital | assignee; hospital | yes |
| Claim documents added or modified | hospital | assignee; hospital | yes |
| Enhancement or query created | hospital | hospital; assignee | yes |
| Enhancement or query documents added or modified | hospital | assignee; hospital | yes |
| Enhancement status changed, query resolved | hospital | the other party | yes |
| Lead created | none | every SUPER_ADMIN and ADMIN | no |

`logInsuranceRequestChange` writes comment + activity in a transaction, then the notification separately. `logInsuranceRequestNotification` writes notification then activity, not transactional. The comment's `hospitalId` is the claim's hospital; `creator` is the actor.

## 5. Permission matrix (from `role-permissions.ts`)

| Permission group | SUPER_ADMIN | ADMIN | HOSPITAL | HOSPITAL_MANAGER |
|---|---|---|---|---|
| USER create / list / dropdown / delete | yes | yes | no | no |
| USER read / update | yes | yes | yes | yes |
| PATIENT (all 6) | yes | yes | yes | yes |
| CLAIM create/read/list/update/delete-draft | yes | yes | yes | yes |
| CLAIM assign | yes | yes | no | no |
| FILE single + bulk upload | yes | yes | yes | yes |
| COMMENT create / list | yes | yes | yes | yes |
| COMMENT mark-read, manager list | yes | yes | no | no |
| COMMENT manager unread count | yes | yes | no | yes |
| DASHBOARD read | yes | yes | yes | yes |
| ENHANCEMENT / QUERY create + update | yes | yes | yes | yes |
| NOTIFICATION list + mark read | yes | yes | yes | yes |
| LEAD list + update | yes | yes | no | no |

Hospital scope rule: HOSPITAL = own user id, HOSPITAL_MANAGER = their `hospitalId` (403 "No hospital assigned" when missing), admins = unrestricted.

## 6. Data model inventory

Target schema per module, columns renamed to snake_case in V2. All `DateTime` are `timestamp(3)` (UTC) today.

| Prisma model | Target module / schema | Rows hold | Migration notes |
|---|---|---|---|
| `User` | `identity.users` (hospital rows also feed `hospitals.hospitals`) | All four roles in one table. A HOSPITAL user **is** the hospital (`hospitalName`, `address`, `rateListFileNames[]`, `rateListUrl`). A MANAGER points to it via `hospitalId`. `tokens text[]` holds issued JWTs. `email` unique. | Create `hospitals` with the same ids as the HOSPITAL users. Keep `users.hospital_id`. Decide the fate of `tokens[]` (Q3). `rateListUrl` and `profileUrl` appear unused or stale; confirm. Self FK cascades deletes of managers. |
| `Patient` | `claims.patients` | name, age, optional file, `hospitalUserId` (nullable, FK set null) | Cross-module FK to users must become an id-only column. |
| `InsuranceRequest` (route `/claims`) | `claims.claims` | `refNumber` unique, patient, assignee, doctor/TPA/company, 9-value status, ~12 string money/summary fields, admission/discharge/settlement dates | Strings to `numeric(14,2)` where numeric; report non-numeric values first. Status enum to varchar + check (9 values). |
| `Enhancement` | `claims.enhancements` | claim FK (restrict), days, status, summaries | Status reuses `ClaimStatus`. |
| `Query` | `claims.queries` | claim FK (restrict), optional enhancement FK, notes, `isResolved` | Table named `Query`: avoid reserved-word clashes in JPA. |
| `Document` | `documents.documents` | `fileName` = S3 key, `type` (13 values), remark, uploader; **three optional owners**: claim, enhancement, query | Cross-module links become `owner_type` + `owner_id`; today claim id is also set on enhancement/query documents (needed for the claim-detail filtering rules). Keep all three ids until the contract allows change. |
| `Comment` | `notifications.comments` | text, type (5 values), claim (set null), hospital (set null), creator (set null), `isRead`, `fileUrl` | Raw SQL uses quoted camelCase column names; rewrite after rename. |
| `Notification` | `notifications.notifications` | user (cascade), message, `isRead` | No link to a claim; message text is the only content. |
| `ActivityLog` | `audit.activity_log` | userId, action text, targetType, targetId, timestamp; **no foreign keys and no read API** | Keep append-only. Candidate for partitioning later. |
| `Lead` | `leads.leads` | contact fields, `source`, status, index on (status, createdAt) | Straight copy. |

Enums: `Role` (4), `ClaimStatus` (9), `DocumentType` (13), `CommentType` (5), `LeadStatus` (4).

## 7. Existing automated tests (behaviour sources)

`test/security.e2e-spec.ts` (about 60 cases: register, self-promotion, cross-hospital claims, enhancements, queries, upload limits and tags), `test/leads.e2e-spec.ts`, `src/leads/leads.spec.ts`, `src/users/users.controller.spec.ts`, `src/file/file.service.spec.ts`, utility specs for compress, access and file names. These are the cheapest source of "tests written from the requirement": port their cases to RestAssured before writing the Java code. They also show the intended security behaviour, which is stricter than a few of the controllers (see Q5).

## 8. Known oddities and defects (proposed handling)

| # | Finding | Handling |
|---|---|---|
| D1 | Ref number race: two concurrent creates can pick the same number; the second fails with 409 | Replace with a DB sequence seeded from the current max; same `CLM-00005` format. Ask Q1. |
| D2 | Claim create/update writes claim, documents, comments, notifications as separate statements; a failure midway leaves partial data | Fix: one transaction per request. Ask Q2. |
| D3 | `GET /claims` and `GET /claims/:refNumber` for a MANAGER without `hospitalId` match every hospital's claims | Fix (fail closed, as `getHospitalScope` does elsewhere). Ask Q5. |
| D4 | `GET /users/:id` and `PATCH /comments/mark_read` lack ownership/permission checks | Fix. Ask Q6. |
| D5 | 500 responses expose raw Prisma messages; unknown `sortBy` gives 500; unknown user id on delete gives 500 | Fix to 400/404 with a clean body. |
| D6 | `GET /notifications` ignores `skip`/`take`; `total` means unread | Replicate (the frontend depends on it). |
| D7 | `take=0` accepted, negative `take` pages backwards | Replicate or tighten; low risk (Q8). |
| D8 | Activity target type "Enhancement" logged for queries | Replicate to keep audit rows consistent. |
| D9 | Token list `User.tokens[]` grows without limit; no logout; DB read on every request | Ask Q3. |
| D10 | Hard delete of DRAFT claims, users, patients; conflicts with the "no hard delete" rule in the architect standards | Replicate now; extras list. |
| D11 | Uploads trust the client MIME type; no virus scan; Ghostscript must exist on the host | Replicate; virus scan is a Phase 1 extra (Q13). |
| D12 | Deleting a hospital user sets its patients' `hospitalUserId` to null, after which claim reads throw (`patient.hospital.id` on null) | Document; consider blocking the delete (extras). |
| D13 | `PATCH /users/:id` cannot change email or password; `forgotPassword` is commented out | Extras. |
| D14 | AWS static keys in env | Replace with an instance role. |

## 9. Questions for review (need your answer or the product lead's)

| # | Question | My recommendation |
|---|---|---|
| Q1 | Ref numbers: keep `CLM-00001` format but generate from a database sequence (gaps possible if a create fails)? | Yes, seed the sequence from the current max. |
| Q2 | Make claim/enhancement/query create and update **atomic** (all-or-nothing)? It changes behaviour only when something fails. | Yes. |
| Q3 | Sessions: keep 1-day tokens with a stored allow-list (needed so existing logins survive cut-over), or accept that everyone logs in again at cut-over and move to the 15-minute access + refresh design of ADR-006 later? Also clean old tokens. | Keep the 1-day contract for Phase 1: new `user_tokens` table with expiry cleanup, same JWT secret and HS256 so current tokens keep working. Needs a decision on carrying the secret over. |
| Q4 | `POST /auth/register` duplicates `POST /users` (and returns a token for the new user). Keep both? | Keep for FE compatibility; confirm whether the FE calls it. |
| Q5 | Fix the manager-with-no-hospital gap on claim list/detail (D3) in this migration? | Yes; it is a security fix and the existing e2e tests already expect fail-closed behaviour. |
| Q6 | Fix D4 (`GET /users/:id` readable by any user; `mark_read` with no permission)? Hospital users would only read themselves and their hospital. | Yes, after checking how the FE uses these calls. |
| Q7 | Password change / reset, email change: out of scope for Phase 1 parity (extras list)? | Yes. |
| Q8 | Replicate quirks D6/D7 exactly (notifications ignore paging, `take=0`), and stop leaking DB messages in 500 bodies? | Replicate paging quirks, clean the 500 body. |
| Q9 | Replicate the "Enhancement" target type for query activity rows (D8)? | Yes. |
| Q10 | DRAFT claim with enhancements/queries currently fails with a 500. Return a clear 400, or cascade-delete them? | 400 with a message; no new deletes. |
| Q11 | New ids: ADR-015 says UUIDv7 for new rows, but `PATCH /notifications` validates ids as **UUID v4**. Keep v4 generation for Phase 1, or relax that validation? | Generate v4 in Phase 1, move to v7 with a contract version later. |
| Q12 | Health endpoint and Swagger: `/v1` needs a JWT today, so what do the load balancer and CodeDeploy check now? Add `/actuator/health` (unauthenticated) and is Swagger UI to stay public in production? | Add the actuator endpoint; make Swagger non-public in prod. |
| Q13 | Ghostscript PDF compression: keep (install `gs` in the container) or replace with a Java library, accepting different output sizes? | Keep `gs` in the image for exact parity; revisit later. |
| Q14 | `profiles/` objects return a public S3 URL, so those objects must be publicly readable (or the bucket policy allows it). Confirm and keep that on the new bucket. | Confirm with whoever owns the bucket. |
| Q15 | `DELETE /file/bulkDelete` returns the raw AWS response; keep that shape (FE may ignore it)? | Check FE usage; keep until confirmed. |
| Q16 | Date output: parity means UTC `...Z` with milliseconds, but the architect docs say ISO 8601 with +05:30 (FR-D-03). Parity wins for Phase 1? | Yes; switch with the next contract version. |
| Q17 | Money strings: today any text is accepted ("85,000", "n/a"). Converting to numeric needs a cleaning rule. After the data-quality report, reject bad values on write, or store as before? | Run the report first, then decide. |
| Q18 | Is the **production** database the one to snapshot for the golden dataset, and who can provide an anonymised copy? Is there a staging copy of the FE I can record HAR files from? | Needed before Stage 1 can finish. |
| Q19 | Which FE (Vercel) routes use `auth/register`, `file/bulkDelete`, `comments/mark_read`, `patients/dropdown`? Drop anything unused? | Share the FE repo or the API call list. |

## 10. Stage 1 steps still open

1. Product-lead sign-off on the Keep / Drop / Change column and Q1-Q19.
2. Export Swagger JSON from the running PoC into `contracts/openapi.yaml` (needs Node and a Postgres database; Docker is installed).
3. Anonymised DB copy and HAR capture of the current FE against all 41 routes (including error cases).
4. Export this inventory to `inventory.xlsx` if the team wants the sheet format the migration guide names.

## 11. Decisions log (1 Dec 2026)

Decided by the product owner in chat. "Suggested" means my recommendation in section 9 was accepted as written.

| Q | Decision |
|---|---|
| Q1 | Suggested: `CLM-nnnnn` from a database sequence seeded from the current maximum. |
| Q2 | Decided (2 Dec 2026): yes. One database transaction per request for claim, enhancement and query create and update, with input checked up front. |
| Q3 | Suggested: keep 1-day tokens with a stored allow-list and cleanup. Moot if no production data is carried over (see Q18 below). |
| Q4 | Suggested: keep `POST /auth/register`. Note: the frontend does not call it. |
| Q5 | Suggested: fix the manager-without-hospital leak on claim list and detail (fail closed). |
| Q6 | Suggested: fix `GET /users/:id` (hospital users see only themselves and their hospital) and add a permission to `PATCH /comments/mark_read`. The frontend uses `/users/:id` for the profile page, so self-read must keep working. |
| Q7 | Suggested: password change, email change and reset go on the extras list. |
| Q8 | Suggested: replicate the paging quirks; stop returning raw database messages in 500 bodies. Details sent in chat. |
| Q9 | Decided: replicate the "Enhancement" label for query activity rows. Relabel goes on the extras list. |
| Q10 | Decided: no DRAFT gate in the backend for parity (the frontend blocks it). Deleting a DRAFT claim that has enhancements or queries returns a clean 409 instead of a 500. A server-side DRAFT rule goes on the extras list. |
| Q11 | Suggested: keep UUID v4 for new rows in Phase 1. ADR-015 to be amended. |
| Q12 | Suggested: add an unauthenticated health endpoint; Swagger UI is not public in production. |
| Q13 | `gs` kept only if it works without a Java-side package; otherwise compress PDFs in Java later. Decision: install Ghostscript in the container image and call it as today. |
| Q14 | Keep public profile image URLs. |
| Q15 | The frontend ignores the response, so `DELETE /file/bulkDelete` returns `{ "deletedFiles": [keys] }` instead of the raw AWS result. |
| Q16 | Suggested: UTC with `Z` for Phase 1; `+05:30` with a later contract version. |
| Q17 | Suggested: run the data-quality report first, then decide. With no production data copied, rule for new data: keep free-text strings in the API for Phase 1 and validate later. |
| Q18 | Decided: no production data is moved. The schema plus the PoC seed build every environment, and the golden dataset is recorded against that. AWS services stay as they are (S3 and the rest) behind replaceable adapters, see `docs/architecture/patterns.md`. |
| Q19 | Frontend endpoint list received. See section 12. |

## 12. Frontend call list compared with the backend

The frontend (`services/*.ts`) calls 38 distinct endpoints by my count (the list says 41; the difference is probably in how repeated calls were counted).

| Check | Result |
|---|---|
| Called by the frontend and present in the backend | 36 |
| Called by the frontend but **missing in the backend** | `GET /enhancements`, `GET /file/upload` (both return 404 today) |
| In the backend but never called by this frontend | `POST /auth/register`, `GET /v1`, `POST/GET/PATCH /leads` (the website and a future admin screen use these) |
| Path style | The frontend uses `/claims/:id` for detail, update, delete and assign, but the backend takes `:refNumber`. Confirmed 2 Dec 2026: the backend takes the claim reference (`CLM-00001`), not the row id. The contract keeps the parameter named `refNumber`. |

Consequences: the two missing calls are dead code or planned features, so they are **not** built (confirm below). `register` stays only because you chose to keep it.

## 13. Findings from running the PoC (2 Dec 2026)

The PoC was built and run locally (Node 22, Postgres 16 container, all 17 Prisma migrations applied, seed run with generated test credentials). Its Swagger JSON was exported to `contracts/openapi.poc-export.json` (untouched) and a draft `contracts/openapi.yaml`.

| Finding | Impact |
|---|---|
| The export lists exactly **41 operations**, matching this inventory | Route count confirmed |
| `POST /auth/login` really answers **201**, but Swagger documents 200 | The contract must follow real behaviour; the golden replay will catch such differences |
| `PATCH /enhancements/:id` and `PATCH /queries/:id` are documented as 201 | Likely real (Nest default is 200 for PATCH only when set); verify in golden traffic |
| Most GET routes have **no response schema** in Swagger | Response shapes must be written from recorded responses, not from the export |
| Login response user object has `id, name, email, role, hospitalId` | Matches the inventory |
| Seed ran with test users only; the seeded hospital is named "Larisha Hospital" | Golden traffic is recorded against seed data plus records created through the API |

## 14. Golden traffic and contract (2 Dec 2026)

- `test/golden/record.mjs` recorded 246 calls (all 40 operations plus error cases) from the PoC into `test/golden/recordings/`.
- `contracts/openapi.yaml` now has real status codes (login 201, bulk upload 201) and response schemas inferred from those recordings; Spectral reports 0 errors. Generated by `test/golden/tools/build-openapi.mjs`. Inferred schemas are inline per operation (`<operationId>Response`); optional fields seen null are marked nullable. A human review is still needed for enums and fields that never appeared in the recorded data.
- **Decision (2 Dec):** an enhancement created on a claim with no assignee returns 500 in the PoC (the notification create has no recipient to connect). Java does **not** replicate this: the enhancement is created and the notification step is skipped when nobody is assigned (the same fix applies to other notification calls on unassigned claims). Recorded as D15 below.
- New PoC behaviours found: date-only `dateOfAdmission` / `settlementDate` give a 500 (Java: accept both, see D16); `bulkUpload` returns 201.

| # | Defect | Handling |
|---|---|---|
| D15 | Enhancement or notification on an unassigned claim fails with 500 | Fix in Java (decided 2 Dec) |
| D16 | Date-only strings cause 500 | Fix in Java (decided 2 Dec): accept date-only (midnight Asia/Kolkata, FR-D-03) and full ISO 8601 with Z or an offset; unparsable gives 400 with a message. Output stays UTC Z for Phase 1; +05:30 output is an extras item. |
