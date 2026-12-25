# PIN code serviceability

The first version uses explicit demo records. `DEMO_SEED` and `OPS_MANAGED`
identify internal demo data; neither source represents verified courier
coverage. Unknown PIN codes are returned as `UNKNOWN`, never treated as
unserviceable or promised a redelivery.

## Database setup

Before deploying the backend change, execute
[`pincode-serviceability.sql`](../backend/src/main/resources/db/pincode-serviceability.sql)
once against the existing application database in Cloud SQL Studio. The script
creates the table and constraints, adds the PIN-code index, and inserts the
three demo rows. Its `ON CONFLICT DO NOTHING` clause preserves records OPS
subsequently updates if the script is run again.

Verify the seed rows:

```sql
SELECT pincode, carrier_code, serviceable, cod_available,
       prepaid_available, source
FROM pincode_serviceability
ORDER BY pincode, carrier_code;
```

Do not treat the demo rows as actual carrier coverage. The application also
uses Hibernate schema update in local development, but that does not insert
the reviewed demo records or replace applying this SQL script to Cloud SQL.

## API

- `GET /api/serviceability/{pincode}` returns all carrier records for a valid
  six-digit Indian PIN code. If none exist, it returns one `UNKNOWN` record
  with `carrierCode: null` and `source: "NO_DATA"`.
- `GET /api/serviceability/{pincode}/{carrierCode}` checks one carrier and
  returns `UNKNOWN` when that carrier has no record.
- `PUT /api/ops/serviceability/{pincode}/{carrierCode}` creates or updates an
  OPS-managed record. It requires the existing OPS JWT and a body containing
  all three booleans: `serviceable`, `codAvailable`, and `prepaidAvailable`.
  Unserviceable records cannot enable either payment mode.

The GET endpoints are available to the customer chat flow. The PUT endpoint
uses the existing OPS role and records its source as `OPS_MANAGED`.

## Customer and OPS behavior

The chat receives the latest serviceability and payment-mode information in
its model context. When a customer asks for redelivery with `NOT_SERVICEABLE`
or `UNKNOWN`, the backend sends a deterministic clarification, clears any
pending redelivery, and hands the conversation to OPS. The backend checks the
record again immediately before a confirmed reattempt reaches the TMS; if the
record is no longer `SERVICEABLE`, it records the blocked attempt and hands
the conversation to OPS without sending the TMS write.

OPS can search a PIN code and manage carrier, serviceability, COD, and prepaid
availability from **PIN serviceability** in the OPS console. The source is
visible beside every result.
