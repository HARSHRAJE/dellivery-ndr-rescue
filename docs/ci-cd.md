# CI/CD with GitHub Actions

Pull requests targeting `main` run the backend test suite against a temporary
PostgreSQL 17 service and build/lint both production containers. Pushes to
`main` run those checks first, then build and push commit-tagged images to
Artifact Registry and deploy the backend before the frontend on Cloud Run.

GitHub Actions authenticates to Google Cloud using Workload Identity
Federation (WIF). No GitHub App installation, service-account key, or
application secret is needed in GitHub. Application secrets remain attached to
the Cloud Run services and are read by their runtime service accounts.

## Google Cloud setup

The project has a `github-actions` workload identity pool and a provider
restricted to `HARSHRAJE/dellivery-ndr-rescue` on `main`. The deploy workflow
uses `ndr-rescue-github-deployer@bold-mantis-463806-q5.iam.gserviceaccount.com`.
That identity needs:

- Cloud Run Developer and Service Usage Consumer on the project.
- Artifact Registry Writer on the `ndr-rescue` repository.
- Service Account User on `ndr-rescue-runtime` and `ndr-rescue-frontend`.
- A WIF binding for the repository principal in the `github-actions` pool.

The workflow's provider, service account, project, region, repository, and
service URLs are non-secret identifiers kept in the workflow file. No GitHub
repository secrets are required for deployment.

For merge protection, configure a `main` branch rule to require the
**Backend tests** and **Frontend build and lint** checks.

## Workflow behavior

- Pull requests run tests and build checks only. They do not receive Google
  Cloud credentials.
- Gradle dependencies and Docker layers are cached between runs. Backend tests
  retry up to twice when dependency resolution receives HTTP 429.
- A push to `main` can deploy only after both check jobs pass.
- The backend image deploys first; the frontend image is built with the
  backend URL and deployed second.
- Images are tagged with the commit SHA. Cloud Run retains its existing
  service configuration; the backend deployment also keeps ingestion polling
  disabled and updates its frontend/CORS URLs.

If Cloud Run services are recreated with different names or URLs, update the
workflow environment and deploy commands in
`.github/workflows/ci-cd.yml`.
