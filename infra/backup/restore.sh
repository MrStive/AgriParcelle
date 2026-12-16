#!/usr/bin/env bash
set -euo pipefail

# Restauration complète AgriParcelle (PostgreSQL/PostGIS + MinIO) depuis une archive chiffrée.

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <chemin/agriparcelle-backup-YYYYMMDDTHHMMSSZ.tar.gz.enc>" >&2
  exit 1
fi

BACKUP_FILE="$1"
POSTGRES_CONTAINER="${POSTGRES_CONTAINER:-agriparcelle-postgres}"
MINIO_CONTAINER="${MINIO_CONTAINER:-agriparcelle-minio}"
DB_NAME="${DB_NAME:-agriparcelle_db}"
DB_USER="${DB_USER:-agriparcelle}"
MINIO_DATA_DIR="${MINIO_DATA_DIR:-}"

if [[ ! -f "${BACKUP_FILE}" ]]; then
  echo "[ERREUR] Archive introuvable : ${BACKUP_FILE}" >&2
  exit 1
fi

if [[ -z "${BACKUP_ENCRYPTION_KEY:-}" ]]; then
  echo "[ERREUR] BACKUP_ENCRYPTION_KEY doit être défini dans l'environnement." >&2
  exit 1
fi

export BACKUP_ENCRYPTION_KEY

START_EPOCH="$(date +%s)"
WORK_DIR="$(mktemp -d "/tmp/agriparcelle-restore-XXXXXX")"
cleanup() {
  rm -rf "${WORK_DIR}"
}
trap cleanup EXIT

if [[ -f "${BACKUP_FILE}.sha256" ]]; then
  echo "[1/5] Vérification de l'empreinte SHA-256 de l'archive chiffrée..."
  (
    cd "$(dirname "${BACKUP_FILE}")"
    sha256sum -c "$(basename "${BACKUP_FILE}").sha256"
  )
fi

echo "[2/5] Déchiffrement AES-256-CBC..."
openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 \
  -in "${BACKUP_FILE}" \
  -out "${WORK_DIR}/bundle.tar.gz" \
  -pass env:BACKUP_ENCRYPTION_KEY

tar -xzf "${WORK_DIR}/bundle.tar.gz" -C "${WORK_DIR}"

echo "[3/5] Contrôle d'intégrité des composants internes..."
(
  cd "${WORK_DIR}"
  sha256sum -c SHA256SUMS
)

echo "[4/5] Restauration PostgreSQL/PostGIS (${POSTGRES_CONTAINER}/${DB_NAME})..."
docker exec -i "${POSTGRES_CONTAINER}" \
  psql -U "${DB_USER}" -d postgres -v ON_ERROR_STOP=1 <<SQL
SELECT pg_terminate_backend(pid)
FROM pg_stat_activity
WHERE datname = '${DB_NAME}' AND pid <> pg_backend_pid();
DROP DATABASE IF EXISTS "${DB_NAME}";
CREATE DATABASE "${DB_NAME}" OWNER "${DB_USER}";
SQL

docker exec -i "${POSTGRES_CONTAINER}" \
  psql -U "${DB_USER}" -d "${DB_NAME}" -v ON_ERROR_STOP=1 -c "CREATE EXTENSION IF NOT EXISTS postgis;"

docker exec -i "${POSTGRES_CONTAINER}" \
  pg_restore -U "${DB_USER}" -d "${DB_NAME}" --no-owner --no-privileges --exit-on-error \
  < "${WORK_DIR}/postgres.dump"

docker exec "${POSTGRES_CONTAINER}" \
  psql -U "${DB_USER}" -d "${DB_NAME}" -tAc "SELECT PostGIS_Version();" > /dev/null

echo "[5/5] Restauration des objets MinIO..."
if [[ -n "${MINIO_DATA_DIR}" ]]; then
  mkdir -p "${MINIO_DATA_DIR}"
  find "${MINIO_DATA_DIR}" -mindepth 1 -delete
  tar -xzf "${WORK_DIR}/minio-data.tar.gz" -C "${MINIO_DATA_DIR}"
else
  mkdir -p "${WORK_DIR}/minio-raw"
  tar -xzf "${WORK_DIR}/minio-data.tar.gz" -C "${WORK_DIR}/minio-raw"
  docker exec "${MINIO_CONTAINER}" sh -c "rm -rf /data/*"
  docker cp "${WORK_DIR}/minio-raw/." "${MINIO_CONTAINER}:/data/"
fi

END_EPOCH="$(date +%s)"
ELAPSED="$((END_EPOCH - START_EPOCH))"
echo "Restauration terminée avec succès en ${ELAPSED} s (objectif RTO <= 14400 s)."
