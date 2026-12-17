# PayLink

## Local database initialization (clean volume)

PayLink uses Flyway migrations as the schema source of truth (`spring.jpa.hibernate.ddl-auto=validate`).
The SQL Server image does **not** create the `PayLink` database automatically.

1. Create `.env` from `.env.example` and set a strong `SA_PASSWORD`.
2. For a **clean** local database, start SQL Server and the init job:
   - `docker compose up -d sqlserver db-init`
   - `db-init` runs `docker/mssql/init/01-create-paylink-db.sql` (idempotent `CREATE DATABASE [PayLink]` if missing).
3. Start the app (runs Flyway on startup): `docker compose up -d --build app`
   or run locally with the same datasource env vars.

Notes:
- Do **not** delete existing Docker volumes/data automatically. To reset *intentionally*, remove only the PayLink volume you choose (e.g. `docker compose down -v` removes this compose project's volume). Avoid touching unrelated volumes.
- Flyway baselining is **not** enabled. Existing/non-empty databases must be handled with an explicit migration strategy (do not enable baseline-on-migrate without agreement).
- Health/startup ordering: `sqlserver` healthcheck passes only after SQL Server accepts queries; `db-init` waits for healthy SQL Server and completes successfully; `app` waits for `db-init` completion before starting Flyway/Hibernate validation.

