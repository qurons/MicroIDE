# MicroIDE Infrastructure

Full-stack local & staging stack (`docker-compose.yml`) running:
- **PostgreSQL 17** (`postgres:17-alpine`) with automatic Flyway migrations (`V1`–`V6`)
- **MinIO S3-compatible object storage** (pinned release tag) for firmware artifacts & project snapshots
- **MicroIDE Spring Boot Backend** (`backend/Dockerfile`, Java 21 non-root) + opt-in background `BuildWorkerRunner`

## Quick Start

```bash
cp infra/.env.example infra/.env
# Edit infra/.env with unique local passwords and >= 32-byte MICROIDE_JWT_SECRET
docker compose -f infra/docker-compose.yml --env-file infra/.env up --build
```

Verify readiness:
```bash
curl http://localhost:8080/actuator/health/readiness
curl http://localhost:8080/api/v1/boards
```

> **Security:** Never commit `infra/.env`. Production deployments inject secrets and OIDC JWKS settings (`MICROIDE_OIDC_JWKS_URL`, `MICROIDE_OIDC_ISSUER`, `MICROIDE_OIDC_AUDIENCE`) via secret manager / GitHub Environments.
