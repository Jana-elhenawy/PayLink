# PayLink — Deployment Comparison & Rollback Guide

## 1. Deployment Comparison (Local vs. Cloud Alternatives)

> **Assumptions & Estimates:** Cloud figures below are **illustrative monthly estimates** (USD, pay-as-you-go, US East / West Europe baseline pricing) assuming a single-region academic/MVP workload (~10–50 req/s peak, 20–50 GB SQL Server storage, 2 vCPU / 4 GB RAM app tier). Production HA, multi-region failover, and enterprise licensing increase costs significantly.

| Aspect | Local Docker Compose (`docker compose up -d`) | Cloud Option A: Azure Container Apps + Azure SQL Database (PaaS) | Cloud Option B: AWS ECS Fargate + Amazon RDS for SQL Server |
|---|---|---|---|
| **Runtime & DB** | `eclipse-temurin:21-jre` container + `mssql/server:2022-latest` container (`sqlserver_data` volume) | Managed serverless/dedicated container apps + managed Azure SQL (T-SQL compatible) | Serverless Fargate tasks + managed RDS SQL Server instance |
| **Estimated Monthly Cost** | **\$0** (local workstation electricity/compute only) | **~\$65–\$140/month** (est.: Container Apps ~\$25–\$40 + Azure SQL S1/GP Serverless ~\$40–\$100) | **~\$95–\$210/month** (est.: Fargate 1–2 tasks ~\$35–\$60 + RDS SQL Server Web/Express `db.t3.medium` ~\$60–\$150) |
| **Scalability** | Single-host vertical limits only | Auto-scaling HTTP replicas (0–N) + elastic DTU/vCore scaling on Azure SQL | ECS Service Auto Scaling + RDS vertical/storage scaling |
| **Availability** | Single point of failure (local Docker Desktop) | Zone-redundant replicas + 99.95%–99.99% Azure SQL SLA (with zone-redundant tier) | Multi-AZ Fargate tasks + optional Multi-AZ RDS mirroring |
| **Operational Complexity** | **Low** — single `docker-compose.yml` file | **Medium** — requires Azure Container Registry, Key Vault/env secrets, VNet/firewall rules | **Medium–High** — requires ECR, VPC subnets, security groups, ALB, Secrets Manager |
| **Security** | Local `.env` (`SA_PASSWORD`), `X-Caller-Id` header guard | Managed TLS ingress, Azure Key Vault, private VNet endpoints, Entra ID / managed identities | ALB TLS termination, AWS Secrets Manager, IAM task roles, private DB subnets |
| **Maintenance** | Manual container/image/OS updates | Platform-managed OS, runtime, and SQL patching + automated backups | Platform-managed Fargate & RDS patching + automated snapshots |

## 2. Health Check Verification
After deploying locally or via Docker Compose:
```bash
curl -f http://localhost:8080/actuator/health
```
Expected response (`200 OK`): `{"status":"UP"}`.

## 3. Safe Rollback Procedure
Because PayLink uses forward-only Flyway migrations (`V1`–`V11`, `V40`–`V43`) and persistent SQL Server volumes (`sqlserver_data`):
1. **Never delete the `sqlserver_data` volume** (`do not run docker compose down -v` in production/shared environments).
2. **Application rollback:**
   - Check out the previous known-good Git tag/commit (`git checkout <previous-tag>`).
   - Rebuild and restart only the `app` container:
     ```bash
     docker compose up -d --build app
     ```
   - Verify health via `GET http://localhost:8080/actuator/health`.
3. **Schema compatibility:** Keep all Flyway migrations backward-compatible (additive columns/tables/constraints) so a rolled-back application version can still run safely without destructive database downgrades.
