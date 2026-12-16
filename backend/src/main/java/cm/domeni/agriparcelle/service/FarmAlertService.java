package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.domain.crop.Crop;
import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.crop.CropCycleRepository;
import cm.domeni.agriparcelle.domain.crop.CropCycleStatus;
import cm.domeni.agriparcelle.domain.crop.CropId;
import cm.domeni.agriparcelle.domain.crop.CropRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStageStatus;
import cm.domeni.agriparcelle.domain.exception.InvalidCulturalStagePayloadException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmFetcher;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.agriparcelle.service.mapper.CropMapper;
import cm.domeni.generated.agriparcelle.dto.AlertSeverityDTO;
import cm.domeni.generated.agriparcelle.dto.StageAlertDTO;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FarmAlertService {

  private static final int DEFAULT_HORIZON_DAYS = 7;
  private static final int MAX_HORIZON_DAYS = 90;
  private static final List<CropCycleStatus> ACTIVE_CYCLE_STATUSES =
      List.of(CropCycleStatus.PLANNED, CropCycleStatus.IN_PROGRESS);
  private static final List<CulturalStageStatus> ACTIONABLE_STAGE_STATUSES =
      List.of(CulturalStageStatus.PENDING, CulturalStageStatus.IN_PROGRESS);

  private final FarmFetcher farmFetcher;
  private final ParcelFetcher parcelFetcher;
  private final CropCycleRepository cropCycleRepository;
  private final CulturalStageRepository culturalStageRepository;
  private final CropRepository cropRepository;
  private final TenantContext tenantContext;
  private final CropMapper cropMapper;
  private final Clock clock;

  @Transactional(readOnly = true)
  public List<StageAlertDTO> fetchFarmAlerts(UUID farmId, @Nullable Integer horizonDays) {
    int horizon = horizonDays != null ? horizonDays : DEFAULT_HORIZON_DAYS;
    if (horizon < 0 || horizon > MAX_HORIZON_DAYS) {
      throw new InvalidCulturalStagePayloadException(
          "horizonDays must be between 0 and " + MAX_HORIZON_DAYS);
    }

    Farm farm = farmFetcher.getById(farmId);
    tenantContext.assertCanRead(farm);

    FarmId scopedFarmId = new FarmId(farmId);
    LocalDate today = LocalDate.now(clock);
    LocalDate dueBeforeOrOn = today.plusDays(horizon);

    List<CulturalStage> dueStages =
        culturalStageRepository.findDueStagesForFarm(
            scopedFarmId, ACTIVE_CYCLE_STATUSES, ACTIONABLE_STAGE_STATUSES, dueBeforeOrOn);
    if (dueStages.isEmpty()) {
      return List.of();
    }

    Set<CropCycleId> cycleIds =
        dueStages.stream().map(CulturalStage::getCropCycleId).collect(Collectors.toSet());
    Map<CropCycleId, CropCycle> cyclesById =
        cropCycleRepository.findByIds(cycleIds).stream()
            .collect(Collectors.toMap(CropCycle::getId, Function.identity()));
    Map<ParcelId, Parcel> parcelsById =
        parcelFetcher.loadParcelsByFarm(scopedFarmId).stream()
            .collect(Collectors.toMap(Parcel::getId, Function.identity()));
    Map<CropId, Crop> cropsById =
        cropRepository.findAll().stream()
            .collect(Collectors.toMap(Crop::getId, Function.identity()));

    List<StageAlertDTO> alerts = new ArrayList<>(dueStages.size());
    for (CulturalStage stage : dueStages) {
      CropCycle cycle = cyclesById.get(stage.getCropCycleId());
      if (cycle == null) {
        continue;
      }
      Parcel parcel = parcelsById.get(cycle.getParcelId());
      if (parcel == null) {
        continue;
      }
      LocalDate dueDate = stage.getEndDate() != null ? stage.getEndDate() : stage.getStartDate();
      if (dueDate == null) {
        continue;
      }
      Crop crop = cropsById.get(cycle.getCropId());
      int daysUntilDue = (int) ChronoUnit.DAYS.between(today, dueDate);
      AlertSeverityDTO severity =
          dueDate.isBefore(today) ? AlertSeverityDTO.OVERDUE : AlertSeverityDTO.DUE_SOON;
      String parcelName = parcel.getName() != null ? parcel.getName().getValue() : "";

      alerts.add(
          new StageAlertDTO()
              .stageId(stage.getId().toUUID())
              .cycleId(cycle.getId().toUUID())
              .parcelId(parcel.getId().toUUID())
              .parcelName(parcelName)
              .farmId(farmId)
              .cropId(cycle.getCropId().toUUID())
              .cropName(crop != null ? crop.getName() : null)
              .stageCode(stage.getCode())
              .stageName(stage.getName())
              .stageOrder(stage.getStageOrder())
              .stageStatus(cropMapper.map(stage.getStatus()))
              .dueDate(dueDate)
              .daysUntilDue(daysUntilDue)
              .severity(severity));
    }
    return alerts;
  }
}
