# API reference

The backend base URL defaults to `http://localhost:8080`. The Next.js app
proxies `/api/**` to that origin in local development.

## Authentication

### `POST /api/auth/login`

No authentication required. Request:

```json
{
  "username": "ops",
  "password": "<OPS_PASSWORD>"
}
```

Response:

```json
{
  "accessToken": "<signed-jwt>",
  "tokenType": "Bearer",
  "expiresIn": 900
}
```

The configured token lifetime is in seconds. Invalid credentials return
`401`. The public evaluator frontend has no login page and does not use this
endpoint.

### Public evaluator read endpoints

- `GET /api/evaluator/metrics` — aggregate counts and rescue rate.
- `GET /api/evaluator/ndr?page=0&size=20` — paginated NDR records. Includes
  NDR ID, reason, attempt, status, and conversation state. The customer name
  and phone are fixed masked values; no AWB, city, payment data, or address is
  returned.
- `GET /api/evaluator/ndr/{ndrId}/conversation` — conversation state,
  redacted messages, and AI/action type and status outcomes. Customer names,
  phone numbers, postal codes, known address parts/city, and AWBs are redacted
  or omitted. Internal system messages are not returned. This endpoint is
  read-only.

The evaluator APIs never return the full OPS DTOs. Raw NDR, shipment,
conversation, and operational-action APIs remain authenticated.

Evaluator NDR entries use the fixed values `Customer (masked)` and
`**********` for customer name and phone. They do not include AWB, city,
payment data, or address. Conversation messages pass through PII redaction;
system messages are omitted. Known customer names, phone numbers, address
parts, city, PIN, and AWBs in text are replaced with `[PRIVATE DATA]` or a
generic address-withheld message. Action records expose only action type,
status, and timestamp.

## Webhook endpoint

### `POST /api/webhooks/ndr/{secret}`

Receives one TMS NDR record using the same JSON shape as the existing TMS
ingestion DTO. The `{secret}` path segment must match the value of
`NDR_WEBHOOK_SECRET`, injected into Cloud Run from Secret Manager. The TMS
registration API itself still uses `TMS_API_KEY`; the callback does not need an
Authorization header. A wrong or missing secret returns `404`; an unset
`NDR_WEBHOOK_SECRET` returns `503`.

```json
{
  "ndr_id": "sandbox-ndr-123",
  "awb": "AWB123",
  "reason_code": "CUSTOMER_UNAVAILABLE",
  "attempt_no": 1,
  "payment_mode": "COD",
  "customer": {
    "name": "Rahul",
    "preferred_language": "en"
  },
  "address": {
    "city": "Pune",
    "pincode": "411001"
  }
}
```

`ndr_id` and `awb` are required. The NDR is upserted and committed before the
endpoint returns `202 Accepted`. Duplicate deliveries with the same `ndr_id`
reuse the existing NDR record. Customer-chat provisioning is scheduled on a
bounded background executor after persistence; no Groq request is made while
handling the webhook. AI rescue replies are generated when the customer
responds in chat.

The receiver accepts the direct NDR-record shape used by this repository's TMS
ingestion client. Register the complete URL, including the secret path segment,
with the TMS. Treat this URL as a credential: Cloud Run request logs may
include its path, so restrict log access and rotate the secret if it is exposed.
Use a URL-safe random secret of at least 32 characters.
To rotate, update the Cloud Run secret and update the registered webhook URL.
The deployment workflow maps the Secret Manager resource named
`NDR_WEBHOOK_SECRET` (latest version) to the application environment variable.
Grant the Cloud Run runtime service account `Secret Manager Secret Accessor`
on that secret.

`INGESTION_API_TOKEN` remains required for `POST /api/ingestion/ndr`, the
backend's separate polling-ingestion endpoint. It is not used by this webhook.

## OPS endpoints

All `/api/ops/**` routes require the OPS JWT.

### PIN code serviceability

