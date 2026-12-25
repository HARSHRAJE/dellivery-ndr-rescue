# Delivery NDR Rescue

Delivery NDR Rescue ingests non-delivery reports (NDRs) from a TMS, helps
operations teams manage rescue conversations, and provides customers with a
token-protected chat to respond to delivery issues. The application consists
of a Next.js web app and a Spring Boot API backed by PostgreSQL.

See the [system architecture](docs/architecture.md) and
[API reference](docs/api.md) for implementation details.
See [PIN code serviceability](docs/serviceability.md) for demo-data setup and
OPS management.
See [CI/CD with GitHub Actions](docs/ci-cd.md) for the automated test and
deployment workflow.

## Feature status

- **Available:** public aggregate evaluator dashboard; public PIN
  serviceability lookup; webhook and scheduled NDR ingestion; token-protected
  customer chat in English, Hindi, and Tamil; authenticated OPS APIs and
  guarded TMS actions.
- **Demo/limited:** notifications use a demo outbox and do not send SMS or
  WhatsApp. PIN coverage may be demo or OPS-managed data and is not guaranteed
  to represent a courier's live network.
- **Evaluator UI:** intentionally read-only. Evaluators can see NDR IDs,
  reasons, masked names/phone numbers, redacted conversations, AI action
  outcomes, and metrics. Full customer/shipment details and operations remain
  protected through OPS APIs.

## Screenshots

These screenshots show the UI with synthetic demo data; they are illustrative
and do not show live customer or shipment records.

### Public evaluator dashboard

![Evaluator dashboard with sample metrics](docs/screenshots/ops-dashboard.png)

### Customer chat

![Customer chat with synthetic conversation data](docs/screenshots/customer-chat.png)

## Local setup

### Prerequisites

- JDK 21
- Node.js and npm
- Docker with the Compose plugin
- TMS API credentials and a Groq API key

### Configure environment

From the repository root, copy the example environment file and replace its
placeholder values with development credentials:

```powershell
Copy-Item .env.example .env
```

Set a unique `OPS_PASSWORD` with at least 12 characters and a valid
Base64-encoded `JWT_SECRET_BASE64` containing at least 32 random bytes. Keep
`.env` private; it is ignored by Git. Spring Boot does not load `.env`
automatically.

Start the local PostgreSQL and Redis services:

```powershell
docker compose up -d
docker compose ps
```

### Run the backend

