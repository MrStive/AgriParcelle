package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import cm.domeni.agriparcelle.api.error.ApiError;
import cm.domeni.agriparcelle.api.filter.IdempotencyFilter;
import cm.domeni.agriparcelle.domain.storage.ObjectStorage;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import cm.domeni.agriparcelle.support.JwtTestTokens;
import cm.domeni.generated.agriparcelle.dto.AlertSeverityDTO;
import cm.domeni.generated.agriparcelle.dto.CreateCropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CreateCulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.CropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CropDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageStatusDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import cm.domeni.generated.agriparcelle.dto.StageAlertDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputRequestDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputTypeDTO;
import cm.domeni.generated.agriparcelle.dto.StagePhotoDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateCulturalStageDTO;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class CropAndStageIntegrationTest extends AbstractPostgisIntegrationTest {

  private static final byte[] VALID_JPEG =
      new byte[] {
        (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F'
      };
  private static final byte[] VALID_PNG =
      new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
  private static final byte[] VALID_WEBP =
      new byte[] {
        'R', 'I', 'F', 'F', 0x14, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
      };

  @Autowired private ObjectStorage objectStorage;

  @Test
  void cropCatalogueShouldExposeSixSeededReferenceCropsWithCycleDaysAndTheoreticalYield() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    ResponseEntity<CropDTO[]> response = get("/api/v1/crops", token, CropDTO[].class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    List<CropDTO> crops = Arrays.asList(response.getBody());
    assertThat(crops.stream().map(CropDTO::getName))
        .contains("Maïs", "Manioc", "Cacao", "Tomate", "Riz", "Banane plantain");

    for (String expectedName :
        List.of("Maïs", "Manioc", "Cacao", "Tomate", "Riz", "Banane plantain")) {
      CropDTO seeded =
          crops.stream()
              .filter(crop -> expectedName.equals(crop.getName()) && crop.getCode() != null)
              .findFirst()
              .orElseThrow();
      assertThat(seeded.getAverageCycleDays()).isNotNull().isPositive();
      assertThat(seeded.getTheoreticalYieldKgPerHa()).isNotNull().isPositive();

      ResponseEntity<CropDTO> single = get("/api/v1/crops/" + seeded.getId(), token, CropDTO.class);
      assertThat(single.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(single.getBody()).isNotNull();
      assertThat(single.getBody().getCode()).isEqualTo(seeded.getCode());
    }

    ResponseEntity<ApiError> missing =
        get("/api/v1/crops/" + UUID.randomUUID(), token, ApiError.class);
    assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(missing.getBody()).isNotNull();
    assertThat(missing.getBody().code()).isEqualTo("AGRIPARCELLE-404-004");
  }

  @Test
  void createCropCycleShouldDefaultSownAreaToParcelAreaGenerateSevenStagesAndSupportIdempotency() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    UUID parcelId =
        createParcelInFarm(JwtTestTokens.FARM_ONE_ID, "Parcelle Cycle Maïs", 13.00, 4.00, token);
    ParcelDTO parcel = get("/api/v1/parcels/" + parcelId, token, ParcelDTO.class).getBody();
    assertThat(parcel).isNotNull();

    CropDTO maize = findSeededCropByCode("MAIS", token);
    String idempotencyKey = UUID.randomUUID().toString();
    CreateCropCycleDTO request =
        new CreateCropCycleDTO()
            .cropId(maize.getId())
            .variety("CMS 8704")
            .season("GRANDE_SAISON_2026")
            .startDate(LocalDate.of(2026, 3, 15));

    ResponseEntity<CropCycleDTO> created =
        post(
            "/api/v1/parcels/" + parcelId + "/cycles",
            request,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, idempotencyKey),
            CropCycleDTO.class);

    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    CropCycleDTO cycle = created.getBody();
    assertThat(cycle).isNotNull();
    assertThat(cycle.getParcelId()).isEqualTo(parcelId);
    assertThat(cycle.getCropId()).isEqualTo(maize.getId());
    assertThat(cycle.getVariety()).isEqualTo("CMS 8704");
    assertThat(cycle.getSeason()).isEqualTo("GRANDE_SAISON_2026");
    assertThat(cycle.getSownAreaHa()).isCloseTo(parcel.getAreaHectares(), offset(0.0001));
    assertThat(cycle.getYieldTargetKgPerHa())
        .isCloseTo(maize.getTheoreticalYieldKgPerHa(), offset(0.01));
    assertThat(cycle.getExpectedYieldKg())
        .isCloseTo(parcel.getAreaHectares() * maize.getTheoreticalYieldKgPerHa(), offset(1.0));
    assertThat(cycle.getEndDate())
        .isEqualTo(LocalDate.of(2026, 3, 15).plusDays(maize.getAverageCycleDays()));
    assertThat(cycle.getStages()).hasSize(7);
    assertThat(cycle.getStages().stream().map(CulturalStageDTO::getCode))
        .containsExactly("ET-01", "ET-02", "ET-03", "ET-04", "ET-05", "ET-06", "ET-07");
    assertThat(cycle.getStages().stream().map(CulturalStageDTO::getStatus))
        .containsOnly(CulturalStageStatusDTO.PENDING);

    ResponseEntity<CropCycleDTO> replay =
        post(
            "/api/v1/parcels/" + parcelId + "/cycles",
            request,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, idempotencyKey),
            CropCycleDTO.class);
    assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(replay.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER)).isEqualTo("true");
    assertThat(replay.getBody()).isNotNull();
    assertThat(replay.getBody().getId()).isEqualTo(cycle.getId());

    ResponseEntity<CropCycleDTO[]> byParcel =
        get("/api/v1/parcels/" + parcelId + "/cycles", token, CropCycleDTO[].class);
    assertThat(byParcel.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(byParcel.getBody()).hasSize(1);

    ResponseEntity<ApiError> invalidArea =
        post(
            "/api/v1/parcels/" + parcelId + "/cycles",
            new CreateCropCycleDTO()
                .cropId(maize.getId())
                .season("SAISON_B")
                .startDate(LocalDate.of(2026, 8, 1))
                .sownAreaHa(parcel.getAreaHectares() + 10.0),
            token,
            ApiError.class);
    assertThat(invalidArea.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(invalidArea.getBody()).isNotNull();
    assertThat(invalidArea.getBody().code()).isEqualTo("AGRIPARCELLE-400-004");
  }

  @Test
  void createAndPatchCulturalStageShouldManageInterventionMetadataInputsAndIdempotency() {
    String token = loginAccessToken(JwtTestTokens.AGRONOME_EMAIL);
    UUID parcelId =
        createParcelInFarm(JwtTestTokens.FARM_ONE_ID, "Parcelle Étapes", 13.05, 4.00, token);
    CropDTO tomato = findSeededCropByCode("TOMATE", token);

    CropCycleDTO cycle =
        post(
                "/api/v1/parcels/" + parcelId + "/cycles",
                new CreateCropCycleDTO()
                    .cropId(tomato.getId())
                    .season("SAISON_SECHE_2026")
                    .startDate(LocalDate.of(2026, 11, 1)),
                token,
                CropCycleDTO.class)
            .getBody();
    assertThat(cycle).isNotNull();

    String createStageKey = UUID.randomUUID().toString();
    CreateCulturalStageDTO createStageRequest =
        new CreateCulturalStageDTO()
            .name("Désherbage et apport foliaire")
            .status(CulturalStageStatusDTO.IN_PROGRESS)
            .startDate(LocalDate.of(2026, 11, 20))
            .endDate(LocalDate.of(2026, 11, 22))
            .description("Intervention combinée suite aux pluies")
            .laborPersonDays(5.5)
            .cost(27500.0)
            .inputs(
                List.of(
                    new StageInputRequestDTO()
                        .type(StageInputTypeDTO.HERBICIDE)
                        .productName("BioWeed")
                        .quantity(2.5)
                        .unit("L")
                        .cost(15000.0),
                    new StageInputRequestDTO()
                        .type(StageInputTypeDTO.FERTILIZER)
                        .productName("NPK Foliaire")
                        .quantity(10.0)
                        .unit("kg")
                        .cost(12500.0)));

    ResponseEntity<CulturalStageDTO> createdStageRes =
        post(
            "/api/v1/cycles/" + cycle.getId() + "/stages",
            createStageRequest,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, createStageKey),
            CulturalStageDTO.class);
    assertThat(createdStageRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    CulturalStageDTO createdStage = createdStageRes.getBody();
    assertThat(createdStage).isNotNull();
    assertThat(createdStage.getStageOrder()).isEqualTo(8);
    assertThat(createdStage.getLaborPersonDays()).isEqualTo(5.5);
    assertThat(createdStage.getCost()).isEqualTo(27500.0);
    assertThat(createdStage.getInputs()).hasSize(2);

    ResponseEntity<CulturalStageDTO> replayedStageRes =
        post(
            "/api/v1/cycles/" + cycle.getId() + "/stages",
            createStageRequest,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, createStageKey),
            CulturalStageDTO.class);
    assertThat(replayedStageRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(replayedStageRes.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
        .isEqualTo("true");
    assertThat(replayedStageRes.getBody()).isNotNull();
    assertThat(replayedStageRes.getBody().getId()).isEqualTo(createdStage.getId());

    String patchKey = UUID.randomUUID().toString();
    UpdateCulturalStageDTO replaceInputsPatch =
        new UpdateCulturalStageDTO()
            .laborPersonDays(6.0)
            .cost(30000.0)
            .inputs(
                List.of(
                    new StageInputRequestDTO()
                        .type(StageInputTypeDTO.FERTILIZER)
                        .productName("Urée 46%")
                        .quantity(25.0)
                        .unit("kg")
                        .cost(18000.0)));

    ResponseEntity<CulturalStageDTO> patchedWithInputs =
        patch(
            "/api/v1/stages/" + createdStage.getId(),
            replaceInputsPatch,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, patchKey),
            CulturalStageDTO.class);
    assertThat(patchedWithInputs.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(patchedWithInputs.getBody()).isNotNull();
    assertThat(patchedWithInputs.getBody().getInputs())
        .singleElement()
        .extracting(StageInputDTO::getProductName)
        .isEqualTo("Urée 46%");

    ResponseEntity<CulturalStageDTO> replayedPatch =
        patch(
            "/api/v1/stages/" + createdStage.getId(),
            replaceInputsPatch,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, patchKey),
            CulturalStageDTO.class);
    assertThat(replayedPatch.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(replayedPatch.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
        .isEqualTo("true");

    ResponseEntity<CulturalStageDTO> statusOnlyPatch =
        patch(
            "/api/v1/stages/" + createdStage.getId(),
            Map.of("status", "COMPLETED", "performedDate", "2026-11-22"),
            token,
            CulturalStageDTO.class);
    assertThat(statusOnlyPatch.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(statusOnlyPatch.getBody()).isNotNull();
    assertThat(statusOnlyPatch.getBody().getStatus()).isEqualTo(CulturalStageStatusDTO.COMPLETED);
    assertThat(statusOnlyPatch.getBody().getPerformedDate()).isEqualTo(LocalDate.of(2026, 11, 22));
    assertThat(statusOnlyPatch.getBody().getInputs())
        .singleElement()
        .extracting(StageInputDTO::getProductName)
        .isEqualTo("Urée 46%");
  }

  @Test
  void uploadStagePhotoShouldStoreInMinioEnforceFormatSizeFivePhotoLimitAndGpsMetadata() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    UUID parcelId =
        createParcelInFarm(JwtTestTokens.FARM_ONE_ID, "Parcelle Photos S3", 13.10, 4.00, token);
    CropDTO rice = findSeededCropByCode("RIZ", token);

    CropCycleDTO cycle =
        post(
                "/api/v1/parcels/" + parcelId + "/cycles",
                new CreateCropCycleDTO()
                    .cropId(rice.getId())
                    .season("CAMPAGNE_RIZ_2026")
                    .startDate(LocalDate.of(2026, 10, 1)),
                token,
                CropCycleDTO.class)
            .getBody();
    assertThat(cycle).isNotNull();
    UUID stageId = cycle.getStages().get(0).getId();

    String photoIdempotencyKey = UUID.randomUUID().toString();
    ResponseEntity<StagePhotoDTO> firstUpload =
        postMultipart(
            "/api/v1/stages/" + stageId + "/photos",
            "semis-1.jpg",
            "image/jpeg",
            VALID_JPEG,
            Map.of(
                "latitude", "3.8667",
                "longitude", "11.5167",
                "takenAt", "2026-12-15T08:30:00Z",
                "caption", "Préparation parcelle riz"),
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, photoIdempotencyKey),
            StagePhotoDTO.class);

    assertThat(firstUpload.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    StagePhotoDTO photo1 = firstUpload.getBody();
    assertThat(photo1).isNotNull();
    assertThat(photo1.getStageId()).isEqualTo(stageId);
    assertThat(photo1.getContentType()).isEqualTo("image/jpeg");
    assertThat(photo1.getSizeBytes()).isEqualTo(VALID_JPEG.length);
    assertThat(photo1.getOriginalFilename()).isEqualTo("semis-1.jpg");
    assertThat(photo1.getLatitude()).isEqualTo(3.8667);
    assertThat(photo1.getLongitude()).isEqualTo(11.5167);
    assertThat(photo1.getCaption()).isEqualTo("Préparation parcelle riz");
    assertThat(photo1.getUploadedAt()).isNotNull();
    assertThat(objectStorage.get(photo1.getStorageKey())).isEqualTo(VALID_JPEG);

    ResponseEntity<StagePhotoDTO> replayedUpload =
        postMultipart(
            "/api/v1/stages/" + stageId + "/photos",
            "semis-1.jpg",
            "image/jpeg",
            VALID_JPEG,
            Map.of("latitude", "3.8667", "longitude", "11.5167"),
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, photoIdempotencyKey),
            StagePhotoDTO.class);
    assertThat(replayedUpload.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(replayedUpload.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
        .isEqualTo("true");
    assertThat(replayedUpload.getBody()).isNotNull();
    assertThat(replayedUpload.getBody().getId()).isEqualTo(photo1.getId());

    ResponseEntity<ApiError> badFormat =
        postMultipart(
            "/api/v1/stages/" + stageId + "/photos",
            "anim.gif",
            "image/gif",
            "GIF89a".getBytes(StandardCharsets.UTF_8),
            Map.of(),
            token,
            Map.of(),
            ApiError.class);
    assertThat(badFormat.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    assertThat(badFormat.getBody()).isNotNull();
    assertThat(badFormat.getBody().code()).isEqualTo("AGRIPARCELLE-415-001");

    byte[] oversizedBytes = new byte[5 * 1024 * 1024 + 512];
    oversizedBytes[0] = (byte) 0xFF;
    oversizedBytes[1] = (byte) 0xD8;
    oversizedBytes[2] = (byte) 0xFF;
    ResponseEntity<ApiError> tooLarge =
        postMultipart(
            "/api/v1/stages/" + stageId + "/photos",
            "huge.jpg",
            "image/jpeg",
            oversizedBytes,
            Map.of(),
            token,
            Map.of(),
            ApiError.class);
    assertThat(tooLarge.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
    assertThat(tooLarge.getBody()).isNotNull();
    assertThat(tooLarge.getBody().code()).isEqualTo("AGRIPARCELLE-413-001");

    ResponseEntity<ApiError> invalidGps =
        postMultipart(
            "/api/v1/stages/" + stageId + "/photos",
            "bad-gps.png",
            "image/png",
            VALID_PNG,
            Map.of("latitude", "95.0", "longitude", "11.5"),
            token,
            Map.of(),
            ApiError.class);
    assertThat(invalidGps.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(invalidGps.getBody()).isNotNull();
    assertThat(invalidGps.getBody().code()).isEqualTo("AGRIPARCELLE-400-006");

    assertThat(
            postMultipart(
                    "/api/v1/stages/" + stageId + "/photos",
                    "p2.png",
                    "image/png",
                    VALID_PNG,
                    Map.of(),
                    token,
                    Map.of(),
                    StagePhotoDTO.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(
            postMultipart(
                    "/api/v1/stages/" + stageId + "/photos",
                    "p3.webp",
                    "image/webp",
                    VALID_WEBP,
                    Map.of(),
                    token,
                    Map.of(),
                    StagePhotoDTO.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(
            postMultipart(
                    "/api/v1/stages/" + stageId + "/photos",
                    "p4.jpg",
                    "image/jpeg",
                    VALID_JPEG,
                    Map.of(),
                    token,
                    Map.of(),
                    StagePhotoDTO.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(
            postMultipart(
                    "/api/v1/stages/" + stageId + "/photos",
                    "p5.png",
                    "image/png",
                    VALID_PNG,
                    Map.of(),
                    token,
                    Map.of(),
                    StagePhotoDTO.class)
                .getStatusCode())
        .isEqualTo(HttpStatus.CREATED);

    ResponseEntity<ApiError> sixthPhoto =
        postMultipart(
            "/api/v1/stages/" + stageId + "/photos",
            "p6.jpg",
            "image/jpeg",
            VALID_JPEG,
            Map.of(),
            token,
            Map.of(),
            ApiError.class);
    assertThat(sixthPhoto.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(sixthPhoto.getBody()).isNotNull();
    assertThat(sixthPhoto.getBody().code()).isEqualTo("AGRIPARCELLE-409-002");

    CulturalStageDTO reloadedStage =
        get("/api/v1/stages/" + stageId, token, CulturalStageDTO.class).getBody();
    assertThat(reloadedStage).isNotNull();
    assertThat(reloadedStage.getPhotos()).hasSize(5);
  }

  @Test
  void fetchFarmAlertsShouldListOverdueAndDueSoonStagesExcludingCompletedAndFutureOnes() {
    String farmTwoToken = loginAccessToken(JwtTestTokens.OTHER_EXPLOITANT_EMAIL);
    String farmOneToken = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    UUID parcelId =
        createParcelInFarm(
            JwtTestTokens.FARM_TWO_ID, "Parcelle Alertes Farm2", 13.20, 4.20, farmTwoToken);
    CropDTO maize = findSeededCropByCode("MAIS", farmTwoToken);

    LocalDate todayUtc = LocalDate.ofInstant(Instant.now(), ZoneOffset.UTC);
    CropCycleDTO cycle =
        post(
                "/api/v1/parcels/" + parcelId + "/cycles",
                new CreateCropCycleDTO()
                    .cropId(maize.getId())
                    .season("CAMPAGNE_ALERTES")
                    .startDate(todayUtc.minusDays(25)),
                farmTwoToken,
                CropCycleDTO.class)
            .getBody();
    assertThat(cycle).isNotNull();

    CulturalStageDTO et01 = cycle.getStages().get(0);
    CulturalStageDTO et02 = cycle.getStages().get(1);

    patch(
        "/api/v1/stages/" + et01.getId(),
        Map.of("status", "COMPLETED", "performedDate", todayUtc.minusDays(14).toString()),
        farmTwoToken,
        CulturalStageDTO.class);

    CulturalStageDTO dueSoonStage =
        post(
                "/api/v1/cycles/" + cycle.getId() + "/stages",
                new CreateCulturalStageDTO()
                    .name("Inspection sanitaire imminente")
                    .status(CulturalStageStatusDTO.IN_PROGRESS)
                    .startDate(todayUtc.plusDays(1))
                    .endDate(todayUtc.plusDays(3)),
                farmTwoToken,
                CulturalStageDTO.class)
            .getBody();
    assertThat(dueSoonStage).isNotNull();

    ResponseEntity<StageAlertDTO[]> alertsRes =
        get(
            "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/alerts?horizonDays=7",
            farmTwoToken,
            StageAlertDTO[].class);
    assertThat(alertsRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(alertsRes.getBody()).isNotNull();
    List<StageAlertDTO> alerts =
        Arrays.stream(alertsRes.getBody())
            .filter(alert -> cycle.getId().equals(alert.getCycleId()))
            .toList();

    assertThat(alerts)
        .extracting(StageAlertDTO::getStageId)
        .containsExactly(et02.getId(), dueSoonStage.getId())
        .doesNotContain(et01.getId());

    assertThat(alerts.get(0).getSeverity()).isEqualTo(AlertSeverityDTO.OVERDUE);
    assertThat(alerts.get(0).getDaysUntilDue()).isNegative();
    assertThat(alerts.get(1).getSeverity()).isEqualTo(AlertSeverityDTO.DUE_SOON);
    assertThat(alerts.get(1).getDaysUntilDue()).isEqualTo(3);

    ResponseEntity<ApiError> forbidden =
        get("/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/alerts", farmOneToken, ApiError.class);
    assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(forbidden.getBody()).isNotNull();
    assertThat(forbidden.getBody().code()).isEqualTo("AGRIPARCELLE-403-001");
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
    Map<String, Object> payload =
        Map.of(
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
    ResponseEntity<CreationResponseDTO> created =
        post("/api/v1/farms/" + farmId + "/parcels", payload, token, CreationResponseDTO.class);
    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(created.getBody()).isNotNull();
    return created.getBody().getNewId();
  }
}
