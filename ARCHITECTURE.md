# Architecture

The detailed components and trust boundaries are in
[docs/architecture.md](docs/architecture.md); endpoint contracts are in the
[API reference](docs/api.md).

## System diagram

```mermaid
flowchart LR
    Evaluator[Evaluator] --> Web[Next.js read-only UI]
    Customer[Customer] -->|Tokenized chat link| Web
    OPS[Authorized OPS client] -->|JWT| API[Spring Boot API]
    Web -->|Metrics / filtered NDRs / redacted conversations / PIN lookup| API
    Web -->|Tokenized chat| API
    API --> DB[(PostgreSQL)]
    API --> TMS[TMS API]
    API -->|Redacted context| AI[Groq]
    API --> Outbox[Notification outbox]
    Outbox --> Demo[Demo notification channel]
```

## Data model

- A shipment can have multiple NDR events; each NDR is identified by its TMS
  ID and links to its shipment.
- An NDR has at most one conversation. Conversations own ordered messages and
  action-execution records used for idempotency and reconciliation.
- Customer-chat links are time-limited capabilities; only a hash of the token
  is stored. The demo outbox encrypts the link while it is queued.
- PIN serviceability is stored per PIN and carrier, including source and
  COD/prepaid availability.

PostgreSQL is the source of truth. Reviewed SQL migrations describe production
schema changes; the local development profile may use Hibernate schema updates.

## Trade-offs

- Evaluators can view aggregate outcomes, NDR IDs/reasons, masked customer
  fields, and redacted conversations without accounts. Full shipment records
  and operational APIs remain protected by OPS authorization.
- Webhook persistence is separated from asynchronous conversation setup so
  delivery callbacks return quickly and duplicate NDRs remain idempotent.
- Database-backed action records favor safe retries and explicit reconciliation
  over automatically repeating ambiguous TMS writes.
- Notifications are currently demonstrative rather than integrated with SMS or
  WhatsApp providers. Groq improves response flexibility but adds an external
  dependency; bounded, redacted context and deterministic fallbacks limit it.