In a PowerShell terminal at the repository root, load the `.env` values into
that terminal's process environment and start Spring Boot:

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^\s*([^#=]+)=(.*)$') {
        [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
    }
}
Set-Location backend
.\gradlew.bat bootRun
```

The backend listens on port `8080`. Its default datasource is
`jdbc:postgresql://localhost:5432/ndr_rescue`.

### Run the frontend

In a second terminal:

```powershell
Set-Location frontend
npm install
npm run dev
```

Open [http://localhost:3000](http://localhost:3000). Next.js proxies `/api/**`
to `http://localhost:8080` by default; set `NEXT_PUBLIC_API_BASE_URL` in
`frontend/.env.local` to use another backend origin. The app opens to the
public, read-only evaluator dashboard without a login prompt.

Database migrations are reviewed SQL files under `database/migrations` and
are not automatically applied. The development Hibernate setting may update
the local schema at startup; review the migration and schema-management notes
before deploying to production.

## Evaluator dashboard and OPS API access

Configure a unique ops username and strong password (`OPS_USERNAME` and
`OPS_PASSWORD`) and a randomly generated, Base64-encoded signing secret of at
least 32 bytes (`JWT_SECRET_BASE64`) in the ignored root `.env` file. Tokens
expire after 15 minutes by default; `JWT_EXPIRATION_SECONDS` can be set between
60 and 3600. The backend fails at startup if credentials or the signing key
are missing or invalid. Ops credentials are held in memory and are not stored
in the database. This initial setup uses one shared ops login; use individual
accounts before expanding to a larger team.

The frontend opens directly to a public, read-only evaluator view. It reads
aggregate metrics from `GET /api/evaluator/metrics` and PIN serviceability
from the public `/api/serviceability/**` routes. Its evaluator records expose
NDR IDs and reasons, mask names and phone numbers, omit addresses and shipment
tracking numbers, and redact conversation text. Operational actions remain
protected and are not available in the evaluator UI.

| Information | Evaluator | Authorized OPS APIs |
| --- | --- | --- |
| NDR ID and reason | Visible | Full |
| Customer name and phone | Fixed masked values | Full |
| Address and AWB | Hidden | Full |
| Conversation | PII-redacted; internal system notes omitted | Full |
| AI/action outcomes | Action types and statuses | Full |
| Metrics | Visible | Full |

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

The frontend login page is removed. Authorized OPS clients can still obtain a
JWT through the backend using the local-only credentials in `.env`. The
example username is `ops`; set a unique password locally. No shared or
committed test password is provided.

```http
POST /api/auth/login
Content-Type: application/json

{"username":"ops","password":"<OPS_PASSWORD>"}
```

Use the returned `accessToken` as `Authorization: Bearer <accessToken>` for
protected OPS APIs, including:

- `GET /api/ndr?status=OPEN&page=0&size=20` — paginated NDR list (maximum size: 100)
- `GET /api/ndr/{ndrId}` — NDR details
- `GET /api/shipments/{awb}` — shipment details

These retrieval endpoints include customer information and require a valid
signed JWT. Operational actions and all other customer-level read APIs remain
protected. The legacy static read token is no longer accepted. Ingestion
remains protected separately by `INGESTION_API_TOKEN`.

## AI usage log

- Customer replies are processed by the configured Groq model. The initial
  conversation message and live-tracking response use deterministic templates.
- The model receives bounded, redacted conversation context and the latest
  customer message; customer names, phone numbers, and full addresses are
  excluded. Webhook ingestion does not call the model.
- The backend validates model output, requires explicit customer confirmation
  before shipment actions, and persists idempotency state before TMS writes.
  Model output alone never authorizes a shipment update.
- Configure `GROQ_API_KEY`, `GROQ_MODEL`, and `GROQ_REQUEST_TIMEOUT_MS` in the
  ignored local `.env`; the API key must never be committed or shared.

The backend polls the TMS for NDRs across all statuses after startup and every
five minutes, then upserts them into PostgreSQL for the dashboard. The poll
follows TMS pagination and rate limits. Set `INGESTION_POLLING_ENABLED=false`
to disable automatic sync, or override `INGESTION_INITIAL_DELAY_MS` and
`INGESTION_POLL_INTERVAL_MS` as needed. The dashboard reads the synchronized
database records; it does not query the TMS directly.

For push delivery, `POST /api/webhooks/ndr/{secret}` accepts one TMS NDR
record, validates the URL secret configured as `NDR_WEBHOOK_SECRET`, persists
it idempotently by `ndr_id`, and provisions the customer chat asynchronously.
Register the full URL, including the secret path segment, with the TMS. See
the [webhook API reference](docs/api.md#webhook-endpoint) for details.

## Customer chat links

Each ingested NDR gets one conversation and one seven-day customer chat link.
Duplicate ingestion reuses the existing conversation and link. The
`customer_chat_links` table stores only the SHA-256 token hash; the demo
notification outbox stores the chat URL encrypted with AES-GCM. By default, its
key is derived from the JWT signing secret using a separate HMAC context. Set
`CUSTOMER_CHAT_NOTIFICATION_KEY_BASE64` to a separate Base64-encoded 32-byte
key if desired. Keep that key stable to preserve access to queued demo links.

The customer uses `GET /api/customer/chat/{token}`,
`GET /api/customer/chat/{token}/messages`, and
`POST /api/customer/chat/{token}/messages` without an OPS JWT; the unguessable
token is the credential. Expired and revoked links are rejected. The customer
response excludes system messages, phone numbers, addresses, and internal
conversation metadata. Authorized OPS clients can retrieve the demo link
through `GET /api/ops/customer-chat-links/conversations/{conversationId}`.
The demo notification channel does not send SMS or WhatsApp messages. Customer
chat supports English, Hindi, and Tamil; native Hindi/Tamil script takes
precedence over the language selector, and the selected preference is saved
with the conversation.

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
environment-loading step. `GROQ_REQUEST_TIMEOUT_MS` defaults to 12000 and bounds
the complete provider request, including retries. The mock provider is selected
in tests. Groq receives
the NDR reason, courier remark, attempt number, payment mode, preferred
language, conversation state, pending action details, redacted history, and
the redacted latest customer message. History is capped to the latest 20
messages and 12000 characters; context fields are capped at 2000 characters.
Live tracking questions bypass Groq and receive a deterministic response that
does not assert a status. Groq does not receive shipment phone numbers or full
addresses.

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
The customer chat schema is in
[`2026-12-24_create_customer_chat_links.sql`](./database/migrations/2026-12-24_create_customer_chat_links.sql).
Apply them through the database deployment process after checking the target
schema; none is run automatically. The current development
Hibernate `ddl-auto=update` setting may still update a local schema at startup.
