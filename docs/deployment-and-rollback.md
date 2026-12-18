# PayLink — Deployment Comparison & Rollback Guide

## 1. Deployment Comparison

| Aspect | Local JVM (`mvn spring-boot:run` / IntelliJ) | Docker Compose (`docker compose up -d`) |
|---|---|---|
| **Database** | Connects to `paylink-sqlserver` on `localhost:1433` | Connects to `sqlserver:1433` on internal Compose network |
| **Build & Startup** | Fast incremental compile; ideal for development/debugging | Multi-stage `Dockerfile` (`maven:3.9.9` -> `eclipse-temurin:21-jre`); reproducible production-like image |
| **Startup Ordering** | Developer starts `sqlserver db-init` first | Enforced automatically (`app` depends on `sqlserver` healthy + `db-init` completed) |
| **Health Check** | `GET http://localhost:8080/actuator/health` | Same endpoint exposed on port `8080` |

## 2. Health Check Verification
After deploying locally or via Docker Compose:
```bash
curl -f http://localhost:8080/actuator/health
```
Expected response (`200 OK`): `{"status":"UP"}`.

## 3. Safe Rollback Procedure
Because PayLink uses forward-only Flyway migrations (`V1`–`V6`, `V40`–`V43`) and persistent SQL Server volumes (`sqlserver_data`):
1. **Never delete the `sqlserver_data` volume** (`do not run docker compose down -v` in production/shared environments).
2. **Application rollback:**
   - Check out the previous known-good Git tag/commit (`git checkout <previous-tag>`).
   - Rebuild and restart only the `app` container:
     ```bash
     docker compose up -d --build app
     ```
   - Verify health via `GET http://localhost:8080/actuator/health`.
3. **Schema compatibility:** Keep all Flyway migrations backward-compatible (additive columns/tables/constraints) so a rolled-back application version can still run safely without destructive database downgrades.
