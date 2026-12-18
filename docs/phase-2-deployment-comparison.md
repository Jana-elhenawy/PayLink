# Deployment Comparison: Local, Cloud VM and Managed Containers

**PayLink · Phase 2 · Deliverable 7** · Branch `main` @ `fa71e0c` · 18 December 2026

**Evidence note.** The repository contains only a local deployment (`docker-compose.yml`: `sqlserver`, `db-init`, `app`; health check `/actuator/health`). No cloud deployment exists, and none is claimed. Cloud options are design assessments. Current provider prices could not be retrieved in this environment, so cost is compared qualitatively and no dollar figure is given; the unsourced USD ranges in `docs/deployment-and-rollback.md` were not reused. Cost levels are relative, and should be priced with the AWS Pricing Calculator before any decision.

| Criterion | A. Local (Docker Compose) | B. Cloud VM (AWS EC2) | C. Managed containers (AWS ECS Fargate + RDS for SQL Server) |
|---|---|---|---|
| **What runs** | App jar (`eclipse-temurin:21-jre`) and `mssql/server:2022-latest` containers on one host; mock billers run inside the app (`mock-billers` profile). | The same `docker compose` stack on one Linux instance, or the app on EC2 with SQL Server on RDS. | App image in ECR run as a Fargate service behind a load balancer; SQL Server on RDS (keeps the T-SQL, Flyway and trigger design unchanged). |
| **Initial setup** | Minutes: `cp .env.example .env`, `docker compose up --build`. | Hours: instance, Docker, security groups, TLS, DNS, volume or RDS. | Days: VPC, subnets, ECR, task definition, ALB, IAM roles, RDS, secrets. |
| **Estimated cost** | None beyond the host machine. | Low to moderate; a small always-on instance plus storage. | Moderate to high; per-task compute, load balancer and a managed SQL Server (licensing is part of the RDS price model). |
| **Scalability** | One host; vertical only. | Manual: bigger instance or more VMs behind a load balancer. | Service auto-scaling of tasks; RDS storage and instance scaling. |
| **Availability** | Single point of failure; `restart: unless-stopped` only. | Single instance unless duplicated; patching causes downtime. | Tasks replaced on failed health check, spread over zones; Multi-AZ RDS optional. |
| **Maintenance** | Team patches images and host. | Team patches OS, Docker and SQL Server (if self-managed) and runs backups. | Provider patches platform and RDS; automated snapshots. Team owns image updates. |
| **Security responsibility** | Entirely the team. `.env` password; the `X-Caller-Id` guard (ADR-003) is not suitable for public exposure. | Team owns OS, firewall, TLS, secrets and database hardening. | Shared: provider secures the platform; team owns IAM, network rules, secrets and the application. |
| **Deployment complexity** | Lowest. Rollback documented: check out the previous tag, `docker compose up -d --build app`. | Medium; scripted pulls or SSH. | Highest; needs infrastructure-as-code and a pipeline deploy stage. |
| **Production suitability** | Development and demos only. | Acceptable for a small pilot with backups and monitoring. | Best fit for production and growth. |

**PayLink-specific constraints (from the code).** (1) Two `@Scheduled` jobs (`NotificationRetryScheduler`, `UnknownPaymentRetryScheduler`) have no distributed lock in the repository (no ShedLock or `SKIP LOCKED` was found), so run **one app instance** until that is added and tested. (2) The `X-Caller-Id` guard must be replaced by real authentication, and default secrets in `docker-compose.yml` (`local-electroco-secret`, `local-topupnet-secret`) and `trustServerCertificate=true` must be changed, before any public deployment. (3) The CI workflow performs no image build or deploy, so any cloud option needs a new deploy stage.

**Recommendation.** *Development and testing:* keep **A**; it is already automated, documented and free. *Small initial production:* **B**, one VM with the database on RDS (or backed-up volume), because it needs the least change and matches the single-instance limit above. *Future growth:* **C**, after authentication, scheduler locking and a CI deploy stage exist. The modular monolith deploys as one image, so C adds operations tooling, not a redesign.

**Sources to consult for pricing (not retrieved):** aws.amazon.com/ec2/pricing · aws.amazon.com/fargate/pricing · aws.amazon.com/rds/sqlserver/pricing · calculator.aws
