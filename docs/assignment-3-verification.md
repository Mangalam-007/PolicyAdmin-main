# Assignment 3: implementation and verification

Status: the assignment's sign-in and ADMIN/VIEWER RBAC vertical slice is complete.

## User flow

- The frontend checks `/api/auth/me` before loading policy data.
- Anonymous visitors see sign-in and registration forms.
- Registration creates a VIEWER, hashes the password on the backend, and returns
  to sign-in. Clients cannot select ADMIN during registration.
- Successful sign-in displays the account name, access level, and policies.
- ADMIN users can create, edit, delete, and import policies. VIEWER users can
  search, sort, select, and read policies, with editing controls unavailable.
- Sign-out invalidates the server session and unmounts the policy workspace.
- A protected API response with status 401 clears the workspace and requests
  sign-in again. A transient server error offers retry instead.
- POST/PUT/DELETE requests fetch a current CSRF token automatically, including
  login, registration, logout, CRUD, and CSV preview/commit. Passwords and session
  tokens are not persisted in localStorage or sessionStorage.

## Assignment acceptance criteria

| Criterion | Evidence |
| --- | --- |
| Reject anonymous protected requests | Authentication integration tests assert JSON 401 |
| Distinguish insufficient access | VIEWER writes and imports return JSON 403 with valid CSRF |
| Protect stored credentials | Tests verify BCrypt hashes, password matching, and JSON exclusion |
| Minimal sign-in and sign-out | UI forms, session restoration on reload, sign-out button and session invalidation tests |
| Preserve authorized CRUD | 34 HTTP controller tests, admin CRUD security test, browser policy edit |
| Do not commit credentials | Account passwords/hashes are supplied through environment configuration; public registration hashes submitted passwords |

## Verification performed

- All 67 backend tests pass, including authentication (8), registration (5), CRUD
  and search/sort (34), CSV integration (9), CSV validation (8), and local H2
  security (3).
- All 23 frontend API tests pass, covering credentials encoding, CSRF headers,
  token renewal, registration payload, logout, errors, and session-expiry events.
- Production frontend build passes.
- Browser verification against disposable servers confirmed: invalid credentials
  error, admin sign-in, policy update, persistence after reload, sign-out, viewer
  read-only controls, account registration, and sign-in of the new viewer.
- Browser verification used an isolated database and host; existing application
  data was not modified. Temporary QA servers were stopped afterward.

Run automated checks from the project root (Java 21 and Maven required):

```sh
mvn -f backend/pom.xml test
npm --prefix frontend test
npm --prefix frontend run build
```

## Running the application

Start the backend with `webserver start` and the frontend with
`npm --prefix frontend run dev`. Open `http://localhost:5173`.
Configure initial admin accounts using `APP_ADMIN_USERNAME` and
`APP_ADMIN_PASSWORD_HASH`. Public registration provides read-only access. Account
usernames are case-sensitive. The default H2 database is in memory and resets on
restart, so users must be provisioned again. The optional `local` profile enables
H2 console access; it is not needed for the normal UI.

`POLICY_API_TARGET` can override the Vite development proxy target for an isolated
test server; it defaults to `http://localhost:8080`.

## Scope and limitations

- Runtime authorization uses the existing ADMIN/VIEWER rules. The experimental
  ACR tables/CSV files are not loaded or used for authorization. Configurable role
  inheritance and startup synchronization are a separate extension.
- No account administration, password reset, MFA, or policy ownership restrictions
  were added: these are outside the requested basic authentication/RBAC slice.
- H2 in-memory storage is retained from the starter application; persistence across
  restarts and production deployment/session infrastructure are separate work.
- UI visibility improves usability; the backend remains authoritative for access.
