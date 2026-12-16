package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;

import cm.domeni.agriparcelle.api.error.ApiError;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import cm.domeni.agriparcelle.support.JwtTestTokens;
import cm.domeni.generated.agriparcelle.dto.CreateCropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CreateCulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CreateHarvestDTO;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.CropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CropDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageStatusDTO;
import cm.domeni.generated.agriparcelle.dto.StagePhotoDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateCulturalStageDTO;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Suite de vérification d'audit Spring Security : en-têtes HTTP de sécurité, validation stricte des
 * uploads (MIME/magic bytes, taille max, assainissement des noms), authentification obligatoire et
 * contrôle RBAC inter-exploitations.
 */
class SecurityAuditIntegrationTest extends AbstractPostgisIntegrationTest {

  private static final byte[] VALID_JPEG =
      new byte[] {
        (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F', 0x00
      };

  @Test
  void apiResponsesShouldIncludeExplicitSecurityHeaders() {
    ResponseEntity<String> publicHealth = get("/api/v1/health", null, String.class);
    assertThat(publicHealth.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertSecurityHeaders(publicHealth.getHeaders());

    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    ResponseEntity<CropDTO[]> crops = get("/api/v1/crops", token, CropDTO[].class);
    assertThat(crops.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertSecurityHeaders(crops.getHeaders());
  }

  @Test
  void protectedEndpointsShouldRejectUnauthenticatedRequestsWith401() {
    assertThat(get("/api/v1/farms", null, ApiError.class).getStatusCode())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(get("/api/v1/crops", null, ApiError.class).getStatusCode())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(
            get("/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels", null, ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(
            get("/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/alerts", null, ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(
            get(
                    "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/exports?format=csv",
                    null,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void stagePhotoUploadShouldStrictlyValidateMagicBytesSizeAndFilename() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    UUID parcelId =
        createParcelInFarm(JwtTestTokens.FARM_ONE_ID, "Parcelle Audit Upload", 15.10, 4.00, token);
    CropDTO maize = findSeededCropByCode("MAIS", token);
    CropCycleDTO cycle =
        post(
                "/api/v1/parcels/" + parcelId + "/cycles",
                new CreateCropCycleDTO()
                    .cropId(maize.getId())
                    .season("AUDIT_2026")
                    .startDate(LocalDate.of(2026, 3, 1)),
                token,
                CropCycleDTO.class)
            .getBody();
    assertThat(cycle).isNotNull();
    CulturalStageDTO stage =
        post(
                "/api/v1/cycles/" + cycle.getId() + "/stages",
                new CreateCulturalStageDTO()
                    .name("Étape audit upload")
                    .status(CulturalStageStatusDTO.IN_PROGRESS),
                token,
                CulturalStageDTO.class)
            .getBody();
    assertThat(stage).isNotNull();

    // Contenu texte maquillé en image/jpeg -> 415 Unsupported Media Type
    ResponseEntity<ApiError> spoofedRes =
        postMultipart(
            "/api/v1/stages/" + stage.getId() + "/photos",
            "shell.php.jpg",
            "image/jpeg",
            "<?php system($_GET['cmd']); ?>".getBytes(StandardCharsets.UTF_8),
            Map.of(),
            token,
            Map.of(),
            ApiError.class);
    assertThat(spoofedRes.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);

    // Fichier > 5 Mo -> 413 Payload Too Large
    byte[] oversized = new byte[5 * 1024 * 1024 + 128];
    oversized[0] = (byte) 0xFF;
    oversized[1] = (byte) 0xD8;
    oversized[2] = (byte) 0xFF;
    ResponseEntity<ApiError> oversizedRes =
        postMultipart(
            "/api/v1/stages/" + stage.getId() + "/photos",
            "oversized.jpg",
            "image/jpeg",
            oversized,
            Map.of(),
            token,
            Map.of(),
            ApiError.class);
    assertThat(oversizedRes.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);

    // Traversée de chemin dans originalFilename -> assainissement strict
    ResponseEntity<StagePhotoDTO> sanitizedRes =
        postMultipart(
            "/api/v1/stages/" + stage.getId() + "/photos",
            "../../etc/..passwd.jpg",
            "image/jpeg",
            VALID_JPEG,
            Map.of(),
            token,
            Map.of(),
            StagePhotoDTO.class);
    assertThat(sanitizedRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(sanitizedRes.getBody()).isNotNull();
    assertThat(sanitizedRes.getBody().getOriginalFilename())
        .isEqualTo("passwd.jpg")
        .doesNotContain("..")
        .doesNotContain("/");
    assertThat(sanitizedRes.getBody().getStorageKey())
        .startsWith("farms/" + JwtTestTokens.FARM_ONE_ID + "/stages/" + stage.getId() + "/")
        .endsWith(".jpg");
  }

  @Test
  void rbacAndCrossFarmIsolationShouldBeEnforcedAcrossModules() {
    String farm1Exploitant = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    String farm2Exploitant = loginAccessToken(JwtTestTokens.OTHER_EXPLOITANT_EMAIL);
    String superviseur = loginAccessToken(JwtTestTokens.SUPERVISEUR_EMAIL);

    UUID farm2ParcelId =
        createParcelInFarm(
            JwtTestTokens.FARM_TWO_ID, "Parcelle Ferme 2 Audit", 15.15, 4.00, farm2Exploitant);
    CropDTO maize = findSeededCropByCode("MAIS", farm2Exploitant);
    CropCycleDTO farm2Cycle =
        post(
                "/api/v1/parcels/" + farm2ParcelId + "/cycles",
                new CreateCropCycleDTO()
                    .cropId(maize.getId())
                    .season("AUDIT_F2_2026")
                    .startDate(LocalDate.of(2026, 3, 1)),
                farm2Exploitant,
                CropCycleDTO.class)
            .getBody();
    assertThat(farm2Cycle).isNotNull();
    CulturalStageDTO farm2Stage =
        post(
                "/api/v1/cycles/" + farm2Cycle.getId() + "/stages",
                new CreateCulturalStageDTO()
                    .name("Étape ferme 2")
                    .status(CulturalStageStatusDTO.IN_PROGRESS),
                farm2Exploitant,
                CulturalStageDTO.class)
            .getBody();
    assertThat(farm2Stage).isNotNull();

    // Superviseur (lecture seule) : lecture autorisée, mutations interdites (403)
    assertThat(
            get(
                    "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
                    superviseur,
                    String.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(
            post(
                    "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
                    parcelPayload("Parcelle Superviseur", 15.20, 4.00),
                    superviseur,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            post(
                    "/api/v1/parcels/" + farm2ParcelId + "/cycles",
                    new CreateCropCycleDTO()
                        .cropId(maize.getId())
                        .season("BLOCKED")
                        .startDate(LocalDate.of(2026, 3, 1)),
                    superviseur,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            post(
                    "/api/v1/cycles/" + farm2Cycle.getId() + "/stages",
                    new CreateCulturalStageDTO().name("Blocked"),
                    superviseur,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            post(
                    "/api/v1/cycles/" + farm2Cycle.getId() + "/harvests",
                    new CreateHarvestDTO()
                        .harvestDate(LocalDate.of(2026, 7, 1))
                        .grossWeightKg(100.0)
                        .sortingLossKg(0.0),
                    superviseur,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);

    // Exploitant Ferme 1 -> ressources scopées Ferme 2 => 403 Forbidden
    assertThat(
            get(
                    "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/parcels",
                    farm1Exploitant,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            get(
                    "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/alerts",
                    farm1Exploitant,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            get(
                    "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/analytics/yields",
                    farm1Exploitant,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            get(
                    "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/exports?format=csv",
                    farm1Exploitant,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(
            post(
                    "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/parcels",
                    parcelPayload("Cross Tenant", 15.25, 4.00),
                    farm1Exploitant,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);

    // Exploitant Ferme 1 -> IDs de ressources Ferme 2 => 404 Not Found (aucune fuite d'existence)
    assertThat(
            get("/api/v1/parcels/" + farm2ParcelId, farm1Exploitant, ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(
            get("/api/v1/cycles/" + farm2Cycle.getId() + "/yield", farm1Exploitant, ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(
            patch(
                    "/api/v1/stages/" + farm2Stage.getId(),
                    new UpdateCulturalStageDTO().description("Cross tenant edit"),
                    farm1Exploitant,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(
            postMultipart(
                    "/api/v1/stages/" + farm2Stage.getId() + "/photos",
                    "cross.jpg",
                    "image/jpeg",
                    VALID_JPEG,
                    Map.of(),
                    farm1Exploitant,
                    Map.of(),
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(
            post(
                    "/api/v1/cycles/" + farm2Cycle.getId() + "/harvests",
                    new CreateHarvestDTO()
                        .harvestDate(LocalDate.of(2026, 7, 1))
                        .grossWeightKg(100.0)
                        .sortingLossKg(0.0),
                    farm1Exploitant,
                    ApiError.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.NOT_FOUND);
  }

  private void assertSecurityHeaders(HttpHeaders headers) {
    assertThat(headers.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(headers.getFirst("X-Frame-Options")).isEqualTo("DENY");
    assertThat(headers.getFirst("Referrer-Policy")).isEqualTo("no-referrer");
    assertThat(headers.getFirst("Content-Security-Policy")).contains("frame-ancestors 'none'");
    assertThat(headers.getFirst("Permissions-Policy"))
        .contains("geolocation=()")
        .contains("camera=()");
    assertThat(headers.getFirst(HttpHeaders.CACHE_CONTROL)).contains("no-store");
  }

  private CropDTO findSeededCropByCode(String code, String token) {
    CropDTO[] crops = get("/api/v1/crops", token, CropDTO[].class).getBody();
    assertThat(crops).isNotNull();
    return Arrays.stream(crops)
        .filter(crop -> code.equals(crop.getCode()))
        .findFirst()
        .orElseThrow();
  }

  private UUID createParcelInFarm(
      UUID farmId, String name, double minLon, double minLat, String token) {
    ResponseEntity<CreationResponseDTO> created =
        post(
            "/api/v1/farms/" + farmId + "/parcels",
            parcelPayload(name, minLon, minLat),
            token,
            CreationResponseDTO.class);
    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(created.getBody()).isNotNull();
    return created.getBody().getNewId();
  }

  private Map<String, Object> parcelPayload(String name, double minLon, double minLat) {
    return Map.of(
        "name",
        name,
        "cropType",
        "MAIZE",
        "soilType",
        "FERRALSOL",
        "boundary",
        Map.of(
            "type",
            "Polygon",
            "coordinates",
            List.of(
                List.of(
                    List.of(minLon, minLat),
                    List.of(minLon + 0.01, minLat),
                    List.of(minLon + 0.01, minLat + 0.01),
                    List.of(minLon, minLat + 0.01),
                    List.of(minLon, minLat)))));
  }
}
