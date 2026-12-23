# NDR Rescue OPS Console

The OPS console is a Next.js App Router application that connects to the
Spring Boot API.

## Local development

Configure `NEXT_PUBLIC_API_BASE_URL` in `.env.local` (defaults to
`http://localhost:8080`), start the backend, then run:

```powershell
npm install
npm run dev
```

Open [http://localhost:3000](http://localhost:3000) and sign in with the OPS
credentials configured for the backend. Next.js proxies `/api/**` to the
configured backend origin, keeping browser requests same-origin. The login
endpoint returns a short-lived JWT, stored in browser local storage and sent as
a Bearer token for OPS API requests.

Use `npm run lint` and `npm run build` to validate the frontend.
