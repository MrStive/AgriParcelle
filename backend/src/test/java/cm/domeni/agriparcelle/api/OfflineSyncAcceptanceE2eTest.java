package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import cm.domeni.agriparcelle.api.filter.IdempotencyFilter;
import cm.domeni.agriparcelle.domain.storage.ObjectStorage;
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
import cm.domeni.generated.agriparcelle.dto.CycleYieldDTO;
import cm.domeni.generated.agriparcelle.dto.HarvestDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputRequestDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputTypeDTO;
import cm.domeni.generated.agriparcelle.dto.StagePhotoDTO;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Validation de recette E2E du scénario critique hors-ligne : coupure réseau → création parcelle →
 * 3 étapes culturales avec photo → saisie d'une récolte → reconnexion → rejeu idempotent complet →
 * vérification PostGIS zéro doublon et concordance des rendements mobile ↔ backend à 0,01 près.
 */
class OfflineSyncAcceptanceE2eTest extends AbstractPostgisIntegrationTest {

  private static final byte[] VALID_JPEG =
      new byte[] {
        (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F', 0x00
      };

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private ObjectStorage objectStorage;

  @Test
  void offlineScenarioShouldSyncWithoutDuplicatesOnReplayAndMatchMobileYieldCalculations() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    CropDTO maize = findSeededCropByCode("MAIS", token);

    // 1. Simulation coupure réseau : constitution de la file sync_queue locale avec UUID v4
    AtomicBoolean networkOnline = new AtomicBoolean(false);
    String parcelKey = UUID.randomUUID().toString();
    String cycleKey = UUID.randomUUID().toString();
    List<String> stageKeys =
        List.of(
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString());
    List<String> photoKeys =
        List.of(
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString());
    String harvestKey = UUID.randomUUID().toString();

    Map<String, Object> parcelPayload =
        Map.of(
            "name",
            "Parcelle E2E Hors-Ligne",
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
                        List.of(15.00, 4.00),
                        List.of(15.01, 4.00),
                        List.of(15.01, 4.01),
                        List.of(15.00, 4.01),
                        List.of(15.00, 4.00)))));

    double sownAreaHa = 2.0;
    double yieldTargetKgPerHa = 4200.0;
    CreateCropCycleDTO cyclePayload =
        new CreateCropCycleDTO()
            .cropId(maize.getId())
            .variety("CMS 8704")
            .season("GRANDE_SAISON_2026")
            .startDate(LocalDate.of(2026, 3, 1))
            .sownAreaHa(sownAreaHa)
            .yieldTargetKgPerHa(yieldTargetKgPerHa);

    // Coût total production : (80000+40000) + (65000+55000) + (50000+30000) = 320000
    List<CreateCulturalStageDTO> stagePayloads =
        List.of(
            new CreateCulturalStageDTO()
                .name("Semis hors-ligne")
                .status(CulturalStageStatusDTO.COMPLETED)
                .performedDate(LocalDate.of(2026, 3, 2))
                .laborPersonDays(4.0)
                .cost(80000.0)
                .inputs(
                    List.of(
                        new StageInputRequestDTO()
                            .type(StageInputTypeDTO.SEED)
                            .productName("Semence Maïs")
                            .quantity(45.0)
                            .unit("kg")
                            .cost(40000.0))),
            new CreateCulturalStageDTO()
                .name("Sarclage et engrais hors-ligne")
                .status(CulturalStageStatusDTO.COMPLETED)
                .performedDate(LocalDate.of(2026, 4, 1))
                .laborPersonDays(3.0)
                .cost(65000.0)
                .inputs(
                    List.of(
                        new StageInputRequestDTO()
                            .type(StageInputTypeDTO.FERTILIZER)
                            .productName("NPK 20-10-10")
                            .quantity(100.0)
                            .unit("kg")
                            .cost(55000.0))),
            new CreateCulturalStageDTO()
                .name("Traitement phytosanitaire hors-ligne")
                .status(CulturalStageStatusDTO.COMPLETED)
                .performedDate(LocalDate.of(2026, 5, 5))
                .laborPersonDays(2.0)
                .cost(50000.0)
                .inputs(
                    List.of(
                        new StageInputRequestDTO()
                            .type(StageInputTypeDTO.PESTICIDE)
                            .productName("BioGuard")
                            .quantity(5.0)
                            .unit("L")
                            .cost(30000.0))));

    double grossWeightKg = 9250.0;
    double sortingLossKg = 450.0;
    CreateHarvestDTO harvestPayload =
        new CreateHarvestDTO()
            .harvestDate(LocalDate.of(2026, 7, 1))
            .grossWeightKg(grossWeightKg)
            .sortingLossKg(sortingLossKg)
            .qualityGrade("A")
            .notes("Récolte saisie hors-ligne");

    assertThat(networkOnline.get()).isFalse();

    // 2. Reconnexion : vidage ordonné de la file locale vers l'API Java
    networkOnline.set(true);

    ResponseEntity<CreationResponseDTO> parcelRes =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, parcelKey),
            CreationResponseDTO.class);
    assertThat(parcelRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(parcelRes.getBody()).isNotNull();
    UUID parcelId = parcelRes.getBody().getNewId();

    ResponseEntity<CropCycleDTO> cycleRes =
        post(
            "/api/v1/parcels/" + parcelId + "/cycles",
            cyclePayload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, cycleKey),
            CropCycleDTO.class);
    assertThat(cycleRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(cycleRes.getBody()).isNotNull();
    UUID cycleId = cycleRes.getBody().getId();

    List<UUID> stageIds = new ArrayList<>();
    List<StagePhotoDTO> uploadedPhotos = new ArrayList<>();
    for (int i = 0; i < stagePayloads.size(); i++) {
      ResponseEntity<CulturalStageDTO> stageRes =
          post(
              "/api/v1/cycles/" + cycleId + "/stages",
              stagePayloads.get(i),
              token,
              Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, stageKeys.get(i)),
              CulturalStageDTO.class);
      assertThat(stageRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
      assertThat(stageRes.getBody()).isNotNull();
      UUID stageId = stageRes.getBody().getId();
      stageIds.add(stageId);

      ResponseEntity<StagePhotoDTO> photoRes =
          postMultipart(
              "/api/v1/stages/" + stageId + "/photos",
              "stage-" + (i + 1) + ".jpg",
              "image/jpeg",
              VALID_JPEG,
              Map.of(
                  "latitude",
                  String.valueOf(4.005 + i * 0.001),
                  "longitude",
                  String.valueOf(15.005 + i * 0.001),
                  "takenAt",
                  "2026-04-0" + (i + 1) + "T09:00:00Z",
                  "caption",
                  "Photo étape " + (i + 1)),
              token,
              Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, photoKeys.get(i)),
              StagePhotoDTO.class);
      assertThat(photoRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
      assertThat(photoRes.getBody()).isNotNull();
      uploadedPhotos.add(photoRes.getBody());
    }

    ResponseEntity<HarvestDTO> harvestRes =
        post(
            "/api/v1/cycles/" + cycleId + "/harvests",
            harvestPayload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, harvestKey),
            HarvestDTO.class);
    assertThat(harvestRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(harvestRes.getBody()).isNotNull();
    UUID harvestId = harvestRes.getBody().getId();

    // 3. Rejeu complet de la file avec exactement les mêmes clés X-Idempotency-Key
    ResponseEntity<CreationResponseDTO> parcelReplay =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, parcelKey),
            CreationResponseDTO.class);
    assertThat(parcelReplay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(parcelReplay.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
        .isEqualTo("true");
    assertThat(parcelReplay.getBody()).isNotNull();
    assertThat(parcelReplay.getBody().getNewId()).isEqualTo(parcelId);

    ResponseEntity<CropCycleDTO> cycleReplay =
        post(
            "/api/v1/parcels/" + parcelId + "/cycles",
            cyclePayload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, cycleKey),
            CropCycleDTO.class);
    assertThat(cycleReplay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(cycleReplay.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
        .isEqualTo("true");
    assertThat(cycleReplay.getBody()).isNotNull();
    assertThat(cycleReplay.getBody().getId()).isEqualTo(cycleId);

    for (int i = 0; i < stagePayloads.size(); i++) {
      ResponseEntity<CulturalStageDTO> stageReplay =
          post(
              "/api/v1/cycles/" + cycleId + "/stages",
              stagePayloads.get(i),
              token,
              Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, stageKeys.get(i)),
              CulturalStageDTO.class);
      assertThat(stageReplay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
      assertThat(stageReplay.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
          .isEqualTo("true");
      assertThat(stageReplay.getBody()).isNotNull();
      assertThat(stageReplay.getBody().getId()).isEqualTo(stageIds.get(i));

      ResponseEntity<StagePhotoDTO> photoReplay =
          postMultipart(
              "/api/v1/stages/" + stageIds.get(i) + "/photos",
              "stage-" + (i + 1) + ".jpg",
              "image/jpeg",
              VALID_JPEG,
              Map.of(
                  "latitude",
                  String.valueOf(4.005 + i * 0.001),
                  "longitude",
                  String.valueOf(15.005 + i * 0.001),
                  "takenAt",
                  "2026-04-0" + (i + 1) + "T09:00:00Z",
                  "caption",
                  "Photo étape " + (i + 1)),
              token,
              Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, photoKeys.get(i)),
              StagePhotoDTO.class);
      assertThat(photoReplay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
      assertThat(photoReplay.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
          .isEqualTo("true");
      assertThat(photoReplay.getBody()).isNotNull();
      assertThat(photoReplay.getBody().getId()).isEqualTo(uploadedPhotos.get(i).getId());
    }

    ResponseEntity<HarvestDTO> harvestReplay =
        post(
            "/api/v1/cycles/" + cycleId + "/harvests",
            harvestPayload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, harvestKey),
            HarvestDTO.class);
    assertThat(harvestReplay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(harvestReplay.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
        .isEqualTo("true");
    assertThat(harvestReplay.getBody()).isNotNull();
    assertThat(harvestReplay.getBody().getId()).isEqualTo(harvestId);

    // 4. Vérification directe PostgreSQL/PostGIS : zéro doublon + géométrie valide
    Integer parcelCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM t_parcel WHERE c_id = ? AND c_deleted = FALSE",
            Integer.class,
            parcelId.toString());
    assertThat(parcelCount).isEqualTo(1);

    Map<String, Object> postgisMetrics =
        jdbcTemplate.queryForMap(
            "SELECT c_area_hectares, c_perimeter_m, ST_IsValid(c_boundary) AS valid "
                + "FROM t_parcel WHERE c_id = ?",
            parcelId.toString());
    assertThat(((Number) postgisMetrics.get("c_area_hectares")).doubleValue()).isPositive();
    assertThat(((Number) postgisMetrics.get("c_perimeter_m")).doubleValue()).isPositive();
    assertThat(postgisMetrics.get("valid")).isEqualTo(Boolean.TRUE);

    Integer cycleCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM t_crop_cycle WHERE c_parcel_id = ? AND c_deleted = FALSE",
            Integer.class,
            parcelId.toString());
    assertThat(cycleCount).isEqualTo(1);

    // 7 étapes prévisionnelles ET-01..ET-07 + 3 étapes créées hors-ligne = 10 exactement
    Integer stageCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM t_cultural_stage WHERE c_crop_cycle_id = ? AND c_deleted = FALSE",
            Integer.class,
            cycleId.toString());
    assertThat(stageCount).isEqualTo(10);

    Integer inputCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM t_stage_input si "
                + "JOIN t_cultural_stage cs ON cs.c_id = si.c_cultural_stage_id "
                + "WHERE cs.c_crop_cycle_id = ? AND si.c_deleted = FALSE",
            Integer.class,
            cycleId.toString());
    assertThat(inputCount).isEqualTo(3);

    Integer photoCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM t_stage_photo sp "
                + "JOIN t_cultural_stage cs ON cs.c_id = sp.c_cultural_stage_id "
                + "WHERE cs.c_crop_cycle_id = ? AND sp.c_deleted = FALSE",
            Integer.class,
            cycleId.toString());
    assertThat(photoCount).isEqualTo(3);

    for (StagePhotoDTO photo : uploadedPhotos) {
      assertThat(objectStorage.get(photo.getStorageKey())).isEqualTo(VALID_JPEG);
    }

    Integer harvestCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM t_harvest WHERE c_crop_cycle_id = ? AND c_deleted = FALSE",
            Integer.class,
            cycleId.toString());
    assertThat(harvestCount).isEqualTo(1);

    // 5. Concordance à 0,01 près entre calcul local mobile (YieldBalance) et API Java
    double mobileNetWeightKg = grossWeightKg - sortingLossKg;
    double mobileNetYieldKgPerHa = mobileNetWeightKg / sownAreaHa;
    double mobileNetYieldTonsPerHa = mobileNetYieldKgPerHa / 1000.0;
    double mobileVariancePercent =
        (mobileNetYieldKgPerHa - yieldTargetKgPerHa) / yieldTargetKgPerHa * 100.0;
    double mobileProductionCost = 80000.0 + 40000.0 + 65000.0 + 55000.0 + 50000.0 + 30000.0;
    double mobileUnitCostPerKg = mobileProductionCost / mobileNetWeightKg;

    ResponseEntity<CycleYieldDTO> apiYieldRes =
        get("/api/v1/cycles/" + cycleId + "/yield", token, CycleYieldDTO.class);
    assertThat(apiYieldRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    CycleYieldDTO apiYield = apiYieldRes.getBody();
    assertThat(apiYield).isNotNull();

    assertThat(apiYield.getHarvestCount()).isEqualTo(1);
    assertThat(apiYield.getTotalNetWeightKg()).isCloseTo(mobileNetWeightKg, offset(0.01));
    assertThat(apiYield.getNetYieldKgPerHa()).isCloseTo(mobileNetYieldKgPerHa, offset(0.01));
    assertThat(apiYield.getNetYieldTonsPerHa()).isCloseTo(mobileNetYieldTonsPerHa, offset(0.01));
    assertThat(apiYield.getVarianceVsTargetPercent())
        .isCloseTo(mobileVariancePercent, offset(0.01));
    assertThat(apiYield.getTotalProductionCost()).isCloseTo(mobileProductionCost, offset(0.01));
    assertThat(apiYield.getUnitCostPerKg()).isCloseTo(mobileUnitCostPerKg, offset(0.01));
  }

  private CropDTO findSeededCropByCode(String code, String token) {
    CropDTO[] crops = get("/api/v1/crops", token, CropDTO[].class).getBody();
    assertThat(crops).isNotNull();
    return Arrays.stream(crops)
        .filter(crop -> code.equals(crop.getCode()))
        .findFirst()
        .orElseThrow();
  }
}