- `GET /api/serviceability/{pincode}` — list serviceability records for a
  six-digit PIN code. Returns an `UNKNOWN`/`NO_DATA` record when none exist.
- `GET /api/serviceability/{pincode}/{carrierCode}` — check one carrier.
- `PUT /api/ops/serviceability/{pincode}/{carrierCode}` — create or update an
  OPS-managed record with `{"serviceable":true,"codAvailable":true,
  "prepaidAvailable":true}`. Requires the OPS JWT. Payment modes must both be
  false when `serviceable` is false.

The GET routes are public for use by customer chat. Demo seed and OPS-managed
records are not verified courier coverage. See the
[serviceability setup and behavior](serviceability.md), including the manual
SQL setup required before deploying the backend.

### `GET /api/ops/dashboard/metrics`

Returns the same aggregate counts as the public evaluator endpoint. This OPS
route continues to require the OPS JWT.

```json
{
  "totalNdrs": 2000,
  "openNdrs": 650,
  "totalConversations": 1500,
  "rescuedShipments": 650,
  "rtoCount": 120,
  "pendingConversations": 150,
  "humanTakeovers": 30,
  "rescueRate": 32.5
}
```

Values above are illustrative. Rescue rate is a percentage.

### `GET /api/ops/ndr`

Returns a database-paginated NDR list. Query parameters:

| Parameter | Meaning |
| --- | --- |
| `page` | Zero-based page; defaults to `0` |
| `size` | Page size; defaults to `20`, maximum `100` |
| `status` | NDR status |
| `reason` | NDR reason |
| `paymentMode` | Payment mode |
| `city` | City |
| `awb` | Partial AWB match |
| `conversationState` | Conversation state |

Example: `/api/ops/ndr?page=0&size=20&paymentMode=COD`

Each item has `ndrId`, `awb`, `customerName`, `reason`, `paymentMode`,
`status`, `city`, `conversationState`, and `conversationId`. The page response
has `content`, `totalElements`, `totalPages`, `page`, and `size`.

### `GET /api/ops/conversations`

Returns a database-paginated conversation list. Supports `page` and `size`
(same defaults and maximum as NDRs), plus optional `state`, `language`,
`humanTakeover`, `reason`, partial `awb`, `createdFrom`, and `createdTo`
(inclusive ISO dates, `YYYY-MM-DD`). Items include conversation ID, AWB,
customer name, NDR reason, language, state, takeover status, last message, and
created/updated timestamps.

### `GET /api/ops/conversations/{conversationId}`

Returns conversation identity and state, ordered messages, and action status
history.

### `GET /api/ops/customer-chat-links/conversations/{conversationId}`

Returns the customer chat URL, link status, notification status, and expiry.
This OPS-only endpoint ensures a link exists before returning its information.
Treat the URL as a customer credential and share it only through the intended
OPS workflow.

### Conversation controls

- `POST /api/ops/conversations/{id}/messages` — body `{"text":"<reply>"}`;
  saves an OPS message; returns `204 No Content`.
- `POST /api/ops/conversations/{id}/takeover` — pauses AI handling and clears
  an unexecuted pending proposal; returns `204 No Content`.
- `POST /api/ops/conversations/{id}/resume` — resumes AI handling; returns
  `204 No Content`.

### Unknown actions

- `GET /api/ops/actions/unknown` — returns unresolved write attempts with
  action ID, conversation ID, AWB, action type, status, error, and timestamps.
- `POST /api/ops/actions/{actionId}/reconcile` — checks the TMS shipment
  timeline and returns the reconciled action record. It does not repeat the
  write.

## Customer chat endpoints

These endpoints do not require an OPS JWT. The path token is the credential;
links can expire or be revoked. Do not expose the token in logs or analytics.

### `GET /api/customer/chat/{token}`

Validates the link and returns minimal chat data:

