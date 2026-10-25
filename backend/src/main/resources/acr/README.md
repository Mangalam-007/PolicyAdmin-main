# ACR seed CSVs

These files describe the proposed database-driven mappings for the current policy
APIs. They are seed data, not an export of the running database. The application
currently neither reads these files nor uses the ACR tables for authorization.

## Roles and inheritance

- ADMIN (`Admin`) includes POLICY_VIEWER (`Policy - View`) and POLICY_UPDATE (`Policy - Update`).
- VIEWER (`Viewer`) includes POLICY_VIEWER (`Policy - View`).
- POLICY_VIEWER grants policy GET endpoints, including list/search/sort.
- POLICY_UPDATE grants create, update, delete, CSV preview, and CSV commit.

Login, logout, CSRF, and current-user endpoints remain governed by the authentication
configuration, rather than these policy grants. Patterns use application-relative
paths without the host or query string. The future authorization manager must
support these patterns and deny requests without a matching grant.

## User assignments

USER_ACR_ROLE.csv intentionally contains only its header: actual APP_USER IDs
are not known from source code and must not be guessed. Query your running database:

```sql
SELECT id, username, role FROM app_user;
```

For each existing user, add an assignment with that actual user_id and the matching
role_id (ADMIN = `Admin`, VIEWER = `Viewer`). Do not include passwords or password hashes.

## Loading

No CSV loader is implemented yet. ACR_ROLE uses a supplied string primary key
`acr_role_id`; role IDs must be treated as stable identifiers, not renamed display labels.
ACR_ENTRY_POINT.csv defines reusable policy endpoints. ACR_ROLE_ENTRY_POINT.csv
contains only role_id and acr_entry_id: together they form its composite primary
key, with foreign keys to ACR_ROLE and ACR_ENTRY_POINT. HTTP methods and URL
patterns are stored only in ACR_ENTRY_POINT.
When adding a loader, load roles and entry points before links and load
user assignments only after the referenced users exist. The IDs in these files are
consistent seed identifiers for a new database; existing numeric role IDs require
a migration. Explicit identity inserts for the remaining numeric link IDs also
require keeping generated identity sequences in sync. Validate duplicate grants, foreign
keys, and inheritance cycles before applying the seed transaction.
