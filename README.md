# PolicyAdmin

An insurance policy administration console used as the interview baseline for AI-assisted coding assignments. It ships with plain CRUD only - list, add, edit, delete a policy - so every candidate starts from the same known-good vertical slice before picking up an assignment.

## Stack

| Layer    | Tech                                   |
|----------|-----------------------------------------|
| Backend  | Java 21, Spring Boot 3, Maven, H2 (in-memory) |
| Frontend | React 18, Vite                          |

The frontend talks only to the relative path `/api`; Vite proxies that to the backend at `localhost:8080`, so nothing in the frontend needs to know the backend's host or port.

For a single Docker image serving both the React UI and API on Render, see
[the demo deployment guide](docs/render-deployment.md). This demo uses in-memory
H2, so all application data resets when the server restarts.

## Live demo & demo accounts

Open [PolicyFlow Live Demo](https://policyflow-demo.onrender.com). The sign-in page displays
these shared accounts and buttons to fill either role:

| Role | Username | Password | Access |
| --- | --- | --- | --- |
| Admin | `demo-admin` | `PolicyFlowAdmin!2026` | Create, edit, import, delete, restore, and view history |
| Viewer | `demo-viewer` | `PolicyFlowViewer!2026` | Read-only policy access |

**Public demo accounts:** this disposable environment contains synthetic data only.
Changes reset when the service restarts. These credentials are intentionally public
and available only with the `demo` profile. Never use personal or confidential data.

For local demo access, run `webserver start` and open `http://localhost:5173`.

## Project structure

```
PolicyAdmin/
├── backend/                Spring Boot API (Java 21 / Maven)
│   └── src/main/java/com/profilenexus/
│       ├── controller/      HTTP API endpoints
│       ├── service/         business logic, validation, CSV parsing
│       ├── repository/      database access
│       ├── entity/          JPA entities and domain enums
│       ├── dto/             API request, response, and validation data
│       ├── exception/       exceptions and global error handling
│       └── config/          security, password encoder, CORS, startup seeding
├── frontend/                React + Vite app
│   └── src/
│       ├── api/              fetch wrapper for the policies API
│       └── components/       PolicyList (left pane), PolicyDetail (right pane)
├── assignments/              the 6 candidate assignment briefs
├── scripts/                  convenience run scripts (macOS/Linux + Windows)
└── local-setup.md            prerequisites and step-by-step run instructions
```

## What's already built

- Full CRUD for insurance policies: list, create, edit, delete, backed by validation and uniqueness checks on policy number.
- A split-view UI: policy list on the left, add/edit form on the right. Selecting a row loads it into the form; "+ Add policy" opens a blank one.
- Consistent error responses (`ApiError`) for validation failures, missing records, and duplicate emails.
- A handful of seeded policies on startup so the UI isn't empty on first run.
- One integration test class (`PolicyControllerTest`) as a pattern to extend.

## What's intentionally not built

Each of these is a separate timed assignment under `assignments/`, so none of it is pre-built:

1. [Search, sort & filter](assignments/assignment-1-search-sort-filter.md)
2. [CSV import + preview](assignments/assignment-2-csv-import-preview.md)
3. [Authentication + RBAC](assignments/assignment-3-authentication-rbac.md)
4. [Soft delete + restore](assignments/assignment-4-soft-delete-restore.md)
5. [Audit history](assignments/assignment-5-audit-history.md)
6. [Health endpoint + structured logging](assignments/assignment-6-health-structured-logging.md)

Each brief is self-contained: a story, what "done" looks like, constraints, and the deliverable expected. Candidates can be handed one, several, or all six depending on the interview's time budget.

## Getting started

See [local-setup.md](local-setup.md) for prerequisites and run instructions.

## API reference (baseline)

| Method | Path              | Description          |
|--------|-------------------|-----------------------|
| GET    | `/api/policies`      | List all policies        |
| GET    | `/api/policies/{id}` | Get one policy           |
| POST   | `/api/policies`      | Create a policy          |
| PUT    | `/api/policies/{id}` | Update a policy          |
| DELETE | `/api/policies/{id}` | Delete a policy          |

Request/response body:

```json
{
  "policyNumber": "POL-1024",
  "customerName": "Jordan Ellis",
  "email": "jordan.ellis@acme.dev",
  "policyType": "AUTO",
  "coverageAmount": 500000,
  "premium": 1850,
  "status": "ACTIVE",
  "effectiveDate": "2024-01-01",
  "renewalDate": "2025-01-01"
}
```

`policyType` is one of `AUTO`, `HOME`, `LIFE`, `HEALTH`, `COMMERCIAL`; `status` is one of `ACTIVE`, `PENDING`, `RENEWAL_DUE`, `CANCELLED`, `CLAIMED`.

### Policy search

`GET /api/policies?name=patel&email=acme.dev&policyNumber=POL-200` filters policies by customer name, email, and policy number. Each parameter is optional and uses case-insensitive partial matching. When multiple parameters are supplied, all must match. Leading and trailing whitespace is ignored; blank parameters are ignored. Omitting all parameters returns all policies; no matches returns `[]`. Search text is literal, including `%` and `_`.

Add `sort=policyNumber,asc` or `sort=policyNumber,desc` to sort by policy number alphabetically in ascending or descending order. `sort=policyNumber` defaults to ascending. Sorting works with the search parameters, for example `GET /api/policies?email=acme.dev&sort=policyNumber,desc`. Omitting `sort` or providing a blank value keeps the existing list order. Unsupported sort fields or directions return `400 Bad Request`.

In the policy list, select **Policy number**, **Customer name**, or **Email**, enter a value, and click **Search** (or press Enter). **Clear search** restores the full list while keeping the chosen sort order. Click the **Policy number** column heading to toggle ascending and descending order; its arrow shows the current direction. Searches and sorting are applied by the API and remain active after creating, updating, or deleting a policy.

Run frontend API tests with `npm test` from `frontend/`, and verify the production bundle with `npm run build`.
