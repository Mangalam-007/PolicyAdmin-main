# Deploy the disposable PolicyFlow demo

This image serves the built React UI and Spring Boot API from one HTTPS origin.
It keeps H2: policies, users, audit history, import previews, and login sessions reset
whenever the process restarts. Use synthetic demo data only.

## Deploy on Render

1. Push this repository to GitHub, excluding local credentials.
2. In Render, create a **Blueprint**, select the repository, and use `render.yaml`.
3. Deploy and open the service's generated HTTPS URL. The sign-in page displays
   shared demo credentials and buttons to fill either role:
   - Admin: `demo-admin` / `PolicyFlowAdmin!2026` (full access).
   - Viewer: `demo-viewer` / `PolicyFlowViewer!2026` (read-only access).

These public accounts are created only with the `demo` Spring profile. No private
admin hash is required. Existing Render services can remove `APP_ADMIN_USERNAME`
and `APP_ADMIN_PASSWORD_HASH`; the shared demo accounts use separate usernames.
Redeploy the updated code to show the credentials on the resume's existing link.

Alternatively, create a **Web Service**, choose the **Docker** runtime, use the
repository root as its build context, and set the environment variables from
`render.yaml` manually. Set health check path to `/actuator/health/readiness`.
The server binds to `0.0.0.0` and honors Render's `PORT` variable.

Render builds the image; no Docker Hub account or manual image push is required.
No Render resources are created just by adding these files.

## Run the same image locally

```bash
docker build -t policyflow-demo .
docker run --rm -p 8080:8080 -e SESSION_COOKIE_SECURE=false policyflow-demo
```

Open `http://localhost:8080` and select either demo role on the sign-in page.
The image enables the `demo` profile and creates both shared accounts automatically.

`SESSION_COOKIE_SECURE=false` is only for local HTTP. Leave it true on Render HTTPS.
React uses `/api` on the same origin; the Vite development server is not used.
Do not set a Render start command: the image already defines its entrypoint.

The runtime uses a JDK because H2 compiles the audit-protection trigger at startup.
The packaged JAR is extracted into classes and dependency JARs so H2's Java compiler
can resolve its API on the standard runtime classpath.
The image runs as a non-root user. Docker build stages skip backend tests; run them
before deployment:

```bash
mvn -f backend/pom.xml test
npm --prefix frontend test
```

## Verify after deployment

- `/` loads the login UI and its `/assets/` files.
- `/actuator/health/liveness` and `/actuator/health/readiness` return 200.
- `/api/policies` rejects anonymous requests.
- Register a viewer and verify it cannot delete or restore.
- As admin, test CRUD, CSV import, soft delete, restore, and the history API.
- H2 console and unrelated Actuator endpoints remain inaccessible.

Render free services sleep after inactivity; the next visit can take time to start.
Use one instance for this in-memory demo. Durable data or multiple instances need
a shared persistent database, migrations, and an appropriate session-storage strategy.

References: [Docker on Render](https://render.com/docs/docker),
[Blueprint configuration](https://render.com/docs/blueprint-spec),
[free-service limits](https://render.com/docs/free).

## Local development with demo logins

Run `webserver start` to launch the API with the demo profile and the React
frontend at `http://localhost:5173`. The launcher configures cookies for local
HTTP and allows the Vite origin. Both demo accounts above are available on the
sign-in page. After changing launcher configuration, run `webserver stop` and
then `webserver start` so the backend uses the updated settings.
