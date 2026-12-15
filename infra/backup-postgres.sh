#!/usr/bin/env bash
# Daily PostgreSQL backup script for MicroIDE production Docker Compose stack (14-day retention).
# Example cron (03:00 daily):
#   0 3 * * * /opt/microide/infra/backup-postgres.sh >> /var/log/microide-backup.log 2>&1
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-/var/backups/microide}"
COMPOSE_FILE="${COMPOSE_FILE:-/opt/microide/infra/docker-compose.prod.yml}"
ENV_FILE="${ENV_FILE:-/opt/microide/infra/.env}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"

mkdir -p "$BACKUP_DIR"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT="$BACKUP_DIR/microide_${STAMP}.sql.gz"

# shellcheck disable=SC1090
source "$ENV_FILE"
docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" exec -T postgres \
  pg_dump -U "${DB_USER:-microide}" -d "${DB_NAME:-microide}" --no-owner --no-acl \
  | gzip -9 > "$OUT"

find "$BACKUP_DIR" -name 'microide_*.sql.gz' -mtime +"$RETENTION_DAYS" -delete
echo "[$(date -u +%FT%TZ)] Backup written: $OUT ($(du -h "$OUT" | cut -f1))"
