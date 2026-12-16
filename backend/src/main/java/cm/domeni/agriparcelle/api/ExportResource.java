package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.FarmExportService;
import cm.domeni.agriparcelle.service.HarvestYieldService;
import cm.domeni.agriparcelle.service.export.FarmExportGenerator.ExportPayload;
import cm.domeni.generated.agriparcelle.api.ExportApi;
import cm.domeni.generated.agriparcelle.dto.FarmYieldAnalyticsDTO;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ExportResource implements ExportApi {

  private final HarvestYieldService harvestYieldService;
  private final FarmExportService farmExportService;

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<FarmYieldAnalyticsDTO> fetchFarmYieldAnalytics(
      UUID farmId, @Nullable UUID cropId, @Nullable String season, @Nullable UUID parcelId) {
    return ResponseEntity.ok(
        harvestYieldService.getFarmYieldAnalytics(farmId, cropId, season, parcelId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<Resource> exportFarmData(UUID farmId, String format) {
    ExportPayload payload = farmExportService.exportFarm(farmId, format);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(payload.contentType()))
        .header(
            HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + payload.filename() + "\"")
        .body(new ByteArrayResource(payload.content()));
  }
}
