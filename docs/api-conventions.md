# API conventions (Phase 1, parity with the NestJS PoC)

Implemented in `backend/src/main/java/com/nextloop/ospital/platform`. Each rule is checked by a test and, later, by golden replay (`test/golden`).

## Errors
Body: `{ "statusCode": 400, "message": "text" | ["text", ...], "error": "Bad Request" }`.

| Case | Status | message | error |
|---|---|---|---|
| Validation of body, query or path | 400 | list of texts, class-validator wording (e.g. `phone must be a valid phone number`) | Bad Request |
| Unknown JSON property | 400 | `["property x should not exist"]` | Bad Request |
| Invalid enum value | 400 | `["status must be one of the following values: A, B"]` | Bad Request |
| Bad uuid in the path | 400 | `Validation failed (uuid is expected)` | Bad Request |
| Business rule (`ApiException`) | as thrown | text | reason phrase |
| No token / bad token | 401 | `No auth token` / `Token is not recognized or has expired` | Unauthorized |
| Missing permission | 403 | `Access denied: insufficient permission` | Forbidden |
| Record not found (`RecordNotFoundException`) | 404 | `Record not found` | `NotFoundError`, plus a `path` field |
| Anything unexpected | 500 | `Internal server error` (never the internal message; logged with the request id) | none |
| Spring client mistake (wrong method, content type, missing parameter) | 405, 415, 400 | Spring's own reason text | its status phrase |
| Number, boolean or object where text is expected | 400 | `<field> must be a string` | `Bad Request` |
| Unknown route (logged in or not) | 404 | `Cannot <METHOD> /<path>` | `Not Found` |

Differences from the PoC, decided in `docs/migration/inventory.md` section 11: a wrong method answers 405 where NestJS answers 404; the 500 body no longer carries raw database text, and an unknown `sortBy` is a 400 instead of a 500.

## Lists
Response `{ "total": n, "data": [...] }`. Query: `skip` (0 or more, default 0), `take` (-50 to 50, default 10), `sortBy`, `sortOrder` (`asc` or `desc`, default `desc`).
- Every sort ends with `id` as a hidden tie-breaker, so rows with equal sort values keep one order across pages (a difference from the PoC, which could repeat or skip them).
- `take=0` returns an empty `data` and the real `total`.
- A negative `take` returns the last |take| rows counted from the end (after skipping `skip` rows from the end), in sort order. Confirmed against the PoC (users sorted by name: `take=-2` gives the last two, `take=-2&skip=1` the two before them).
- Each list route has a fixed list of allowed `sortBy` values.
- Code: `PageQuery`, `PagedResult`, `OffsetPageable`.

## Dates and numbers
- Output: UTC, ISO 8601, exactly three fraction digits, ending in `Z` (`2026-12-02T05:32:33.380Z`), like JavaScript's `toISOString()`. Code: `JacksonConfig`.
- Input: full ISO 8601 with `Z` or an offset; date-only values are accepted and mean midnight in `Asia/Kolkata` (decision D16, to be implemented with the claims module).
- Storage: `timestamptz`. `java.time` only.
- Money: strings in the API, `numeric(14,2)` in the database.
- Null fields are written as `null`, not omitted. Unknown request properties are rejected.

## Headers
- `X-Request-Id`: read from the request if it matches `[A-Za-z0-9._-]{1,64}`, otherwise generated; returned on every response and added to every log line.
- `Authorization: Bearer <jwt>` for protected routes. `x-leads-key` for `POST /v1/leads`.

## Status codes on create
`POST` returns 201, including login (`POST /v1/auth/login` returns 201 in the PoC) and bulk upload.
