package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmFetcher;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.agriparcelle.service.export.FarmExportGenerator;
import cm.domeni.agriparcelle.service.export.FarmExportGenerator.ExportFormat;
import cm.domeni.agriparcelle.service.export.FarmExportGenerator.ExportPayload;
import cm.domeni.generated.agriparcelle.dto.FarmYieldAnalyticsDTO;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FarmExportService {

  private final FarmFetcher farmFetcher;
  private final ParcelFetcher parcelFetcher;
  private final HarvestYieldService harvestYieldService;
  private final FarmExportGenerator farmExportGenerator;
  private final TenantContext tenantContext;

  @Transactional(readOnly = true)
  public ExportPayload exportFarm(UUID farmId, String format) {
    ExportFormat parsedFormat = ExportFormat.parse(format);
    Farm farm = farmFetcher.getById(farmId);
    tenantContext.assertCanRead(farm);

    List<Parcel> parcels = parcelFetcher.loadParcelsByFarm(new FarmId(farmId));
    FarmYieldAnalyticsDTO analytics =
        harvestYieldService.getFarmYieldAnalytics(farmId, null, null, null);
    return farmExportGenerator.generate(parsedFormat, farm, parcels, analytics);
  }
}
