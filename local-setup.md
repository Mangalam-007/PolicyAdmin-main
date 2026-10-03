# Local Setup

## Prerequisites

- Java 21 JDK
- Maven 3.8 or later
- Node.js and npm (Node 18+ recommended)

Verify what's already installed:

```powershell
# Windows (PowerShell)
java -version
mvn -version
node --version
npm --version
```

```bash
# macOS / Linux
java -version
mvn -version
node --version
npm --version
```

## Option A: automated scripts (recommended)

From the project root, in two terminals:

```bash
# macOS / Linux
./scripts/run-backend.sh
./scripts/run-frontend.sh
```

```powershell
# Windows (PowerShell)
./scripts/run-backend.ps1
./scripts/run-frontend.ps1
```

## Option B: manual

**Terminal 1 - backend**

```bash
cd backend
mvn spring-boot:run
```

**Terminal 2 - frontend**

```bash
cd frontend
npm install
npm run dev
```

## Application URLs

| What            | URL                                     |
|-----------------|-------------------------------------------|
| Frontend         | http://localhost:5173                     |
| Backend API       | http://localhost:8080/api/policies        |
| H2 console        | http://localhost:8080/h2-console          |

H2 console connection details (in-memory, resets on every backend restart):

- JDBC URL: `jdbc:h2:mem:policyadmin`
- Username: `sa`
- Password: *(leave blank)*

The frontend uses the relative API path `/api`. Vite proxies that to `localhost:8080`, so use `localhost` consistently in the browser for both - mixing `localhost` and `127.0.0.1` across the two can cause CORS mismatches.

## Running backend tests

```bash
cd backend
mvn test
```

## Troubleshooting

- **Port 8080 or 5173 already in use** - stop whatever else is bound to that port, or change it (`server.port` in `backend/src/main/resources/application.yml`, or `server.port` in `frontend/vite.config.js` - update the proxy target too if you change the backend port).
- **Frontend shows "Couldn't reach the API"** - confirm the backend is running and reachable at `http://localhost:8080/api/policies` directly in the browser before debugging the frontend.
- **Data disappeared after restarting the backend** - expected. The database is in-memory (`jdbc:h2:mem:...`) and reseeds on every startup.
