# MicroIDE Infrastructure & Production Deployment Guide

## 1. Local Development (`docker-compose.yml`)

```bash
cp infra/.env.example infra/.env
docker compose -f infra/docker-compose.yml --env-file infra/.env up --build
```

- Backend API: `http://localhost:8080/actuator/health/readiness`
- PostgreSQL 17: `localhost:5432`
- MinIO S3 Console: `http://localhost:9001`

---

## 2. Production VPS Deployment (`docker-compose.prod.yml`)

### Server Requirements
- **Minimum (MVP / 10–50 users):** Ubuntu 24.04 LTS (`x86_64` / `amd64`), 2 vCPU, 4 GB RAM, 40 GB NVMe SSD
- **Recommended (Production / 100–500 users):** Ubuntu 24.04 LTS (`x86_64` / `amd64`), 4 vCPU, 8 GB RAM, 80+ GB NVMe SSD
- **DNS:** Point an `A` record for your domain (e.g., `api.microide.uz`) to the server's public IPv4 address.
- **Firewall (UFW):** Allow only `22/tcp` (SSH), `80/tcp` (ACME/HTTPS redirect), and `443/tcp` (HTTPS). PostgreSQL, MinIO, and Backend ports are NOT exposed to the host.

### Deploy Steps

```bash
# 1. Install Docker Engine & Compose v2
curl -fsSL https://get.docker.com | sh

# 2. Configure firewall
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw --force enable

# 3. Clone repository and create secrets file
git clone https://github.com/qurons/MicroIDE.git /opt/microide
cd /opt/microide
cp infra/.env.example infra/.env

# Generate strong JWT secret & edit API_DOMAIN, DB_PASSWORD, S3 keys
openssl rand -base64 48
nano infra/.env

# 4. Launch production stack (auto-provisions HTTPS via Let's Encrypt, MinIO bucket, Flyway V1..V7, arduino-cli + AVR/ESP32)
docker compose -f infra/docker-compose.prod.yml --env-file infra/.env up -d --build

# 5. Verify live readiness over HTTPS
curl -fsS https://api.microide.uz/actuator/health/readiness
```

### Daily Database Backup

```bash
chmod +x /opt/microide/infra/backup-postgres.sh
# Add to crontab (`crontab -e`):
0 3 * * * /opt/microide/infra/backup-postgres.sh >> /var/log/microide-backup.log 2>&1
```

### Pointing Android App to Your Production Server

```bash
cd mobile
./gradlew :androidApp:assembleRelease -PbackendBaseUrl=https://api.microide.uz/api/v1
```
