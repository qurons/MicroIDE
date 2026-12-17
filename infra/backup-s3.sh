#!/usr/bin/env bash
# Production RustFS/S3 object storage backup script for MicroIDE (P1-15, 14-day retention).
# Example cron (03:15 daily):
#   15 3 * * * /opt/microide/infra/backup-s3.sh >> /var/log/microide-backup.log 2>&1
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-/var/backups/microide}"
S3_VOLUME="${S3_VOLUME:-infra_microide_s3_data}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"

mkdir -p "$BACKUP_DIR"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT="$BACKUP_DIR/microide_s3_${STAMP}.tar.gz"

docker run --rm \
  -v "${S3_VOLUME}:/data:ro" \
  -v "${BACKUP_DIR}:/backup" \
  alpine:3.21 \
  tar -czf "/backup/$(basename "$OUT")" -C /data .

test -s "$OUT"
gzip -t "$OUT"
find "$BACKUP_DIR" -name 'microide_s3_*.tar.gz' -mtime +"$RETENTION_DAYS" -delete
echo "[$(date -u +%FT%TZ)] S3 backup written & verified: $OUT ($(du -h "$OUT" | cut -f1))"
