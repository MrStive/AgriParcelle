# Architecture AgriParcelle

Ce document décrit les décisions structurantes du backend et la manière dont les trois
applications du monorepo collaborent.

## Vue d'ensemble

```
┌────────────────┐        ┌────────────────┐
│  web (Vite)    │        │ mobile (Flutter)│
│  MapLibre GL   │        │  Material 3     │
└───────┬────────┘        └───────┬─────────┘
        │  HTTP/JSON + JWT        │
        └────────────┬────────────┘
                     ▼
        ┌──────────────────────────┐
        │   backend (Spring Boot)  │
        │  api → service → domain  │
        └────┬───────────┬─────────┘
             │           │
     ┌───────▼───┐   ┌───▼──────┐   ┌──────────────┐
     │PostgreSQL │   │  Redis   │   │ MinIO (S3)   │
     │ + PostGIS │   │ cache    │   │ attachments  │
     └───────────┘   └──────────┘   └──────────────┘
```

## Couches du backend

| Couche            | Package                         | Responsabilité                                            |
| ----------------- | ------------------------------- | --------------------------------------------------------- |
| API               | `api`                           | Implémente les interfaces générées, traduit HTTP ↔ métier |
| Application       | `service`                       | Orchestration, transactions, validation applicative       |
| Domaine           | `domain.<feature>`              | Agrégats, value objects, ports, invariants par feature    |
| Sécurité          | `security`                      | `CurrentUser`, contexte locataire, émission JWT           |
| Infrastructure    | `repositories`, `infrastructure`| Adaptateurs Spring Data JPA / S3                          |
| Configuration     | `config`                        | Sécurité, CORS, OpenAPI, beans techniques                 |

Règle de dépendance : `api → service → domain`, et les adaptateurs implémentent les ports du
domaine (`ParcelRepository`, `FarmRepository`, `UserRepository`, etc.). Le domaine ne
connaît ni Spring ni JPA au niveau de ses ports.

### Modèle de données

Neuf tables métier sont mappées par des entités JPA (`@EmbeddedId`, `SoftDeleteJpaEntity`,
`@SQLRestriction("c_deleted = false")`) et créées par Flyway :

| Table               | Rôle                                                        |
| ------------------- | ----------------------------------------------------------- |
| `t_user`            | Utilisateurs, email/téléphone, hash Argon2, rôle            |
| `t_farm`            | Exploitations agricoles et propriétaire                     |
| `t_parcel`          | Parcelles, géométrie `Polygon` SRID 4326, sol, superficie   |
| `t_crop`            | Catalogue des cultures                                      |
| `t_crop_cycle`      | Cycles de culture par parcelle                              |
| `t_cultural_stage`  | Étapes culturales d'un cycle                                |
| `t_stage_input`     | Intrants appliqués à une étape                              |
| `t_stage_photo`     | Photos rattachées à une étape (clé objet S3/MinIO)          |
| `t_harvest`         | Récoltes d'un cycle                                         |

Une table technique `t_refresh_token` stocke les refresh tokens hachés (SHA-256) avec leur
date de révocation/expiration.

### Agrégat `Parcel`

```
Parcel
├── id            ParcelId (UUID)
├── name          ParcelName (value object validé)
├── farmId        FarmId (rattachement multi-tenant)
├── cropType      CropType (MAIZE, COCOA, …)
├── status        ParcelStatus (ACTIVE, FALLOW, HARVESTED, ARCHIVED)
├── areaHectares  BigDecimal (> 0)
├── perimeterM    BigDecimal (périmètre en mètres)
├── soilType      SoilType (FERRALSOL, HYDROMORPHIC, …)
├── boundary      Polygon JTS (SRID 4326)
└── createdAt     Instant
```

L'entité étend `SoftDeleteJpaEntity` (version optimiste + colonne `c_deleted`).
`@SQLRestriction("c_deleted = false")` est porté par l'entité concrète : Hibernate n'hérite pas
cette restriction depuis un `@MappedSuperclass`.

## OpenAPI-first

`backend/openapi/main.yaml` est la source de vérité du contrat. La tâche Gradle
`mainOpenApiGenerate` produit :

- les interfaces `AuthApi`, `FarmApi`, `ParcelApi`, `HealthApi` dans
  `cm.domeni.generated.agriparcelle.api` ;
- les DTO (`AuthTokensDTO`, `FarmDTO`, `ParcelDTO`, `CreateParcelDTO`, `GeoJsonPolygonDTO`, …)
  avec setters fluides.

Les ressources Spring implémentent ces interfaces, ce qui garantit que le code et la
documentation OpenAPI ne peuvent pas diverger. Les modèles générés sont exclus de Spotless et
d'ErrorProne.

Points d'attention :

- `GeoJsonPolygonDTO.coordinates` est typé `List<List<List<Double>>>` ;
- les enums générés (`CropTypeDTO`, `ParcelStatusDTO`) sont convertis par MapStruct vers les
  enums du domaine ;
- la conversion GeoJSON ↔ JTS est centralisée dans `ParcelMapper` (fermeture d'anneau,
  validation topologique, SRID 4326).