```json
{
  "customerName": "Rahul",
  "shipmentAwb": "AWB101",
  "conversationStatus": "AWAITING_CUSTOMER",
  "preferredLanguage": "en",
  "messages": [
    {
      "sender": "AI",
      "message": "Can we arrange another delivery attempt?",
      "createdAt": "2026-12-24T12:00:00"
    }
  ]
}
```

The response excludes phone numbers, addresses, system messages, and internal
conversation metadata.

### `GET /api/customer/chat/{token}/messages`

Returns the ordered customer-visible message array. The web client polls this
endpoint while the chat is open.

### `POST /api/customer/chat/{token}/messages`

Submits a customer message (1–2,000 non-blank characters):

```json
{
  "message": "Please deliver tomorrow.",
  "preferredLanguage": "en"
}
```

`preferredLanguage` is optional and accepts `en`, `hi`, or `ta`. Clear Hindi or
Tamil script in the message overrides this value. Otherwise, the explicit value
is used, then the saved conversation language. Latin-script transliterations
use the selected or saved language. The response includes the persisted
`preferredLanguage`; reopening the same chat link restores it.
During an active OPS takeover, customer messages remain available in the
conversation for OPS, but the AI does not generate a reply.

The AI receives the original message and is instructed to answer in the
selected language and script. Hindi uses Devanagari and Tamil uses Tamil
script. If a generated reply fails the script check, the existing AI request
is retried once; a localized safe fallback is used if it still fails, without
executing any action. Unsupported languages return `400 Bad Request`.
Conversation language reuses the existing persisted `conversations.language`
column; no database migration is needed. Invalid, expired, or revoked links
are rejected.

## Core and ingestion endpoints

The NDR and shipment read routes accept `ROLE_OPS` or `SCOPE_ndr.read`. Core
conversation and action routes require an OPS JWT.

| Method and path | Purpose |
| --- | --- |
| `GET /api/ndr?status=OPEN&page=0&size=20` | Paginated NDR read; size maximum `100`; requires `ROLE_OPS` or `SCOPE_ndr.read` |
| `GET /api/ndr/{ndrId}` | NDR details; requires `ROLE_OPS` or `SCOPE_ndr.read` |
| `GET /api/shipments/{awb}` | Shipment details; requires `ROLE_OPS` or `SCOPE_ndr.read` |
| `POST /api/conversations` | Create or return a conversation for `{"ndrId":"<ndr-id>"}`; returns `201` |
| `GET /api/conversations/{id}` | Conversation details |
| `GET /api/conversations/{id}/messages` | Ordered message history |
| `GET /api/conversations/{id}/actions` | Action timeline |
| `POST /api/conversations/{id}/messages` | Submit `{"text":"<message>"}` to conversation processing |
| `POST /api/conversations/{id}/takeover` | Hand a conversation to OPS |
| `POST /api/conversations/{id}/address` | Submit `line1`, `landmark`, `city`, and `pincode` |
| `GET /api/actions/{id}` | Action execution details |
| `GET /api/actions/conversation/{conversationId}` | Conversation action executions |
| `POST /api/actions/{id}/reconcile` | Reconcile with `{"outcome":"CONFIRMED_SUCCESS"}` or `{"outcome":"CONFIRMED_NOT_APPLIED"}` |

### `POST /api/ingestion/ndr`

Triggers a TMS NDR synchronization. Requires
`Authorization: Bearer <INGESTION_API_TOKEN>` and no request body. Returns
sync counts such as pages/records fetched and inserted/updated/failed. Automatic
polling is enabled by default and can be configured through the ingestion
environment variables.

## Safety notes

- Shipment actions require explicit confirmation and server-side eligibility
  checks; do not infer a delivery outcome from the model response.
- Action idempotency is persisted before TMS writes. Ambiguous results remain
  unknown until TMS evidence or OPS reconciliation resolves them.
- Customer messages and PII are not intended for application logs or model
  prompts without the documented redaction controls.
