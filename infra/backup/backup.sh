#!/usr/bin/env bash
set -euo pipefail

# Sauvegarde quotidienne chiffrée AgriParcelle (PostgreSQL/PostGIS + MinIO)
# Objectifs SLA : RPO <= 24 h (cron quotidien), RTO <= 4 h.

BACKUP_DIR="${BACKUP_DIR:-/var/backups/agriparcelle}"
BACKUP_RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-14}"
POSTGRES_CONTAINER="${POSTGRES_CONTAINER:-agriparcelle-postgres}"
MINIO_CONTAINER="${MINIO_CONTAINER:-agriparcelle-minio}"
DB_NAME="${DB_NAME:-agriparcelle_db}"
DB_USER="${DB_USER:-agriparcelle}"
MINIO_DATA_DIR="${MINIO_DATA_DIR:-}"

if [[ -z "${BACKUP_ENCRYPTION_KEY:-}" ]]; then
  echo "[ERREUR] BACKUP_ENCRYPTION_KEY doit être défini dans l'environnement." >&2
  exit 1
fi

export BACKUP_ENCRYPTION_KEY

TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
mkdir -p "${BACKUP_DIR}"
chmod 700 "${BACKUP_DIR}"

WORK_DIR="$(mktemp -d "${BACKUP_DIR}/.staging-${TIMESTAMP}-XXXXXX")"
cleanup() {
  rm -rf "${WORK_DIR}"
}
trap cleanup EXIT

echo "[${TIMESTAMP}] 1/4 Dump PostgreSQL/PostGIS (${POSTGRES_CONTAINER}/${DB_NAME})..."
docker exec "${POSTGRES_CONTAINER}" \
  pg_dump -U "${DB_USER}" -d "${DB_NAME}" --format=custom --no-owner --no-privileges \
  > "${WORK_DIR}/postgres.dump"

echo "[${TIMESTAMP}] 2/4 Archivage des données MinIO..."
mkdir -p "${WORK_DIR}/minio-raw"
if [[ -n "${MINIO_DATA_DIR}" ]]; then
  if [[ ! -d "${MINIO_DATA_DIR}" ]]; then
    echo "[ERREUR] MINIO_DATA_DIR introuvable : ${MINIO_DATA_DIR}" >&2
    exit 1
  fi
  cp -a "${MINIO_DATA_DIR}/." "${WORK_DIR}/minio-raw/"
else
  docker cp "${MINIO_CONTAINER}:/data/." "${WORK_DIR}/minio-raw/"
fi
tar -czf "${WORK_DIR}/minio-data.tar.gz" -C "${WORK_DIR}/minio-raw" .
rm -rf "${WORK_DIR}/minio-raw"

echo "[${TIMESTAMP}] 3/4 Génération du manifeste et des empreintes SHA-256..."
cat > "${WORK_DIR}/manifest.json" <<EOF
{
  "application": "agriparcelle",
  "timestamp_utc": "${TIMESTAMP}",
  "database": "${DB_NAME}",
  "rpo_hours": 24,
  "rto_hours": 4,
  "cipher": "aes-256-cbc-pbkdf2-600000"
}
EOF

(
  cd "${WORK_DIR}"
  sha256sum postgres.dump minio-data.tar.gz manifest.json > SHA256SUMS
)

tar -czf "${WORK_DIR}/bundle.tar.gz" -C "${WORK_DIR}" \
  postgres.dump minio-data.tar.gz manifest.json SHA256SUMS

OUTPUT_FILE="${BACKUP_DIR}/agriparcelle-backup-${TIMESTAMP}.tar.gz.enc"
echo "[${TIMESTAMP}] 4/4 Chiffrement AES-256-CBC (PBKDF2 600k itérations)..."
openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt \
  -in "${WORK_DIR}/bundle.tar.gz" \
  -out "${OUTPUT_FILE}" \
  -pass env:BACKUP_ENCRYPTION_KEY
chmod 600 "${OUTPUT_FILE}"

(
  cd "${BACKUP_DIR}"
  sha256sum "$(basename "${OUTPUT_FILE}")" > "$(basename "${OUTPUT_FILE}").sha256"
)

find "${BACKUP_DIR}" -maxdepth 1 -type f \( -name "agriparcelle-backup-*.tar.gz.enc" -o -name "agriparcelle-backup-*.tar.gz.enc.sha256" \) -mtime +"${BACKUP_RETENTION_DAYS}" -delete

echo "[${TIMESTAMP}] Sauvegarde chiffrée terminée : ${OUTPUT_FILE}"
