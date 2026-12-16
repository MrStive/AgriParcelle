package cm.domeni.agriparcelle.service.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

import cm.domeni.agriparcelle.domain.exception.InvalidExportFormatException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmName;
import cm.domeni.agriparcelle.domain.parcel.CropType;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import cm.domeni.agriparcelle.domain.parcel.SoilType;
import cm.domeni.agriparcelle.service.export.FarmExportGenerator.ExportFormat;
import cm.domeni.agriparcelle.service.export.FarmExportGenerator.ExportPayload;
import cm.domeni.agriparcelle.service.mapper.ParcelMapper;
import cm.domeni.generated.agriparcelle.dto.CropYieldComparisonDTO;
import cm.domeni.generated.agriparcelle.dto.CycleYieldSummaryDTO;
import cm.domeni.generated.agriparcelle.dto.FarmYieldAnalyticsDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelYieldComparisonDTO;
import cm.domeni.generated.agriparcelle.dto.SeasonYieldComparisonDTO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.mapstruct.factory.Mappers;

class FarmExportGeneratorTest {

  private static final GeometryFactory GEOMETRY_FACTORY =
      new GeometryFactory(new PrecisionModel(), 4326);

  private FarmExportGenerator generator;
  private ObjectMapper objectMapper;

  @BeforeEach
  void setUp() {
    objectMapper = new ObjectMapper();
    generator = new FarmExportGenerator(Mappers.getMapper(ParcelMapper.class), objectMapper);
  }

