# Delivery NDR Rescue

## Ops dashboard authentication

Configure a unique ops username and strong password (`OPS_USERNAME` and
`OPS_PASSWORD`) and a randomly generated, Base64-encoded signing secret of at
least 32 bytes (`JWT_SECRET_BASE64`) in the ignored root `.env` file. Tokens
expire after 15 minutes by default; `JWT_EXPIRATION_SECONDS` can be set between
60 and 3600. The backend fails at startup if credentials or the signing key
are missing or invalid. Ops credentials are held in memory and are not stored
in the database. This initial setup uses one shared ops login; use individual
accounts before expanding to a larger team.

Spring Boot does not load `.env` automatically. Load its values into PowerShell
before starting the backend:

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^\s*([^#=]+)=(.*)$') {
        [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
    }
}
cd backend
.\gradlew.bat bootRun
```

The backend uses PostgreSQL at `localhost:5432/ndr_rescue` by default. Tests
use a separate `ndr_rescue_test` database with a create/drop schema; create the
empty test database once in the local Postgres container before running them:

```powershell
docker exec ndr-postgres createdb -U ndr_user ndr_rescue_test
cd backend
.\gradlew.bat test
```

The dashboard first obtains a JWT:

```http
POST /api/auth/login
Content-Type: application/json

{"username":"ops","password":"<OPS_PASSWORD>"}
```

Use the returned `accessToken` as `Authorization: Bearer <accessToken>` for:

- `GET /api/ndr?status=OPEN&page=0&size=20` — paginated NDR list (maximum size: 100)
- `GET /api/ndr/{ndrId}` — NDR details
- `GET /api/shipments/{awb}` — shipment details

The retrieval endpoints include customer information and require a valid
signed JWT. The legacy static read token is no longer accepted. Ingestion
remains protected separately by `INGESTION_API_TOKEN`.

The backend polls the TMS for open NDRs after startup and every five minutes,
then upserts them into PostgreSQL for the OPS dashboard. The poll follows the
TMS pagination and rate limit. Set `INGESTION_POLLING_ENABLED=false` to disable
automatic sync, or override `INGESTION_INITIAL_DELAY_MS` and
`INGESTION_POLL_INTERVAL_MS` as needed. The dashboard reads the synchronized
database records; it does not query the TMS directly.

## Conversations

The ops JWT also protects conversation endpoints:

- `POST /api/conversations` with `{"ndrId":"<tmsNdrId>"}` — create or return the
  unique conversation for an ingested NDR, including its initial message.
- `POST /api/conversations/{id}/messages` with `{"text":"<customer reply>"}` —
  persist the customer message and a validated AI response (maximum 2,000
  characters).
- `POST /api/conversations/{id}/takeover` — stop AI-managed replies and hand the
  conversation to an OPS user.
- `GET /api/conversations/{id}` — retrieve conversation details and messages.
- `GET /api/conversations/{id}/messages` — retrieve the ordered message history.
- `GET /api/conversations/{id}/actions` — retrieve the action status timeline.
- `POST /api/conversations/{id}/address` with `line1`, `landmark`, `city`,
  and `pincode` — submit a corrected address after the AI requests details.

The initial message uses a deterministic template. Groq is the active AI
provider by default. Set `GROQ_API_KEY` and `GROQ_MODEL` in the ignored root
`.env`; Spring Boot receives them through the existing PowerShell
environment-loading step. The mock provider is selected in tests. Groq receives
the NDR reason, courier remark, attempt number, payment mode, preferred
language, conversation state, pending action details, redacted history, and
the redacted latest customer message. It does not receive shipment phone
numbers or full addresses.

Shipment actions require explicit customer confirmation. The reattempt flow
requires a date and a `morning`, `afternoon`, or `evening` slot; dates must be
today through three days ahead in IST and cannot be Sunday. Missing or invalid
schedule details are clarified rather than guessed. The backend records a
stable idempotency key before the TMS call and only marks a conversation
`RESOLVED` after the TMS confirms success. Address corrections are checked
with the TMS pincode serviceability endpoint and require an explicit boolean
`serviceable: true` before the corrected address is shown for confirmation;
address details are withheld from Groq. Payment
switches submit only `{"mode":"prepaid"}` and do not imply payment collection.
RTO requires the customer's explicit confirmation.

All four actions use an idempotency key persisted before the TMS write. A
timeout or exhausted 5xx retries is first marked `UNKNOWN`, then checked using
`GET /v1/shipments/{awb}`. The backend marks it `SUCCESS` only when shipment or
timeline evidence identifies the same action, a positive outcome, and the
required request details. Otherwise it remains `UNKNOWN` for OPS review; it is
never blindly retried.
OPS can inspect action records with `GET /api/actions/{id}` or
`GET /api/actions/conversation/{conversationId}` and reconcile an unknown
result only after checking the TMS shipment timeline:
`POST /api/actions/{id}/reconcile` with
`{"outcome":"CONFIRMED_SUCCESS"}` or
`{"outcome":"CONFIRMED_NOT_APPLIED"}`.

## OPS APIs

Every `/api/ops/**` route requires the existing OPS JWT. NDR and conversation
lists are database-paginated with zero-based `page` and `size` (maximum 100).
`GET /api/ops/ndr` filters by `status`, `reason`, `paymentMode`, `city`, partial
`awb`, and `conversationState`. `GET /api/ops/conversations` filters by `state`, `language`,
`humanTakeover`, `reason`, partial `awb`, and inclusive ISO `createdFrom` /
`createdTo` dates. Conversation
details include chronological messages and action status history.

`POST /api/ops/conversations/{id}/takeover` records a system message, pauses AI,
and clears any unexecuted pending proposal. `POST
/api/ops/conversations/{id}/messages` saves replies as `OPS`. `POST
/api/ops/conversations/{id}/resume` explicitly resumes AI handling; proposals
cleared at takeover are not restored. A conversation that was already resolved
returns to `RESOLVED` when OPS resumes it.

`GET /api/ops/dashboard/metrics` counts successful non-RTO writebacks as
rescued shipments, counting each AWB once. Rescue rate divides that count by
the number of distinct shipments with an NDR event. RTO count likewise counts
distinct AWBs with a successful RTO writeback. Pending conversations include
initiated, customer-waiting, information-collection, confirmation, executing,
and unknown-action states.

`GET /api/ops/actions/unknown` lists unresolved writes.
`POST /api/ops/actions/{actionId}/reconcile` reads the shipment and only marks
an action successful when matching evidence is present; it never repeats the
write.

`STOP` opts the customer out, while refusals and abusive messages close the
conversation. Low-confidence decisions receive a clarification prompt.
Customer phone, address, and name details are redacted before an AI request,
and customer message content is not written to application logs. An OPS
takeover blocks AI and action execution. Conversation creation is serialized
per NDR and protected by a database unique constraint.

The reviewed SQL migrations are
[`2026-12-23_add_conversation_confirmation_details.sql`](./database/migrations/2026-12-23_add_conversation_confirmation_details.sql),
[`2026-12-23_add_conversation_handoff_state.sql`](./database/migrations/2026-12-23_add_conversation_handoff_state.sql),
and [`2026-12-23_create_action_executions.sql`](./database/migrations/2026-12-23_create_action_executions.sql).
Apply them through the database deployment process after checking the target
schema; none is run automatically. The current development
Hibernate `ddl-auto=update` setting may still update a local schema at startup.