## Persistance géospatiale

- PostgreSQL 16 + PostGIS 3.4, image `postgis/postgis:16-3.4-alpine`.
- Hibernate Spatial sérialise les géométries JTS ; la colonne est
  `geometry(Polygon, 4326)`.
- Index GiST sur `c_boundary` pour les futures requêtes spatiales (intersection, proximité).
- Migrations Flyway versionnées (`db/migration/V*__*.sql`), `ddl-auto: validate`.

## Sécurité

- Émission et vérification de JWT RS256 (`JwtTokenIssuer`, `JwtSecurityProperties`) :
  `POST /api/v1/auth/login` authentifie par email/mot de passe Argon2id, émet un access token
  (15 min) et un refresh token opaque (7 jours) stocké haché en SHA-256.
- `POST /api/v1/auth/refresh` effectue une rotation : l'ancien refresh token est révoqué et
  tout nouvel essai avec celui-ci est rejeté en `401`.
- Resource server OAuth2 JWT configuré par `SecurityConfig` ; le claim `role` est converti en
  autorités `ROLE_*` et les règles `@PreAuthorize` appliquent le RBAC (`farm:read`,
  `farm:write`, `parcel:read`, `parcel:write`).
- `TenantContext` / `CurrentUserProvider` résolvent le locataire à partir du claim `farm_id`
  et des règles métier : les utilisateurs non-admin restent confinés à leur exploitation.
- Seuls `/api/v1/health`, `/api/v1/auth/login`, `/api/v1/auth/refresh`, Actuator
  (`health`, `info`) et Swagger/OpenAPI sont publics ; tout le reste exige un jeton valide
  (issuer + audience vérifiés).
- La paire RSA de démonstration est empaquetée dans
  `backend/src/main/resources/security/` ; en production, surchargez
  `JWT_PUBLIC_KEY_LOCATION` / `JWT_PRIVATE_KEY_LOCATION` via des secrets.
- CORS restreint aux origines listées dans `agriparcelle.cors.allowed-origins`.

## Gestion des erreurs

`ApiExceptionHandler` traduit les exceptions en `ApiError` :

| Exception                        | HTTP | Code                        |
| -------------------------------- | ---- | --------------------------- |
| `InvalidCredentialsException` / `InvalidRefreshTokenException` | 401 | `AGRIPARCELLE-401-001` / `-002` |
| `ForbiddenOperationException` / `AccessDeniedException` | 403 | `AGRIPARCELLE-403-001` / `-002` |
| `ParcelNotFoundException`        | 404  | `AGRIPARCELLE-404-001`      |
| `FarmNotFoundException` / `UserNotFoundException` | 404 | `AGRIPARCELLE-404-002` / `-003` |
| `InvalidParcelPayloadException`  | 400  | `AGRIPARCELLE-400-002`      |
| `InvalidFarmPayloadException`    | 400  | `AGRIPARCELLE-400-003`      |
| `Validation Bean Validation`     | 400  | `AGRIPARCELLE-400-VALIDATION` |
| Exception non gérée              | 500  | `AGRIPARCELLE-500-001`      |

Chaque réponse contient `timestamp`, `path` et `traceId` (propagé par `TraceIdFilter` et le
MDC, utile pour corréler les logs).

## Stratégie de test

| Niveau            | Outils                                              | Périmètre                          |
| ----------------- | --------------------------------------------------- | ---------------------------------- |
| Unitaire          | JUnit 5 + Mockito + AssertJ                         | factory, fetcher, service, mapper  |
| Contrôleur        | RestAssured MockMvc / MockMvc standalone            | ressources, handler d'exceptions   |
| Intégration       | `@SpringBootTest` + Testcontainers PostGIS          | sécurité, API réelle, géométries   |
| Frontend          | Vitest + Testing Library                            | rendu du tableau de bord           |
| Mobile            | `flutter_test`                                      | écran d'accueil et gateway         |

Les tests d'intégration partagent un unique conteneur PostGIS (`PostgisContainer`) et
appliquent les migrations Flyway, y compris les données de démonstration. Ils couvrent
l'authentification, la rotation des refresh tokens, le RBAC, le CRUD des exploitations,
l'isolation multi-tenant des parcelles et la persistance des neuf tables métier.

## Frontend web

- `src/api/client.ts` : client typé (`fetch`) pour `/health` et `/parcels`.
- `src/components/ParcelMap.tsx` : carte MapLibre, source GeoJSON, popups, ajustement de la
  vue aux emprises.
- `src/App.tsx` : état de santé de l'API, bascule vers les données de démonstration si l'API
  n'est pas joignable, calcul de la surface totale.

## Application mobile

- `AgriParcelleGateway` isole l'accès réseau, ce qui rend l'écran testable avec un faux
  gateway.
- L'URL de base est injectée via `--dart-define=API_BASE_URL=…` (par défaut
  `http://10.0.2.2:8080` pour l'émulateur Android).
- Le jeton est fourni via `--dart-define=API_TOKEN=…`.
