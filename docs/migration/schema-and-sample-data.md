# Java schema with sample data

Tables come from `backend/src/main/resources/db/migration/V1` to `V6`. Sample rows are in `tools/data-import/sample/java-sample-data.sql` (the PoC-shaped input is `sample-data.sql`; the import tool turns one into the other). Ids are shortened here as `11..`, `22..`; the files use full UUIDs.

## Ownership
| Schema | Owner module | Tables |
|---|---|---|
| `identity` | identity | `app_user` |
| `hospitals` | hospitals | `hospital`, `patient` |
| `claims` | claims | `claim`, `enhancement`, `query`, `document` |
| `comms` | comms | `comment`, `notification` |
| `audit` | audit | `activity_log` |
| `leads` | leads | `lead` |
| `platform` | shared kernel | none (V1's `system_event` was dropped in V6) |

## Relationships
`app_user.hospital_id` → `hospital` (managers; delete cascades) · `patient.hospital_id` → `hospital` · `claim.patient_id` → `patient` · `claim.hospital_id` → `hospital` · `claim.assigned_to` → `app_user` · `enhancement.claim_id`, `query.claim_id` → `claim` · `query.enhancement_id` → `enhancement` · `document.claim_id / enhancement_id / query_id` → their owners (set null on delete) · `comment.claim_id` → `claim` · `notification.user_id` → `app_user` (cascade). `activity_log` has no foreign keys. A hospital's login and its `hospital` row share one id, and V7 keeps them together: the hospital login's `hospital_id` is its own id, so deleting the hospital deletes the login and its managers (existing cascade), and deleting the login deletes the hospital (second foreign key). Insert the hospital row before its login.

## Sample rows
**hospitals.hospital**
| id | name | rate_list_file_names |
|---|---|---|
| 33.. | City Care Hospital | {rates1.pdf, rates2.pdf} |

**identity.app_user** (password hash and timestamps not shown)
| id | email | name | role | hospital_id |
|---|---|---|---|---|
| 11.. | super@example.test | Super Admin | SUPER_ADMIN | |
| 22.. | admin@example.test | Admin | ADMIN | |
| 33.. | city@example.test | City Care Login | HOSPITAL | |
| 44.. | mgr@example.test | City Manager | HOSPITAL_MANAGER | 33.. |

**hospitals.patient**
| id | name | age | hospital_id |
|---|---|---|---|
| 55.. | Asha Rao | 54 | 33.. |
| 66.. | Ravi Kumar | 61 | |

**claims.claim** (the PoC text `1,50,000`, `₹ 1,20,000/-` became numbers; `about 2 lakh` became null and is in the import report)
| ref_number | patient | hospital_id | status | assigned_to | total_bill | settlement_amount | tds | provisional_amount |
|---|---|---|---|---|---|---|---|---|
| CLM-00001 | 55.. | 33.. | SETTLED | 22.. | 150000.00 | 120000.00 | 2500.00 | |
| CLM-00002 | 66.. | | PENDING | | | | | |

**claims.enhancement** `99..` claim CLM-00001, 3 days, APPROVED · **claims.query** `aa..` on that enhancement, "Need discharge note" · **claims.document** `bb..` bill.pdf (ICP, on the claim) and `cc..` note.pdf (DISCHARGE_OTHER, on the query)

**comms.comment** `dd..` "Claim created" (SYSTEM, claim CLM-00001, hospital 33..) · **comms.notification** `ee..` for user 33.. "Claim CLM-00001 created" · **audit.activity_log** `ff..` user 33.. "created claim" on InsuranceRequest 77.. · **leads.lead** `12..` Dr. Mehta, Sunrise, status NEW

## Trying it
```powershell
docker exec -i ospital-dev-pg psql -U ospital -d ospital --single-transaction < tools/data-import/sample/java-sample-data.sql
```
Run it only on an empty, migrated database (the local seeder also adds users; use a fresh database or disable the `local` profile first).
