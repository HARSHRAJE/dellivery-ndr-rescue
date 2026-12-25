# Architecture

## System overview

```mermaid
flowchart LR
    EVALUATOR[Evaluator] --> WEB[Next.js read-only web app]
    OPS[Authorized OPS client] -->|JWT| API[Spring Boot API]
    CUSTOMER[Customer] -->|Tokenized chat link| WEB
    WEB -->|Aggregate metrics / PIN lookup / chat| API

    TMS[TMS API] <-->|NDR polling and guarded shipment updates| API
    API --> AUTH[Auth and OPS APIs]
    API --> INGEST[NDR ingestion and synchronization]
    API --> CHAT[Conversation and customer chat]
    API --> ACTIONS[Action validation and execution]
    API --> AI[AI decision service]

    AUTH --> DB[(PostgreSQL)]
    INGEST --> DB
    CHAT --> DB
    ACTIONS --> DB
    AI -->|Bounded, redacted context| GROQ[Groq API]
    ACTIONS --> TMS

    CHAT --> OUTBOX[Notification outbox processor]
    OUTBOX --> DB
    OUTBOX --> DEMO[Demo notification channel]
    DEMO --> OPS
```

## Components and data flow

- **Web app:** Next.js App Router serves a public, read-only evaluator dashboard
  and public customer chat page. Its `/api/**` rewrite forwards requests to the
  Spring Boot API.
- **Authentication and OPS APIs:** The evaluator dashboard receives only
  privacy-filtered NDR records, redacted conversations, action outcomes, and
  aggregate metrics without a login. OPS clients can use a short-lived JWT for
  full customer-level records and operational actions.
- **Ingestion:** The scheduler polls the TMS for NDRs across all statuses and
  upserts shipment and NDR records. A separate bearer-token-protected ingestion
  endpoint can trigger a sync. Conversation provisioning is idempotent for
  each NDR and creates the customer-chat link and notification-outbox record.
- **Conversation and customer chat:** OPS conversation actions require an OPS
  JWT. Customer chat endpoints are public to the network but require the
  unguessable link token; the database stores its hash. Customer responses
  expose only chat-specific fields and messages.
- **AI and action safety:** The AI service receives bounded, PII-redacted
  context. The backend validates decisions and business rules before an action
  can be sent to the TMS. Idempotency records and reconciliation keep ambiguous
  TMS outcomes from becoming blind retries.
- **Persistence and notifications:** PostgreSQL stores shipments, NDRs,
  conversations, messages, customer-link hashes, action executions, and the
  notification outbox. The demo notification channel makes generated links
  available to OPS; it does not send SMS or WhatsApp messages.

The Compose file also starts Redis and the Spring configuration includes its
local connection settings. PostgreSQL is the source of truth for the workflows
described above.

## Trust boundaries

- The OPS JWT protects `/api/ops/**`, `/api/conversations/**`,
  `/api/actions/**`, and OPS shipment/NDR reads.
- Public evaluator routes expose only allowlisted NDR fields, masked
  identifiers, redacted conversation text, action outcomes, and metrics.
  Full records and mutation routes remain protected.
- Customer chat does not use OPS authentication. The per-conversation token
  grants access only to the minimal customer chat endpoints and may expire or
  be revoked.
- The ingestion endpoint uses a separate bearer token.
- Secrets are supplied through environment variables; do not commit `.env` or
  production credentials.

For local startup and the endpoint catalog, see the root
[README](../README.md) and [API reference](api.md).