  @Test
  void generatePdfShouldProduceReadablePdfWithYieldIndicators() throws Exception {
    Fixture fixture = sampleFixture();

    ExportPayload payload =
        generator.generate(
            ExportFormat.PDF, fixture.farm(), fixture.parcels(), fixture.analytics());

    assertThat(payload.contentType()).isEqualTo("application/pdf");
    assertThat(payload.filename()).endsWith(".pdf");
    assertThat(new String(payload.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

    try (PdfReader reader = new PdfReader(payload.content())) {
      assertThat(reader.getNumberOfPages()).isGreaterThanOrEqualTo(1);
      String text = new PdfTextExtractor(reader).getTextFromPage(1);
      assertThat(text).contains("Exploitation Test Export");
      assertThat(text).contains("Parcelle Étang");
      assertThat(text).contains("Maïs");
      assertThat(text).contains("4200.00");
    }
  }

  @Test
  void generateCsvShouldProduceUtf8CsvWithExpectedColumnsAndValues() throws Exception {
    Fixture fixture = sampleFixture();

    ExportPayload payload =
        generator.generate(
            ExportFormat.CSV, fixture.farm(), fixture.parcels(), fixture.analytics());

    assertThat(payload.contentType()).isEqualTo("text/csv;charset=UTF-8");
    assertThat(payload.filename()).endsWith(".csv");

    String csvText = new String(payload.content(), StandardCharsets.UTF_8);
    try (CSVParser parser =
        CSVFormat.DEFAULT
            .builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .build()
            .parse(new StringReader(csvText))) {
      List<CSVRecord> records = parser.getRecords();
      assertThat(records).hasSize(1);
      CSVRecord row = records.get(0);
      assertThat(row.get("parcel_name")).isEqualTo("Parcelle Étang");
      assertThat(row.get("crop_name")).isEqualTo("Maïs");
      assertThat(row.get("season")).isEqualTo("GRANDE_SAISON_2026");
      assertThat(Double.parseDouble(row.get("net_weight_kg"))).isCloseTo(10500.0, offset(0.01));
      assertThat(Double.parseDouble(row.get("gross_yield_kg_ha"))).isCloseTo(4400.0, offset(0.01));
      assertThat(Double.parseDouble(row.get("net_yield_kg_ha"))).isCloseTo(4200.0, offset(0.01));
      assertThat(Double.parseDouble(row.get("net_yield_t_ha"))).isCloseTo(4.20, offset(0.01));
      assertThat(Double.parseDouble(row.get("variance_vs_target_pct")))
          .isCloseTo(-6.67, offset(0.01));
      assertThat(Double.parseDouble(row.get("unit_cost_per_kg"))).isCloseTo(50.0, offset(0.01));
    }
  }

  @Test
  void generateGeoJsonShouldProduceRfc7946FeatureCollectionWithYieldProperties() throws Exception {
    Fixture fixture = sampleFixture();

    ExportPayload payload =
        generator.generate(
            ExportFormat.GEOJSON, fixture.farm(), fixture.parcels(), fixture.analytics());

    assertThat(payload.contentType()).isEqualTo("application/geo+json;charset=UTF-8");
    assertThat(payload.filename()).endsWith(".geojson");

    JsonNode root = objectMapper.readTree(payload.content());
    assertThat(root.get("type").asText()).isEqualTo("FeatureCollection");
    assertThat(root.get("features")).hasSize(1);

    JsonNode feature = root.get("features").get(0);
    assertThat(feature.get("type").asText()).isEqualTo("Feature");
    assertThat(feature.get("geometry").get("type").asText()).isEqualTo("Polygon");
    assertThat(feature.get("geometry").get("coordinates").get(0)).hasSize(5);

    JsonNode props = feature.get("properties");
    assertThat(props.get("name").asText()).isEqualTo("Parcelle Étang");
    assertThat(props.get("netYieldKgPerHa").asDouble()).isCloseTo(4200.0, offset(0.01));
    assertThat(props.get("netYieldTonsPerHa").asDouble()).isCloseTo(4.20, offset(0.01));
    assertThat(props.get("unitCostPerKg").asDouble()).isCloseTo(50.0, offset(0.01));
  }

  @Test
  void parseExportFormatShouldRejectUnsupportedFormats() {
    assertThatThrownBy(() -> ExportFormat.parse("xlsx"))
        .isInstanceOf(InvalidExportFormatException.class)
        .hasMessageContaining("pdf, csv or geojson");
  }

  private Fixture sampleFixture() {
    UUID farmId = UUID.randomUUID();
    UUID parcelId = UUID.randomUUID();
    UUID cropId = UUID.randomUUID();
    UUID cycleId = UUID.randomUUID();

    Farm farm =
        Farm.builder()
            .id(new FarmId(farmId))
            .name(new FarmName("Exploitation Test Export"))
            .region("Centre")
            .city("Yaoundé")
            .createdAt(Instant.now())
            .build();

    Polygon polygon =
        GEOMETRY_FACTORY.createPolygon(
            new Coordinate[] {
              new Coordinate(11.49, 3.86),
              new Coordinate(11.50, 3.86),
              new Coordinate(11.50, 3.87),
              new Coordinate(11.49, 3.87),
              new Coordinate(11.49, 3.86)
            });

    Parcel parcel =
        Parcel.builder()
            .id(new ParcelId(parcelId))
            .name(new ParcelName("Parcelle Étang"))
            .farmId(new FarmId(farmId))
            .cropType(CropType.MAIZE)
            .status(ParcelStatus.ACTIVE)
            .soilType(SoilType.FERRALSOL)
            .areaHectares(new BigDecimal("2.5000"))
            .perimeterM(new BigDecimal("632.00"))
            .boundary(polygon)
            .createdAt(Instant.now())
            .build();

    CycleYieldSummaryDTO cycleSummary =
        new CycleYieldSummaryDTO()
            .cycleId(cycleId)
            .parcelId(parcelId)
            .parcelName("Parcelle Étang")
            .cropId(cropId)
            .cropCode("MAIS")
            .cropName("Maïs")
            .variety("CMS 8704")
            .season("GRANDE_SAISON_2026")
            .sownAreaHa(2.5)
            .harvestCount(2)
            .totalGrossWeightKg(11000.0)
            .totalSortingLossKg(500.0)
            .totalNetWeightKg(10500.0)
            .grossYieldKgPerHa(4400.0)
            .netYieldKgPerHa(4200.0)
            .netYieldTonsPerHa(4.2)
            .targetYieldKgPerHa(4500.0)
            .varianceVsTargetPercent(-6.6667)
            .totalStageCost(360000.0)
            .totalInputCost(165000.0)
            .totalProductionCost(525000.0)
            .unitCostPerKg(50.0);

    FarmYieldAnalyticsDTO analytics =
        new FarmYieldAnalyticsDTO()
            .farmId(farmId)
            .farmName("Exploitation Test Export")
            .totalSownAreaHa(2.5)
            .totalGrossWeightKg(11000.0)
            .totalSortingLossKg(500.0)
            .totalNetWeightKg(10500.0)
            .averageGrossYieldKgPerHa(4400.0)
            .averageNetYieldKgPerHa(4200.0)
            .averageNetYieldTonsPerHa(4.2)
            .totalProductionCost(525000.0)
            .averageUnitCostPerKg(50.0)
            .cycles(List.of(cycleSummary))
            .byParcel(
                List.of(
                    new ParcelYieldComparisonDTO()
                        .parcelId(parcelId)
                        .parcelName("Parcelle Étang")
                        .cycleCount(1)
                        .totalSownAreaHa(2.5)
                        .totalGrossWeightKg(11000.0)
                        .totalSortingLossKg(500.0)
                        .totalNetWeightKg(10500.0)
                        .grossYieldKgPerHa(4400.0)
                        .netYieldKgPerHa(4200.0)
                        .netYieldTonsPerHa(4.2)
                        .totalProductionCost(525000.0)
                        .unitCostPerKg(50.0)))
            .byCrop(
                List.of(
                    new CropYieldComparisonDTO()
                        .cropId(cropId)
                        .cropCode("MAIS")
                        .cropName("Maïs")
                        .cycleCount(1)
                        .totalSownAreaHa(2.5)
                        .totalGrossWeightKg(11000.0)
                        .totalSortingLossKg(500.0)
                        .totalNetWeightKg(10500.0)
                        .grossYieldKgPerHa(4400.0)
                        .netYieldKgPerHa(4200.0)
                        .netYieldTonsPerHa(4.2)
                        .targetYieldKgPerHa(4500.0)
                        .varianceVsTargetPercent(-6.6667)
                        .totalProductionCost(525000.0)
                        .unitCostPerKg(50.0)))
            .bySeason(
                List.of(
                    new SeasonYieldComparisonDTO()
                        .season("GRANDE_SAISON_2026")
                        .cycleCount(1)
                        .totalSownAreaHa(2.5)
                        .totalGrossWeightKg(11000.0)
                        .totalSortingLossKg(500.0)
                        .totalNetWeightKg(10500.0)
                        .grossYieldKgPerHa(4400.0)
                        .netYieldKgPerHa(4200.0)
                        .netYieldTonsPerHa(4.2)
                        .totalProductionCost(525000.0)
                        .unitCostPerKg(50.0)));

    return new Fixture(farm, List.of(parcel), analytics);
  }

  private record Fixture(Farm farm, List<Parcel> parcels, FarmYieldAnalyticsDTO analytics) {}
}
