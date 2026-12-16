package cm.domeni.agriparcelle.service.export;

import cm.domeni.agriparcelle.domain.exception.InvalidExportFormatException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.service.mapper.ParcelMapper;
import cm.domeni.generated.agriparcelle.dto.CropYieldComparisonDTO;
import cm.domeni.generated.agriparcelle.dto.CycleYieldSummaryDTO;
import cm.domeni.generated.agriparcelle.dto.FarmYieldAnalyticsDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonPolygonDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelYieldComparisonDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FarmExportGenerator {

  private final ParcelMapper parcelMapper;
  private final ObjectMapper objectMapper;

  public ExportPayload generate(
      ExportFormat format, Farm farm, List<Parcel> parcels, FarmYieldAnalyticsDTO analytics) {
    return switch (format) {
      case PDF -> generatePdf(farm, analytics);
      case CSV -> generateCsv(farm, analytics);
      case GEOJSON -> generateGeoJson(farm, parcels, analytics);
    };
  }

  public ExportPayload generatePdf(Farm farm, FarmYieldAnalyticsDTO analytics) {
    ByteArrayOutputStream baos = new ByteArrayOutputStream();
    Document document = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
    try {
      PdfWriter.getInstance(document, baos);
      document.open();

      Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.BLACK);
      Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Color.BLACK);
      Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
      Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
      Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);

      String farmName = farm.getName() != null ? farm.getName().getValue() : "";
      Paragraph title = new Paragraph("Rapport de rendements — " + farmName, titleFont);
      title.setSpacingAfter(6f);
      document.add(title);

      String location =
          List.of(
                  farm.getRegion() != null ? farm.getRegion() : "",
                  farm.getCity() != null ? farm.getCity() : "")
              .stream()
              .filter(s -> !s.isBlank())
              .collect(Collectors.joining(" / "));
      String kpiLine =
          String.format(
              Locale.ROOT,
              "Exploitation : %s%s | Surface emblavée totale : %.2f ha | Poids net total : %.2f kg"
                  + " | Rendement net moyen : %.2f kg/ha (%.4f t/ha) | Coût total : %.2f | Coût"
                  + " unitaire moyen : %s /kg",
              farmName,
              location.isBlank() ? "" : " (" + location + ")",
              analytics.getTotalSownAreaHa(),
              analytics.getTotalNetWeightKg(),
              analytics.getAverageNetYieldKgPerHa(),
              analytics.getAverageNetYieldTonsPerHa(),
              analytics.getTotalProductionCost(),
              formatNullable(analytics.getAverageUnitCostPerKg(), "%.2f"));
      Paragraph summary = new Paragraph(kpiLine, bodyFont);
      summary.setSpacingAfter(12f);
      document.add(summary);

      Paragraph cyclesTitle = new Paragraph("Détail par cycle cultural", sectionFont);
      cyclesTitle.setSpacingAfter(6f);
      document.add(cyclesTitle);

      PdfPTable cycleTable = new PdfPTable(11);
      cycleTable.setWidthPercentage(100);
      cycleTable.setWidths(new float[] {14f, 10f, 10f, 11f, 7f, 8f, 8f, 9f, 11f, 6f, 6f});
      addHeaders(
          cycleTable,
          headerFont,
          "Parcelle",
          "Culture",
          "Variété",
          "Campagne",
          "Surf (ha)",
          "Brut (kg)",
          "Net (kg)",
          "Rdt brut",
          "Rdt net (kg/ha | t/ha)",
          "Écart %",
          "Coût/kg");

      for (CycleYieldSummaryDTO cycle : analytics.getCycles()) {
        addCell(cycleTable, cycle.getParcelName(), cellFont);
        addCell(cycleTable, nullSafe(cycle.getCropName()), cellFont);
        addCell(cycleTable, nullSafe(cycle.getVariety()), cellFont);
        addCell(cycleTable, nullSafe(cycle.getSeason()), cellFont);
        addCell(cycleTable, fmt(cycle.getSownAreaHa(), "%.2f"), cellFont);
        addCell(cycleTable, fmt(cycle.getTotalGrossWeightKg(), "%.2f"), cellFont);
        addCell(cycleTable, fmt(cycle.getTotalNetWeightKg(), "%.2f"), cellFont);
        addCell(cycleTable, fmt(cycle.getGrossYieldKgPerHa(), "%.2f"), cellFont);
        addCell(
            cycleTable,
            String.format(
                Locale.ROOT,
                "%.2f | %.3f",
                cycle.getNetYieldKgPerHa(),
                cycle.getNetYieldTonsPerHa()),
            cellFont);
        addCell(cycleTable, formatNullable(cycle.getVarianceVsTargetPercent(), "%.2f%%"), cellFont);
        addCell(cycleTable, formatNullable(cycle.getUnitCostPerKg(), "%.2f"), cellFont);
      }
      document.add(cycleTable);

      if (!analytics.getByCrop().isEmpty()) {
        Paragraph cropTitle = new Paragraph("Comparatif par culture", sectionFont);
        cropTitle.setSpacingBefore(12f);
        cropTitle.setSpacingAfter(6f);
        document.add(cropTitle);

        PdfPTable cropTable = new PdfPTable(7);
        cropTable.setWidthPercentage(100);
        addHeaders(
            cropTable,
            headerFont,
            "Culture",
            "Cycles",
            "Surface (ha)",
            "Net (kg)",
            "Rdt net (kg/ha)",
            "Écart obj (%)",
            "Coût unit (/kg)");
        for (CropYieldComparisonDTO crop : analytics.getByCrop()) {
          addCell(cropTable, crop.getCropName(), cellFont);
          addCell(cropTable, String.valueOf(crop.getCycleCount()), cellFont);
          addCell(cropTable, fmt(crop.getTotalSownAreaHa(), "%.2f"), cellFont);
          addCell(cropTable, fmt(crop.getTotalNetWeightKg(), "%.2f"), cellFont);
          addCell(cropTable, fmt(crop.getNetYieldKgPerHa(), "%.2f"), cellFont);
          addCell(cropTable, formatNullable(crop.getVarianceVsTargetPercent(), "%.2f%%"), cellFont);
          addCell(cropTable, formatNullable(crop.getUnitCostPerKg(), "%.2f"), cellFont);
        }
        document.add(cropTable);
      }
    } catch (DocumentException exception) {
      throw new IllegalStateException("Unable to generate PDF farm export", exception);
    } finally {
      if (document.isOpen()) {
        document.close();
      }
    }
    return new ExportPayload(
        baos.toByteArray(), "application/pdf", "farm-" + farm.getId().getValue() + "-yields.pdf");
  }

  public ExportPayload generateCsv(Farm farm, FarmYieldAnalyticsDTO analytics) {
    ByteArrayOutputStream baos = new ByteArrayOutputStream();
    CSVFormat format =
        CSVFormat.DEFAULT
            .builder()
            .setHeader(
                "cycle_id",
                "parcel_id",
                "parcel_name",
                "crop_code",
                "crop_name",
                "variety",
                "season",
                "sown_area_ha",
                "gross_weight_kg",
                "sorting_loss_kg",
                "net_weight_kg",
                "gross_yield_kg_ha",
                "net_yield_kg_ha",
                "net_yield_t_ha",
                "target_yield_kg_ha",
                "variance_vs_target_pct",
                "total_stage_cost",
                "total_input_cost",
                "total_production_cost",
                "unit_cost_per_kg")
            .build();
    try (OutputStreamWriter writer = new OutputStreamWriter(baos, StandardCharsets.UTF_8);
        CSVPrinter printer = new CSVPrinter(writer, format)) {
      for (CycleYieldSummaryDTO cycle : analytics.getCycles()) {
        printer.printRecord(
            cycle.getCycleId(),
            cycle.getParcelId(),
            cycle.getParcelName(),
            nullSafe(cycle.getCropCode()),
            nullSafe(cycle.getCropName()),
            nullSafe(cycle.getVariety()),
            nullSafe(cycle.getSeason()),
            fmt(cycle.getSownAreaHa(), "%.4f"),
            fmt(cycle.getTotalGrossWeightKg(), "%.3f"),
            fmt(cycle.getTotalSortingLossKg(), "%.3f"),
            fmt(cycle.getTotalNetWeightKg(), "%.3f"),
            fmt(cycle.getGrossYieldKgPerHa(), "%.4f"),
            fmt(cycle.getNetYieldKgPerHa(), "%.4f"),
            fmt(cycle.getNetYieldTonsPerHa(), "%.6f"),
            formatNullable(cycle.getTargetYieldKgPerHa(), "%.2f"),
            formatNullable(cycle.getVarianceVsTargetPercent(), "%.4f"),
            fmt(cycle.getTotalStageCost(), "%.2f"),
            fmt(cycle.getTotalInputCost(), "%.2f"),
            fmt(cycle.getTotalProductionCost(), "%.2f"),
            formatNullable(cycle.getUnitCostPerKg(), "%.4f"));
      }
      printer.flush();
    } catch (IOException exception) {
      throw new IllegalStateException("Unable to generate CSV farm export", exception);
    }
    return new ExportPayload(
        baos.toByteArray(),
        "text/csv;charset=UTF-8",
        "farm-" + farm.getId().getValue() + "-yields.csv");
  }

  public ExportPayload generateGeoJson(
      Farm farm, List<Parcel> parcels, FarmYieldAnalyticsDTO analytics) {
    Map<UUID, ParcelYieldComparisonDTO> yieldByParcelId =
        analytics.getByParcel().stream()
            .collect(Collectors.toMap(ParcelYieldComparisonDTO::getParcelId, Function.identity()));

    List<Map<String, @Nullable Object>> features = new ArrayList<>(parcels.size());
    for (Parcel parcel : parcels) {
      UUID parcelUuid = parcel.getId().toUUID();
      GeoJsonPolygonDTO geometry = parcelMapper.map(parcel.getBoundary());
      ParcelYieldComparisonDTO yield = yieldByParcelId.get(parcelUuid);

      Map<String, @Nullable Object> properties = new LinkedHashMap<>();
      properties.put("id", parcelUuid.toString());
      properties.put("name", parcel.getName() != null ? parcel.getName().getValue() : "");
      properties.put("farmId", farm.getId().getValue());
      properties.put("cropType", parcel.getCropType() != null ? parcel.getCropType().name() : null);
      properties.put("status", parcel.getStatus() != null ? parcel.getStatus().name() : null);
      properties.put("soilType", parcel.getSoilType() != null ? parcel.getSoilType().name() : null);
      properties.put(
          "areaHectares",
          parcel.getAreaHectares() != null ? parcel.getAreaHectares().doubleValue() : null);
      properties.put(
          "perimeterM",
          parcel.getPerimeterM() != null ? parcel.getPerimeterM().doubleValue() : null);
      properties.put("cycleCount", yield != null ? yield.getCycleCount() : 0);
      properties.put("totalSownAreaHa", yield != null ? yield.getTotalSownAreaHa() : 0.0);
      properties.put("totalGrossWeightKg", yield != null ? yield.getTotalGrossWeightKg() : 0.0);
      properties.put("totalSortingLossKg", yield != null ? yield.getTotalSortingLossKg() : 0.0);
      properties.put("totalNetWeightKg", yield != null ? yield.getTotalNetWeightKg() : 0.0);
      properties.put("grossYieldKgPerHa", yield != null ? yield.getGrossYieldKgPerHa() : 0.0);
      properties.put("netYieldKgPerHa", yield != null ? yield.getNetYieldKgPerHa() : 0.0);
      properties.put("netYieldTonsPerHa", yield != null ? yield.getNetYieldTonsPerHa() : 0.0);
      properties.put("totalProductionCost", yield != null ? yield.getTotalProductionCost() : 0.0);
      properties.put("unitCostPerKg", yield != null ? yield.getUnitCostPerKg() : null);

      Map<String, @Nullable Object> feature = new LinkedHashMap<>();
      feature.put("type", "Feature");
      feature.put("id", parcelUuid.toString());
      feature.put("geometry", geometry);
      feature.put("properties", properties);
      features.add(feature);
    }

    Map<String, @Nullable Object> collection = new LinkedHashMap<>();
    collection.put("type", "FeatureCollection");
    collection.put("features", features);

    try {
      byte[] bytes = objectMapper.writeValueAsBytes(collection);
      return new ExportPayload(
          bytes,
          "application/geo+json;charset=UTF-8",
          "farm-" + farm.getId().getValue() + "-parcels-yields.geojson");
    } catch (IOException exception) {
      throw new IllegalStateException("Unable to generate GeoJSON farm export", exception);
    }
  }

  private static void addHeaders(PdfPTable table, Font font, String... headers) {
    Color headerBg = new Color(34, 84, 61);
    for (String header : headers) {
      PdfPCell cell = new PdfPCell(new Phrase(header, font));
      cell.setBackgroundColor(headerBg);
      cell.setPadding(4f);
      cell.setHorizontalAlignment(Element.ALIGN_CENTER);
      table.addCell(cell);
    }
  }

  private static void addCell(PdfPTable table, String value, Font font) {
    PdfPCell cell = new PdfPCell(new Phrase(value, font));
    cell.setPadding(3f);
    table.addCell(cell);
  }

  private static String fmt(@Nullable Double value, String pattern) {
    return value == null ? "" : String.format(Locale.ROOT, pattern, value);
  }

  private static String formatNullable(@Nullable Double value, String pattern) {
    return value == null ? "-" : String.format(Locale.ROOT, pattern, value);
  }

  private static String nullSafe(@Nullable String value) {
    return value == null ? "" : value;
  }

  public enum ExportFormat {
    PDF,
    CSV,
    GEOJSON;

    public static ExportFormat parse(@Nullable String raw) {
      if (raw == null || raw.isBlank()) {
        throw new InvalidExportFormatException(
            "export format is required: expected pdf, csv or geojson");
      }
      return switch (raw.trim().toLowerCase(Locale.ROOT)) {
        case "pdf" -> PDF;
        case "csv" -> CSV;
        case "geojson" -> GEOJSON;
        default ->
            throw new InvalidExportFormatException(
                "unsupported export format '" + raw + "': expected pdf, csv or geojson");
      };
    }
  }

  public record ExportPayload(byte[] content, String contentType, String filename) {}
}
