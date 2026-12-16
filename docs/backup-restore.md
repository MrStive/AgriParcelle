# Sauvegarde chiffrée et procédure de restauration — AgriParcelle

## 1. Objectifs de continuité d'activité

- **RPO ≤ 24 h** : exécution quotidienne automatisée à `02:00 UTC` via [agriparcelle-backup.cron](../infra/backup/agriparcelle-backup.cron).
- **RTO ≤ 4 h** : restauration complète PostgreSQL/PostGIS + objets MinIO automatisée par [restore.sh](../infra/backup/restore.sh) (testée en quelques secondes sur jeu de recette).
- **Confidentialité au repos** : chiffrement symétrique **OpenSSL AES-256-CBC** avec dérivation **PBKDF2-SHA256 (600 000 itérations)** et sel aléatoire ; vérification d'intégrité à deux niveaux (`.sha256` externe + `SHA256SUMS` interne).

## 2. Préparation et installation du cron en production

1. Définissez dans `/opt/agriparcelle/.env` (permissions `600`, jamais versionné) :
   ```bash
   BACKUP_DIR=/var/backups/agriparcelle
   BACKUP_ENCRYPTION_KEY="<phrase-secrete-longue-32-caracteres-min>"
   BACKUP_RETENTION_DAYS=14
   DB_NAME=agriparcelle_db
   DB_USER=agriparcelle
   ```
2. Stockez une copie hors-site de `BACKUP_ENCRYPTION_KEY` (coffre-fort de mots de passe / KMS) : sans cette clé, les archives `.tar.gz.enc` sont irrécupérables.
3. Installez la tâche cron et testez un premier lancement manuel :
   ```bash
   sudo cp infra/backup/agriparcelle-backup.cron /etc/cron.d/agriparcelle-backup
   sudo chmod 644 /etc/cron.d/agriparcelle-backup
   set -a && source /opt/agriparcelle/.env && set +a
   ./infra/backup/backup.sh
   ```
4. Répliquez quotidiennement `/var/backups/agriparcelle/*.tar.gz.enc*` vers un stockage distant hors-site (ex. `rclone` / `rsync` SSH ou bucket S3 dédié avec verrouillage d'objet).

## 3. Procédure de restauration pas-à-pas

En cas d'incident matériel, corruption ou erreur humaine :

1. Arrêtez l'API applicative afin d'éviter toute écriture concurrente pendant la restauration :
   ```bash
   docker compose -f docker-compose.prod.yml stop backend
   ```
2. Vérifiez que PostgreSQL (`agriparcelle-postgres`) et MinIO (`agriparcelle-minio`) sont démarrés, puis chargez les variables d'environnement :
   ```bash
   set -a && source /opt/agriparcelle/.env && set +a
   ```
3. Exécutez `restore.sh` sur l'archive cible :
   ```bash
   ./infra/backup/restore.sh /var/backups/agriparcelle/agriparcelle-backup-YYYYMMDDTHHMMSSZ.tar.gz.enc
   ```
   Le script :
   - valide l'empreinte `.sha256` de l'archive chiffrée ;
   - déchiffre l'archive avec `BACKUP_ENCRYPTION_KEY` ;
   - contrôle `SHA256SUMS` pour `postgres.dump`, `minio-data.tar.gz` et `manifest.json` ;
   - recrée la base PostGIS, restaure le dump binaire `pg_restore` et vérifie `PostGIS_Version()` ;
   - restaure les fichiers du bucket MinIO et affiche le temps total écoulé (RTO).
4. Redémarrez `minio` (si restauré à chaud par volume) et `backend`, puis vérifiez l'état de santé :
   ```bash
   docker compose -f docker-compose.prod.yml restart minio
   docker compose -f docker-compose.prod.yml start backend
   curl -fsS https://${DOMAIN}/api/v1/health
   ```

## 4. Test automatisé de validation (backup + restore)

Le script [test_backup_restore.sh](../infra/backup/test_backup_restore.sh) exécute un scénario bout-en-bout complet sur un conteneur `postgis/postgis:16-3.4-alpine` éphémère et un répertoire MinIO simulé :

```bash
./infra/backup/test_backup_restore.sh
```

Il vérifie successivement le chiffrement AES-256-CBC, le rejet de toute mauvaise clé de déchiffrement, la destruction simulée de la table géospatiale et des photos, puis la restauration intègre des géométries (`ST_IsValid`, `ST_Area`) et des empreintes SHA-256 des photos MinIO.
