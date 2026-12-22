# Delivery NDR Rescue

## Authenticated NDR retrieval

Configure a strong, private `NDR_READ_API_TOKEN` in the root `.env` file. This
read-only bearer token is separate from `INGESTION_API_TOKEN`. Spring Boot does
not load `.env` automatically, so load the variables into the PowerShell process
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

Send it as `Authorization: Bearer <NDR_READ_API_TOKEN>` to:

- `GET /api/ndr?status=OPEN&page=0&size=20` — paginated NDR list (maximum size: 100)
- `GET /api/ndr/{ndrId}` — NDR details
- `GET /api/shipments/{awb}` — shipment details

These endpoints include customer information and reject requests without the
read-only token. Missing token configuration fails closed with HTTP 503;
invalid or missing credentials receive HTTP 401.
