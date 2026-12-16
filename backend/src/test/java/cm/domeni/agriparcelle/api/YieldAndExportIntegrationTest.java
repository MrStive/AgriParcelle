package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import cm.domeni.agriparcelle.api.error.ApiError;
import cm.domeni.agriparcelle.api.filter.IdempotencyFilter;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import cm.domeni.agriparcelle.support.JwtTestTokens;
import cm.domeni.generated.agriparcelle.dto.CreateCropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CreateCulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CreateFarmDTO;
import cm.domeni.generated.agriparcelle.dto.CreateHarvestDTO;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.CropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CropDTO;
import cm.domeni.generated.agriparcelle.dto.CropYieldComparisonDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageStatusDTO;
import cm.domeni.generated.agriparcelle.dto.CycleYieldDTO;
import cm.domeni.generated.agriparcelle.dto.FarmYieldAnalyticsDTO;
import cm.domeni.generated.agriparcelle.dto.HarvestDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelYieldComparisonDTO;
import cm.domeni.generated.agriparcelle.dto.SeasonYieldComparisonDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputRequestDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputTypeDTO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class YieldAndExportIntegrationTest extends AbstractPostgisIntegrationTest {

  @Autowired private ObjectMapper objectMapper;

  @Test
  void harvestYieldAnalyticsAndMultiFormatExportsShouldWorkEndToEnd() throws Exception {
    String adminToken = loginAccessToken(JwtTestTokens.ADMIN_EMAIL);
    String exploitantToken = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    UUID farmId =
        post(
                "/api/v1/farms",
                new CreateFarmDTO()
                    .name("Exploitation Rendements")
                    .region("Centre")
                    .city("Obala")
                    .areaHa(20.0),
                adminToken,
                CreationResponseDTO.class)
            .getBody()
            .getNewId();

    UUID parcelOneId = createParcelInFarm(farmId, "Parcelle Nord", 14.00, 4.00, adminToken);
    UUID parcelTwoId = createParcelInFarm(farmId, "Parcelle Sud", 14.05, 4.00, adminToken);

    CropDTO maize = findSeededCropByCode("MAIS", adminToken);
    CropDTO rice = findSeededCropByCode("RIZ", adminToken);

    // Cycle 1: Maïs, 2.50 ha emblavés, objectif 4500 kg/ha
    CropCycleDTO maizeCycle =
        post(
                "/api/v1/parcels/" + parcelOneId + "/cycles",
                new CreateCropCycleDTO()
                    .cropId(maize.getId())
                    .season("GRANDE_SAISON_2026")
                    .startDate(LocalDate.of(2026, 3, 1))
                    .sownAreaHa(2.5)
                    .yieldTargetKgPerHa(4500.0),
                adminToken,
                CropCycleDTO.class)
            .getBody();
    assertThat(maizeCycle).isNotNull();

    // Coûts sur Cycle 1 : étapes (150000 + 210000) + intrants (95000 + 70000) = 525000
    post(
        "/api/v1/cycles/" + maizeCycle.getId() + "/stages",
        new CreateCulturalStageDTO()
            .name("Préparation & semis")
            .status(CulturalStageStatusDTO.COMPLETED)
            .cost(150000.0)
            .inputs(
                List.of(
                    new StageInputRequestDTO()
                        .type(StageInputTypeDTO.SEED)
                        .productName("Semence Maïs")
                        .quantity(50.0)
                        .unit("kg")
                        .cost(95000.0))),
        adminToken,
        CulturalStageDTO.class);

    post(
        "/api/v1/cycles/" + maizeCycle.getId() + "/stages",
        new CreateCulturalStageDTO()
            .name("Fertilisation et récolte")
            .status(CulturalStageStatusDTO.COMPLETED)
            .cost(210000.0)
            .inputs(
                List.of(
                    new StageInputRequestDTO()
                        .type(StageInputTypeDTO.FERTILIZER)
                        .productName("NPK")
                        .quantity(100.0)
                        .unit("kg")
                        .cost(70000.0))),
        adminToken,
        CulturalStageDTO.class);

    // Récolte 1 avec idempotence : 6200 brut - 300 perte = 5900 net
    String harvestKey = UUID.randomUUID().toString();
    CreateHarvestDTO harvest1Req =
        new CreateHarvestDTO()
            .harvestDate(LocalDate.of(2026, 7, 1))
            .grossWeightKg(6200.0)
            .sortingLossKg(300.0)
            .qualityGrade("A");

    ResponseEntity<HarvestDTO> harvest1Res =
        post(
            "/api/v1/cycles/" + maizeCycle.getId() + "/harvests",
            harvest1Req,
            adminToken,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, harvestKey),
            HarvestDTO.class);
    assertThat(harvest1Res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(harvest1Res.getBody()).isNotNull();
    assertThat(harvest1Res.getBody().getNetWeightKg()).isCloseTo(5900.0, offset(0.01));

    // Replay idempotent -> même récolte, pas de double comptage
    ResponseEntity<HarvestDTO> harvest1Replay =
        post(
            "/api/v1/cycles/" + maizeCycle.getId() + "/harvests",
            harvest1Req,
            adminToken,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, harvestKey),
            HarvestDTO.class);
    assertThat(harvest1Replay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(harvest1Replay.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
        .isEqualTo("true");
    assertThat(harvest1Replay.getBody().getId()).isEqualTo(harvest1Res.getBody().getId());

    // Récolte 2 : 4800 brut - 200 perte = 4600 net
    ResponseEntity<HarvestDTO> harvest2Res =
        post(
            "/api/v1/cycles/" + maizeCycle.getId() + "/harvests",
            new CreateHarvestDTO()
                .harvestDate(LocalDate.of(2026, 7, 10))
                .grossWeightKg(4800.0)
                .sortingLossKg(200.0)
                .qualityGrade("A"),
            adminToken,
            HarvestDTO.class);
    assertThat(harvest2Res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(harvest2Res.getBody().getNetWeightKg()).isCloseTo(4600.0, offset(0.01));

    // Rejet perte > brut (HTTP 400 AGRIPARCELLE-400-007)
    ResponseEntity<ApiError> invalidLoss =
        post(
            "/api/v1/cycles/" + maizeCycle.getId() + "/harvests",
            new CreateHarvestDTO()
                .harvestDate(LocalDate.of(2026, 7, 12))
                .grossWeightKg(100.0)
                .sortingLossKg(150.0),
            adminToken,
            ApiError.class);
    assertThat(invalidLoss.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(invalidLoss.getBody()).isNotNull();
    assertThat(invalidLoss.getBody().code()).isEqualTo("AGRIPARCELLE-400-007");

    // GET /api/v1/cycles/{cycleId}/yield (< 2s)
    long startNanos = System.nanoTime();
    ResponseEntity<CycleYieldDTO> yieldRes =
        get("/api/v1/cycles/" + maizeCycle.getId() + "/yield", adminToken, CycleYieldDTO.class);
    long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;

    assertThat(yieldRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(elapsedMs).isLessThan(2000L);
    CycleYieldDTO yield = yieldRes.getBody();
    assertThat(yield).isNotNull();
    assertThat(yield.getHarvestCount()).isEqualTo(2);
    assertThat(yield.getTotalGrossWeightKg()).isCloseTo(11000.0, offset(0.01));
    assertThat(yield.getTotalSortingLossKg()).isCloseTo(500.0, offset(0.01));
    assertThat(yield.getTotalNetWeightKg()).isCloseTo(10500.0, offset(0.01));
    assertThat(yield.getGrossYieldKgPerHa()).isCloseTo(4400.0, offset(0.01));
    assertThat(yield.getNetYieldKgPerHa()).isCloseTo(4200.0, offset(0.01));
    assertThat(yield.getNetYieldTonsPerHa()).isCloseTo(4.20, offset(0.01));
    assertThat(yield.getVarianceVsTargetPercent()).isCloseTo(-6.67, offset(0.01));
    assertThat(yield.getTotalStageCost()).isCloseTo(360000.0, offset(0.01));
    assertThat(yield.getTotalInputCost()).isCloseTo(165000.0, offset(0.01));
    assertThat(yield.getTotalProductionCost()).isCloseTo(525000.0, offset(0.01));
    assertThat(yield.getUnitCostPerKg()).isCloseTo(50.0, offset(0.01));

    // Cycle 2 sur Parcelle Sud : Riz, 2.00 ha emblavés, campagne PETITE_SAISON_2026
    CropCycleDTO riceCycle =
        post(
                "/api/v1/parcels/" + parcelTwoId + "/cycles",
                new CreateCropCycleDTO()
                    .cropId(rice.getId())
                    .season("PETITE_SAISON_2026")
                    .startDate(LocalDate.of(2026, 8, 1))
                    .sownAreaHa(2.0)
                    .yieldTargetKgPerHa(4000.0),
                adminToken,
                CropCycleDTO.class)
            .getBody();
    assertThat(riceCycle).isNotNull();

    post(
        "/api/v1/cycles/" + riceCycle.getId() + "/stages",
        new CreateCulturalStageDTO()
            .name("Récolte riz")
            .status(CulturalStageStatusDTO.COMPLETED)
            .cost(180000.0),
        adminToken,
        CulturalStageDTO.class);

    post(
        "/api/v1/cycles/" + riceCycle.getId() + "/harvests",
        new CreateHarvestDTO()
            .harvestDate(LocalDate.of(2026, 12, 1))
            .grossWeightKg(9200.0)
            .sortingLossKg(200.0),
        adminToken,
        HarvestDTO.class);

    // GET /api/v1/farms/{farmId}/analytics/yields
    ResponseEntity<FarmYieldAnalyticsDTO> analyticsRes =
        get(
            "/api/v1/farms/" + farmId + "/analytics/yields",
            adminToken,
            FarmYieldAnalyticsDTO.class);
    assertThat(analyticsRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    FarmYieldAnalyticsDTO analytics = analyticsRes.getBody();
    assertThat(analytics).isNotNull();
    assertThat(analytics.getCycles()).hasSize(2);
    assertThat(analytics.getTotalSownAreaHa()).isCloseTo(4.5, offset(0.01));
    assertThat(analytics.getTotalNetWeightKg()).isCloseTo(19500.0, offset(0.01));
    assertThat(analytics.getByParcel())
        .extracting(ParcelYieldComparisonDTO::getParcelName)
        .containsExactly("Parcelle Nord", "Parcelle Sud");
    assertThat(analytics.getByCrop())
        .extracting(CropYieldComparisonDTO::getCropName)
        .containsExactly("Maïs", "Riz");
    assertThat(analytics.getBySeason())
        .extracting(SeasonYieldComparisonDTO::getSeason)
        .containsExactly("GRANDE_SAISON_2026", "PETITE_SAISON_2026");

    // Filtre par campagne
    ResponseEntity<FarmYieldAnalyticsDTO> filteredAnalytics =
        get(
            "/api/v1/farms/" + farmId + "/analytics/yields?season=PETITE_SAISON_2026",
            adminToken,
            FarmYieldAnalyticsDTO.class);
    assertThat(filteredAnalytics.getBody()).isNotNull();
    assertThat(filteredAnalytics.getBody().getCycles()).hasSize(1);
    assertThat(filteredAnalytics.getBody().getCycles().get(0).getCropName()).isEqualTo("Riz");

    // Isolation multi-tenant sur analytics & exports
    ResponseEntity<ApiError> forbiddenAnalytics =
        get("/api/v1/farms/" + farmId + "/analytics/yields", exploitantToken, ApiError.class);
    assertThat(forbiddenAnalytics.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    // Export PDF
    ResponseEntity<byte[]> pdfExport =
        get("/api/v1/farms/" + farmId + "/exports?format=pdf", adminToken, byte[].class);
    assertThat(pdfExport.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(pdfExport.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE))
        .contains("application/pdf");
    assertThat(pdfExport.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains(".pdf");
    try (PdfReader reader = new PdfReader(pdfExport.getBody())) {
      String page1 = new PdfTextExtractor(reader).getTextFromPage(1);
      assertThat(page1).contains("Exploitation Rendements");
      assertThat(page1).contains("Parcelle Nord");
    }

    // Export CSV UTF-8
    ResponseEntity<byte[]> csvExport =
        get("/api/v1/farms/" + farmId + "/exports?format=csv", adminToken, byte[].class);
    assertThat(csvExport.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(csvExport.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE)).contains("text/csv");
    try (CSVParser parser =
        CSVFormat.DEFAULT
            .builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .build()
            .parse(new StringReader(new String(csvExport.getBody(), StandardCharsets.UTF_8)))) {
      List<CSVRecord> rows = parser.getRecords();
      assertThat(rows).hasSize(2);
    }

    // Export GeoJSON
    ResponseEntity<byte[]> geoJsonExport =
        get("/api/v1/farms/" + farmId + "/exports?format=geojson", adminToken, byte[].class);
    assertThat(geoJsonExport.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(geoJsonExport.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE))
        .contains("application/geo+json");
    JsonNode geoRoot = objectMapper.readTree(geoJsonExport.getBody());
    assertThat(geoRoot.get("type").asText()).isEqualTo("FeatureCollection");
    assertThat(geoRoot.get("features")).hasSize(2);

    // Format inconnu -> 400 AGRIPARCELLE-400-008
    ResponseEntity<ApiError> badFormat =
        get("/api/v1/farms/" + farmId + "/exports?format=xml", adminToken, ApiError.class);
    assertThat(badFormat.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(badFormat.getBody()).isNotNull();
    assertThat(badFormat.getBody().code()).isEqualTo("AGRIPARCELLE-400-008");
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
