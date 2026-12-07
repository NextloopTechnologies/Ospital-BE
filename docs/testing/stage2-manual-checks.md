# Stage 2 manual checks (Swagger or Postman)

What can be tried by hand now. Protected routes need login, which arrives with the identity module (Stage 4).

## Start
PowerShell, from `backend/`:

```powershell
copy .env.sample .env      # first time only; contains LEADS_API_KEY=dev-key
./gradlew bootRun          # starts the database container too
```
If port 5432 is already used (for example by the PoC database), start the database on another port and point the app at it:
```powershell
$env:OSPITAL_PG_PORT = "5433"
docker compose up -d
$env:DATABASE_URL = "jdbc:postgresql://localhost:5433/ospital"
```
Or copy `.env.sample` to `.env` inside `backend/` and edit it. Swagger UI: http://localhost:8000/api-docs. OpenAPI JSON for Postman import: http://localhost:8000/openapi.json.

## Docker Desktop and the command line show different things
Both are correct; they show different objects.
- **Containers** tab (or `docker ps -a`, `docker compose ps`): the running container `ospital-dev-pg` and its state. This is the place to check whether the database is up.
- **Images** tab (or `docker images`): downloaded images. A green "In use" tag on `postgres:16-alpine` only means that some container, running or stopped, was created from that image. It does not mean the database is running, and images have no container names.
- Stopped or leftover containers keep the tag green. Remove a stopped container (`docker compose down`) and the tag disappears.

## Checks

| # | Call | Expect |
|---|---|---|
| 1 | `GET /actuator/health` | 200, `{"status":"UP"}` |
| 2 | `GET /v1/system/info` | 200, name `ospital-api`, `databaseTime` ends in `Z`, `no `startupEvents` field; the call changes nothing in the database |
| 3 | Any response | header `X-Request-Id` present; send your own `X-Request-Id: my-id-1` and get it back |
| 4 | `GET /v1/leads` without a token | 401, `{"statusCode":401,"message":"No auth token","error":"Unauthorized"}` |
| 5 | `POST /v1/leads` without `x-leads-key` | 401, message `Invalid leads key` |
| 6 | `POST /v1/leads` with `x-leads-key: dev-key` and `{"name":"Dr. Rao","hospital":"City Care","phone":"+91 98765 43210"}` | 201, `{"id":"<uuid>"}` |
| 7 | Same with `"phone":"abc"` | 400, message list contains `phone must be a valid phone number` |
| 8 | Same with an extra field `"extra":1` | 400, message `property extra should not exist` |
| 9 | Same with `"name":"  Ann  "` and `"email":""` | 201; the stored name is `Ann` and email is null (visible once login exists, or in the database) |
| 10 | `GET /nope` | 401 without a token |
| 11 | Open http://localhost:8000/api-docs in a browser | Swagger UI loads with the leads and system routes, no "failed to load remote configuration" |

Check the stored rows without login:
```powershell
docker exec ospital-dev-pg psql -U ospital -d ospital -c "select name, hospital, status, created_at from leads.lead order by created_at desc"
```

## After Stage 4 (identity)
Log in, then repeat with a JWT: `GET /v1/leads` (filters, `take=-2`, `take=0`, bad `sortBy`), `PATCH /v1/leads/{id}` with `{"status":"CONTACTED"}`, bad uuid, unknown id (404 with `path`), a user without `LEAD_LIST` (403).

## Automated equivalent
`./gradlew test` runs the same cases (`LeadsIntegrationTests`) and replays the 13 recorded PoC calls (`LeadsGoldenReplayTests`).
