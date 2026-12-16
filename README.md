# AgriParcelle

Plateforme complète de **gestion cartographique de parcelles agricoles, d'itinéraires techniques et de rendements**, conçue avec une architecture modulaire **Offline-First**.

```
AgriParcelle/
├── backend/                  API Spring Boot 3.4 · Java 25 · PostGIS · Redis · MinIO · OpenAPI-first
├── web/                      Portail cartographique React 18 · TypeScript · Vite · MapLibre GL JS
├── mobile/                   Client terrain Flutter Offline-First (Drift/SQLCipher · flutter_map)
├── infra/
│   ├── traefik/              Politique TLS 1.3 stricte et en-têtes de sécurité HSTS
│   ├── monitoring/           Prometheus (scrape + règles 5xx / disque) et dashboards/alertes Grafana
│   └── backup/               Sauvegarde quotidienne chiffrée AES-256 (PostgreSQL/PostGIS + MinIO)
├── docs/                     Architecture, guide terrain et runbook de sauvegarde/restauration
├── docker-compose.yml        Environnement de développement local
├── docker-compose.prod.yml   Stack de production avec Traefik HTTPS TLS 1.3 & observabilité
└── Makefile
```

## Sommaire

- [Fonctionnalités](#fonctionnalités)
- [Architecture](#architecture)
- [Démarrage rapide (développement)](#démarrage-rapide-développement)
- [API & Swagger UI](#api--swagger-ui)
- [Build Mobile APK & IPA](#build-mobile-apk--ipa)
- [Déploiement Production (Docker + Traefik TLS 1.3)](#déploiement-production-docker--traefik-tls-13)
- [Observabilité & Alertes (Logs JSON, Prometheus, Grafana)](#observabilité--alertes-logs-json-prometheus-grafana)
- [Sauvegardes chiffrées (RPO ≤ 24 h, RTO ≤ 4 h)](#sauvegardes-chiffrées-rpo--24-h-rto--4-h)
- [Tests, couverture JaCoCo et sécurité](#tests-couverture-jacoco-et-sécurité)
- [Guides complémentaires](#guides-complémentaires)

## Fonctionnalités

- **Authentification JWT RS256 & multi-tenant** : `POST /api/v1/auth/login` et `POST /api/v1/auth/refresh` (access token 15 min, refresh token rotatif SHA-256 7 jours, mots de passe Argon2id), rôles `EXPLOITANT`, `AGRONOME`, `SUPERVISEUR`, `ADMIN` et cloisonnement strict par exploitation (`t_farm`).
- **Module SIG PostGIS** :
  - Polygones GeoJSON RFC 7946 (SRID 4326) validés par JTS (`isValid()`, fermeture, absence d'auto-intersection → `422 Unprocessable Entity`).
  - Détection de chevauchement intra-exploitation hors frontière partagée (`409 Conflict` avec l'ID de la parcelle en conflit).
  - Calcul géodésique en base (`ST_Area(geom::geography) / 10000` ha et `ST_Perimeter(geom::geography)` m).
  - Filtre d'idempotence Redis sur `X-Idempotency-Key` (UUID v4) pour sécuriser la synchronisation hors-ligne.
- **Cultures, étapes culturales & photos géolocalisées** :
  - Référentiel `/api/v1/crops` pré-peuplé via Flyway (`Maïs`, `Manioc`, `Cacao`, `Tomate`, `Riz`, `Banane plantain`).
  - Cycles culturaux avec génération automatique des 7 étapes prévisionnelles (`ET-01` à `ET-07`), suivi des interventions et intrants (`t_stage_input`).
  - Upload multipart S3/MinIO (AWS SDK v2) limité à 5 photos/étape, ≤ 5 Mo, JPEG/PNG/WebP vérifiés par magic bytes + métadonnées GPS/horodatage.
  - Endpoint `/api/v1/farms/{farmId}/alerts` pour les étapes à échéance ou en retard.
- **Rendements & exports multi-formats** :
  - Calcul exact du poids net marchand, rendement brut/net (`kg/ha` et `t/ha`), écart vs objectif (`%`) et coût unitaire.
  - Comparatifs multi-parcelles `/api/v1/farms/{farmId}/analytics/yields` et exports **PDF** (OpenPDF), **CSV UTF-8** (Apache Commons CSV) et **GeoJSON**.
- **Portail Web React + MapLibre GL JS** (`/web`) : carte interactive plan/satellite, dessin et édition temps réel avec gestion des erreurs `409`, fiche parcelle complète, tableau de bord analytique et exports.
- **Application Mobile Flutter Offline-First** (`/mobile`) : base locale Drift + SQLCipher, `sync_queue` (`PENDING_SYNC`, `SYNCED`, `CONFLICT`) avec synchronisation automatique dès le retour réseau, tuiles `flutter_map` en cache disque, tracé manuel et mode « Marche autour de la parcelle » (filtre GPS ≤ 10 m).

## Architecture

Le backend suit une architecture **hexagonale par fonctionnalité** (`api`, `config`, `domain`, `infrastructure`, `repositories`, `service`) pilotée par contrat OpenAPI ([`backend/openapi/main.yaml`](backend/openapi/main.yaml)). Voir [`docs/architecture.md`](docs/architecture.md) pour le détail complet.

## Démarrage rapide (développement)

Prérequis : Docker + Docker Compose, JDK 25 (ou toolchain Gradle), Node 20+, Flutter 3.44+.

```bash
cp .env.example .env          # ajuster les variables locales
make up                       # PostgreSQL/PostGIS, Redis, MinIO, backend
make health                   # GET /api/v1/health
```

Services locaux :

| Service            | URL                          |
| ------------------ | ---------------------------- |
| Backend + Swagger  | <http://localhost:8080> · `/swagger-ui.html` |
| Web (Vite)         | <http://localhost:5173> (`make web-dev`) |
| PostgreSQL/PostGIS | `localhost:5432`             |
| Redis              | `localhost:6379`             |
| MinIO API / UI     | <http://localhost:9000> / <http://localhost:9001> |

Comptes de démonstration (mot de passe `Password123!`) :
`exploitant@agriparcelle.cm`, `agronome@agriparcelle.cm`, `superviseur@agriparcelle.cm`, `admin@agriparcelle.cm` (exploitation 1) et `exploitant2@agriparcelle.cm` (exploitation 2).

## API & Swagger UI

- Contrat source : [`backend/openapi/main.yaml`](backend/openapi/main.yaml).
- Interface interactive Swagger UI : <http://localhost:8080/swagger-ui.html> (redirige vers `/swagger-ui/index.html`) et schéma OpenAPI JSON : <http://localhost:8080/v3/api-docs> (activé en dev via `EXPOSE_DOCS=true`, automatiquement désactivé en profil `prod`).

Principaux endpoints :

| Méthode | Chemin | Auth | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/health` | public | Santé de l'API et de PostgreSQL |
| `POST` | `/api/v1/auth/login` · `/refresh` | public | Authentification JWT RS256 et rotation |
| `GET`/`POST` | `/api/v1/farms` | JWT | Liste et création d'exploitations |
| `GET`/`POST` | `/api/v1/farms/{farmId}/parcels` | JWT | FeatureCollection GeoJSON / création SIG (`409` / `422`) |
| `PATCH`/`DELETE` | `/api/v1/parcels/{parcelId}` | JWT | Mise à jour / suppression logique parcelle |
| `GET` | `/api/v1/crops` | JWT | Catalogue des cultures de référence |
| `POST` | `/api/v1/parcels/{parcelId}/cycles` | JWT | Création cycle + 7 étapes (`ET-01..ET-07`) |
| `POST`/`PATCH` | `/api/v1/cycles/{cycleId}/stages` · `/api/v1/stages/{stageId}` | JWT | Interventions, coûts et intrants |
| `POST` | `/api/v1/stages/{stageId}/photos` | JWT | Upload photo S3/MinIO géolocalisée (max 5, ≤ 5 Mo) |
| `GET` | `/api/v1/farms/{farmId}/alerts` | JWT | Étapes à échéance ou en retard |
| `POST` | `/api/v1/cycles/{cycleId}/harvests` | JWT | Saisie de récolte (`X-Idempotency-Key`) |
| `GET` | `/api/v1/cycles/{cycleId}/yield` | JWT | Indicateurs de rendement (< 2 s) |
| `GET` | `/api/v1/farms/{farmId}/analytics/yields` | JWT | Comparatif multi-parcelles / cultures / saisons |
| `GET` | `/api/v1/farms/{farmId}/exports?format=pdf\|csv\|geojson` | JWT | Exports PDF, CSV UTF-8 et GeoJSON |

## Build Mobile APK & IPA

Dans [`mobile/`](mobile/) (voir aussi [`mobile/README.md`](mobile/README.md)) :

### 1. Initialisation des plateformes (première fois)

```bash
cd mobile
flutter create . --platforms=android,ios --org cm.domeni --project-name agriparcelle_mobile
flutter pub get
```

*(Configurer les permissions `ACCESS_FINE_LOCATION`, `CAMERA`, `POST_NOTIFICATIONS` dans `android/app/src/main/AndroidManifest.xml` et `NSLocationWhenInUseUsageDescription` / `NSCameraUsageDescription` dans `ios/Runner/Info.plist` comme détaillé dans [`mobile/README.md`](mobile/README.md)).*

### 2. Android (APK & App Bundle AAB)

```bash
# APK universel de distribution directe (production)
flutter build apk --release \
  --dart-define=API_BASE_URL=https://agriparcelle.example.cm

# APK découpés par ABI (taille réduite pour distribution terrain)
flutter build apk --release --split-per-abi \
  --dart-define=API_BASE_URL=https://agriparcelle.example.cm

# Android App Bundle (Google Play Store) — nécessite android/key.properties
flutter build appbundle --release \
  --dart-define=API_BASE_URL=https://agriparcelle.example.cm
```

Artefacts générés : `mobile/build/app/outputs/flutter-apk/app-release.apk` et `mobile/build/app/outputs/bundle/release/app-release.aab`.

### 3. iOS (IPA — sur macOS avec Xcode)

```bash
cd mobile
flutter build ipa --release \
  --export-options-plist=ios/ExportOptions.plist \
  --dart-define=API_BASE_URL=https://agriparcelle.example.cm
```

Artefact généré : `mobile/build/ios/ipa/agriparcelle_mobile.ipa` (ou `flutter build ios --release --no-codesign` en intégration continue sans certificat Apple).

## Déploiement Production (Docker + Traefik TLS 1.3)

Les images multi-stage sont définies dans [`backend/Dockerfile`](backend/Dockerfile) (`eclipse-temurin:25-jdk` → `eclipse-temurin:25-jre-alpine`, utilisateur non-root) et [`web/Dockerfile`](web/Dockerfile) (`node:22-alpine` → `nginxinc/nginx-unprivileged:1.27-alpine` + [`web/nginx.conf`](web/nginx.conf)).

1. Préparez la configuration production et les clés RSA JWT (sans fallbacks `change-me`) :
   ```bash
   cp .env.example .env
   mkdir -p infra/secrets/jwt
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out infra/secrets/jwt/jwt-private.pem
   openssl rsa -pubout -in infra/secrets/jwt/jwt-private.pem -out infra/secrets/jwt/jwt-public.pem
   chmod 600 infra/secrets/jwt/jwt-private.pem
   ```
2. Renseignez les secrets obligatoires dans `.env` (`DB_PASSWORD`, `REDIS_PASSWORD`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `DOMAIN`, `GRAFANA_DOMAIN`, `ACME_EMAIL`, `JWT_ISSUER`, `GRAFANA_ADMIN_PASSWORD`, `BACKUP_ENCRYPTION_KEY`).
3. Démarrez la stack avec Traefik v3.2 (redirection HTTP → HTTPS permanente et **TLS 1.3 minimum** configuré dans [`infra/traefik/dynamic.yml`](infra/traefik/dynamic.yml)) :
   ```bash
   docker compose -f docker-compose.prod.yml --env-file .env up -d --build
   ```

PostgreSQL, Redis, MinIO et Prometheus restent exclusivement sur les réseaux Docker internes (`internal` / `monitoring`), sans aucun port exposé publiquement.

## Observabilité & Alertes (Logs JSON, Prometheus, Grafana)

- **Logs JSON structurés** : [`backend/src/main/resources/logback-spring.xml`](backend/src/main/resources/logback-spring.xml) utilise `LogstashEncoder` en production pour émettre chaque ligne en JSON avec `service`, `timestamp`, `level`, `request_id` (injecté via [`TraceIdFilter.java`](backend/src/main/java/cm/domeni/agriparcelle/api/filter/TraceIdFilter.java)) et `user_id` (injecté via [`MdcUserFilter.java`](backend/src/main/java/cm/domeni/agriparcelle/api/filter/MdcUserFilter.java)).
- **Métriques Actuator & Prometheus** : `/actuator/prometheus` est scrappé toutes les 15 s par [`infra/monitoring/prometheus/prometheus.yml`](infra/monitoring/prometheus/prometheus.yml) avec `node-exporter`.
- **Alertes pré-configurées** ([`alert_rules.yml`](infra/monitoring/prometheus/alert_rules.yml) et [`alerts.yml`](infra/monitoring/grafana/provisioning/alerting/alerts.yml)) :
  - **Taux d'erreurs HTTP 5xx > 1 %** sur 5 minutes (`HighHttp5xxRate`, criticité `critical`).
  - **Occupation disque > 80 %** (`HighDiskUsage`, criticité `warning`).
- **Tableau de bord Grafana** : provisionné automatiquement (`infra/monitoring/grafana/provisioning/dashboards/agriparcelle-overview.json`) et exposé derrière Traefik sur `https://${GRAFANA_DOMAIN}`.

## Sauvegardes chiffrées (RPO ≤ 24 h, RTO ≤ 4 h)

- Scripts : [`infra/backup/backup.sh`](infra/backup/backup.sh), [`infra/backup/restore.sh`](infra/backup/restore.sh), [`infra/backup/agriparcelle-backup.cron`](infra/backup/agriparcelle-backup.cron) et test automatisé [`infra/backup/test_backup_restore.sh`](infra/backup/test_backup_restore.sh).
- Planification quotidienne à `02:00 UTC` (`RPO ≤ 24 h`), dump binaire `pg_dump` + archive MinIO, empreintes `SHA256SUMS`, chiffrement `OpenSSL AES-256-CBC` (`PBKDF2 600 000 itérations`) et rétention configurable.
- Procédure détaillée et commandes de restauration : [`docs/backup-restore.md`](docs/backup-restore.md).

## Tests, couverture JaCoCo et sécurité

```bash
make check                                      # Backend + Web + Mobile
./backend/gradlew -p backend spotlessApply check # Spotless + NullAway + Testcontainers + JaCoCo >= 80 %
./infra/backup/test_backup_restore.sh           # Validation E2E sauvegarde chiffrée & restauration
```

- **Couverture JaCoCo ≥ 80 %** vérifiée automatiquement sur le domaine métier et le SIG lors de `./gradlew check` (`85,64 %` instructions · `86,75 %` lignes mesurés).
- **Test E2E hors-ligne** ([`OfflineSyncAcceptanceE2eTest.java`](backend/src/test/java/cm/domeni/agriparcelle/api/OfflineSyncAcceptanceE2eTest.java)) : valide zéro doublon sur PostgreSQL/PostGIS après rejeu `X-Idempotency-Key` et concordance des rendements mobile ↔ API Java à `0,01` près.
- **Audit Spring Security** ([`SecurityAuditIntegrationTest.java`](backend/src/test/java/cm/domeni/agriparcelle/api/SecurityAuditIntegrationTest.java) & [`application-prod.yaml`](backend/src/main/resources/application-prod.yaml)) : en-têtes HTTP (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `CSP`, `Permissions-Policy`, `Cache-Control: no-store`), validation magic bytes/taille/nom des uploads, isolation RBAC multi-tenant et suppression des secrets par défaut en production.

## Guides complémentaires

- [`docs/architecture.md`](docs/architecture.md) — Architecture technique backend/web/mobile.
- [`docs/guide-terrain.md`](docs/guide-terrain.md) — Guide rapide d'utilisation terrain (mode marche GPS, hors-ligne, synchronisation, exports).
- [`docs/backup-restore.md`](docs/backup-restore.md) — Runbook de sauvegarde chiffrée et restauration d'urgence.
- [`mobile/README.md`](mobile/README.md) — Détails de configuration Android/iOS, SQLCipher et cache cartographique.

## Licence

Projet académique — usage pédagogique.
