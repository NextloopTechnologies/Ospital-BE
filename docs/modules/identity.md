# Module: identity

Schema `identity` (`app_user`). Depends on `hospitals` through `HospitalApi` only. Ported from PoC routes 1, 2 and 4 to 9 (`docs/migration/inventory.md`).

## Routes
| Route | Permission | Notes |
|---|---|---|
| `POST /v1/auth/login` | public | 201. Wrong email or password: 401 "Invalid credentials". Returns `{user:{id,name,email,role,hospitalId}, access_token}`; `hospitalId` is only set for a manager. |
| `POST /v1/auth/register` | `USER_CREATE` | Creates ADMIN, HOSPITAL or HOSPITAL_MANAGER and returns a token for the new user. Kept for parity (decision Q4); the frontend does not call it. |
| `POST /v1/users` | `USER_CREATE` | Manager needs `hospitalId` (one manager per hospital); hospital needs `rateListFileNames` (may be empty). A hospital login creates its hospital row first (same id). |
| `GET /v1/users/dropdown` | `USER_DROPDOWN_LIST` | 20 newest, then super admins removed (so fewer than 20 is normal). |
| `GET /v1/users` | `USER_LIST` | `{total,data}`, filters `name`, `email`, `role`; sort by createdAt, updatedAt, name, email, role, address. |
| `GET /v1/users/{id}` | `USER_READ` | Admins read anyone; a hospital reads itself and its managers; a manager itself and its hospital (decision Q6). |
| `PATCH /v1/users/{id}` | `USER_UPDATE` | Admins edit anyone but super admins; hospital-level users edit only themselves and cannot change role or hospital. `email` and `password` are accepted and ignored (Q7). |
| `DELETE /v1/users/{id}` | `USER_DELETE` | Not super admins. Deleting a hospital login deletes the hospital and its managers (database cascade, V7). |

## Tokens
HS256 JWT with `sub`, `email`, `role`, one day. The signing key is `HMS_SECURITY_JWT_SECRET` (not the PoC's secret; everyone signs in again at cut-over). The user is read from the database on every request, so deleted users and role changes take effect at once. Failure messages follow the PoC: `No auth token`, `jwt malformed`, `invalid signature`, `jwt expired`, `Unauthorized` (unknown user).

## Differences from the PoC (all decided)
- Unknown `sortBy` is a 400; deleting or updating an unknown user is a 404 (D5).
- A hospital cannot read another hospital's user (Q6).
- The role of a user cannot be changed to or from HOSPITAL (it would break the hospital link, V7): 400.
- `hospitalId` of a hospital login is its own id in the database (V7) but still shown as `null` in the API.
- Download links (`rateListUrls`) are empty until the storage adapter exists.

## Testing
`IdentityIntegrationTests` (rules from the inventory), `IdentityGoldenReplayTests` (PoC recordings 003 to 053 with real logins; three decided differences are listed in the test; 001, 002 and 010 call dropped or unbuilt routes, 004 and 018 were masked by the recorder).
