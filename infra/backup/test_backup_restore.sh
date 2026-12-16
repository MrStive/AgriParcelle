#!/usr/bin/env bash
set -euo pipefail

# Test automatisé de bout en bout de backup.sh et restore.sh :
# - Démarre un conteneur PostGIS éphémère + dossier MinIO simulé
# - Insère une parcelle géospatiale (SRID 4326) et une photo factice
# - Exécute backup.sh et vérifie le chiffrement (échec avec mauvaise clé)
# - Détruit la base et les fichiers MinIO
# - Exécute restore.sh et valide l'intégrité PostGIS + MinIO

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP_ROOT="$(mktemp -d "/tmp/agriparcelle-backup-test-XXXXXX")"
CONTAINER_NAME="agriparcelle-backup-test-$$"

cleanup() {
  docker rm -f "${CONTAINER_NAME}" >/dev/null 2>&1 || true
  rm -rf "${TMP_ROOT}"
}
trap cleanup EXIT

export BACKUP_DIR="${TMP_ROOT}/backups"
export MINIO_DATA_DIR="${TMP_ROOT}/minio-data"
export BACKUP_ENCRYPTION_KEY="TestPassphrase!2026#AgriParcelle"
export POSTGRES_CONTAINER="${CONTAINER_NAME}"
export DB_NAME="agriparcelle_test_db"
export DB_USER="agriparcelle"
export BACKUP_RETENTION_DAYS="7"

mkdir -p "${MINIO_DATA_DIR}/agriparcelle/farms/f1/stages/s1"
printf '\xFF\xD8\xFF\xE0JPEG-BACKUP-TEST' > "${MINIO_DATA_DIR}/agriparcelle/farms/f1/stages/s1/photo-1.jpg"
ORIGINAL_PHOTO_SHA="$(sha256sum "${MINIO_DATA_DIR}/agriparcelle/farms/f1/stages/s1/photo-1.jpg" | awk '{print $1}')"

echo "Démarrage du conteneur PostGIS éphémère ${CONTAINER_NAME}..."
docker run -d \
  --name "${CONTAINER_NAME}" \
  -e POSTGRES_DB="${DB_NAME}" \
  -e POSTGRES_USER="${DB_USER}" \
  -e POSTGRES_PASSWORD="test-password" \
  postgis/postgis:16-3.4-alpine >/dev/null

for _ in $(seq 1 30); do
  if docker exec "${CONTAINER_NAME}" pg_isready -U "${DB_USER}" -d "${DB_NAME}" >/dev/null 2>&1; then
    break
  fi
  sleep 1
done

docker exec -i "${CONTAINER_NAME}" psql -U "${DB_USER}" -d "${DB_NAME}" -v ON_ERROR_STOP=1 <<'SQL'
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE TABLE t_backup_probe (
  id INTEGER PRIMARY KEY,
  name TEXT NOT NULL,
  geom GEOMETRY(Polygon, 4326) NOT NULL
);
INSERT INTO t_backup_probe (id, name, geom)
VALUES (
  1,
  'Parcelle Test Sauvegarde',
  ST_GeomFromText('POLYGON((11.50 3.86, 11.51 3.86, 11.51 3.87, 11.50 3.87, 11.50 3.86))', 4326)
);
SQL

echo "Exécution de backup.sh..."
"${SCRIPT_DIR}/backup.sh"

ARCHIVE_FILE="$(find "${BACKUP_DIR}" -maxdepth 1 -name 'agriparcelle-backup-*.tar.gz.enc' | head -n 1)"
if [[ -z "${ARCHIVE_FILE}" ]]; then
  echo "[ERREUR] Aucune archive chiffrée générée." >&2
  exit 1
fi

echo "Vérification que l'archive chiffrée échoue avec une mauvaise clé..."
if BACKUP_ENCRYPTION_KEY="WrongKey!" openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 \
    -in "${ARCHIVE_FILE}" -out "${TMP_ROOT}/wrong.tar.gz" -pass env:BACKUP_ENCRYPTION_KEY >/dev/null 2>&1; then
  echo "[ERREUR] Le déchiffrement aurait dû échouer avec une mauvaise clé." >&2
  exit 1
fi

echo "Simulation de perte de données (suppression table + fichiers MinIO)..."
docker exec -i "${CONTAINER_NAME}" psql -U "${DB_USER}" -d "${DB_NAME}" -c "DROP TABLE t_backup_probe;"
rm -rf "${MINIO_DATA_DIR:?}"/*

echo "Exécution de restore.sh..."
"${SCRIPT_DIR}/restore.sh" "${ARCHIVE_FILE}"

RESTORED_ROW="$(docker exec "${CONTAINER_NAME}" psql -U "${DB_USER}" -d "${DB_NAME}" -tAc \
  "SELECT name || '|' || ST_IsValid(geom) || '|' || ROUND(ST_Area(geom::geography)::numeric, 2) FROM t_backup_probe WHERE id = 1;")"
echo "Ligne restaurée : ${RESTORED_ROW}"
if [[ "${RESTORED_ROW}" != Parcelle\ Test\ Sauvegarde\|true\|* ]]; then
  echo "[ERREUR] Données PostGIS restaurées invalides : ${RESTORED_ROW}" >&2
  exit 1
fi

RESTORED_PHOTO_SHA="$(sha256sum "${MINIO_DATA_DIR}/agriparcelle/farms/f1/stages/s1/photo-1.jpg" | awk '{print $1}')"
if [[ "${RESTORED_PHOTO_SHA}" != "${ORIGINAL_PHOTO_SHA}" ]]; then
  echo "[ERREUR] Empreinte MinIO divergente après restauration." >&2
  exit 1
fi

echo "TEST BACKUP & RESTORE REUSSI (PostGIS + MinIO chiffrés et vérifiés)."
