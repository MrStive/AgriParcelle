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
import cm.domeni.agriparcelle.domain.crop.PlannedStageTemplate;
import cm.domeni.agriparcelle.domain.crop.StageInput;
import cm.domeni.agriparcelle.domain.crop.StageInputRepository;
import cm.domeni.agriparcelle.domain.crop.StagePhoto;
import cm.domeni.agriparcelle.domain.crop.StagePhotoRepository;
import cm.domeni.agriparcelle.domain.exception.CropCycleNotFoundException;
import cm.domeni.agriparcelle.domain.exception.CropNotFoundException;
import cm.domeni.agriparcelle.domain.exception.InvalidCropCyclePayloadException;
import cm.domeni.agriparcelle.domain.exception.ParcelNotFoundException;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.agriparcelle.service.mapper.CropMapper;
import cm.domeni.generated.agriparcelle.dto.CreateCropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CropCycleService {

  private static final int DEFAULT_CYCLE_DAYS = 120;

  private final CropRepository cropRepository;
  private final CropCycleRepository cropCycleRepository;
  private final CulturalStageRepository culturalStageRepository;
  private final StageInputRepository stageInputRepository;
  private final StagePhotoRepository stagePhotoRepository;
  private final ParcelFetcher parcelFetcher;
  private final TenantContext tenantContext;
  private final CropMapper cropMapper;
  private final Clock clock;

  @Transactional
  public CropCycleDTO createCropCycle(UUID parcelId, @Nullable CreateCropCycleDTO request) {
    if (request == null) {
      throw new InvalidCropCyclePayloadException("create crop cycle payload is required");
    }
    if (request.getCropId() == null) {
      throw new InvalidCropCyclePayloadException("cropId is required");
    }
    LocalDate startDate = request.getStartDate();
    if (startDate == null) {
      throw new InvalidCropCyclePayloadException("startDate is required");
    }
    String rawSeason = request.getSeason();
    if (rawSeason == null || rawSeason.isBlank()) {
      throw new InvalidCropCyclePayloadException("season is required");
    }
    String season = rawSeason.trim();

    Parcel parcel = findScopedParcel(parcelId);
    Crop crop =
        cropRepository
            .loadCrop(new CropId(request.getCropId()))
            .orElseThrow(CropNotFoundException::new);

    BigDecimal parcelArea = parcel.getAreaHectares();
    BigDecimal sownAreaHa = resolveSownArea(request.getSownAreaHa(), parcelArea);
    BigDecimal yieldTargetKgPerHa =
        resolveYieldTarget(request.getYieldTargetKgPerHa(), crop.getTheoreticalYieldKgPerHa());
    BigDecimal expectedYieldKg =
        resolveExpectedYield(request.getExpectedYieldKg(), sownAreaHa, yieldTargetKgPerHa);

    int defaultDays =
        crop.getCycleDays() != null && crop.getCycleDays() > 0
            ? crop.getCycleDays()
            : DEFAULT_CYCLE_DAYS;
    LocalDate endDate;
    int durationDays;
    if (request.getEndDate() != null) {
      endDate = request.getEndDate();
      if (endDate.isBefore(startDate)) {
        throw new InvalidCropCyclePayloadException("endDate must not be before startDate");
      }
      durationDays = Math.max(1, (int) ChronoUnit.DAYS.between(startDate, endDate));
    } else {
      durationDays = defaultDays;
      endDate = startDate.plusDays(durationDays);
    }

    String variety =
        request.getVariety() != null && !request.getVariety().isBlank()
            ? request.getVariety().trim()
            : crop.getVariety();
    String label =
        request.getLabel() != null && !request.getLabel().isBlank()
            ? request.getLabel().trim()
            : crop.getName() + " - " + season;

    LocalDate today = LocalDate.now(clock);
    CropCycleStatus initialStatus =
        startDate.isAfter(today) ? CropCycleStatus.PLANNED : CropCycleStatus.IN_PROGRESS;

    CropCycleId cycleId = new CropCycleId(UUID.randomUUID());
    CropCycle savedCycle =
        cropCycleRepository.save(
            CropCycle.builder()
                .id(cycleId)
                .parcelId(parcel.getId())
                .cropId(crop.getId())
                .label(label)
                .variety(variety)
                .season(season)
                .startDate(startDate)
                .endDate(endDate)
                .status(initialStatus)
                .sownAreaHa(sownAreaHa)
                .yieldTargetKgPerHa(yieldTargetKgPerHa)
                .expectedYieldKg(expectedYieldKg)
                .createdAt(Instant.now(clock))
                .build());

    List<CulturalStage> plannedStages =
        PlannedStageTemplate.generateForCycle(savedCycle.getId(), startDate, durationDays).stream()
            .map(culturalStageRepository::save)
            .toList();

    List<CulturalStageDTO> stageDtos =
        plannedStages.stream()
            .map(stage -> cropMapper.map(stage, List.<StageInput>of(), List.<StagePhoto>of()))
            .toList();
    return cropMapper.map(savedCycle, crop.getName(), stageDtos);
  }

  @Transactional(readOnly = true)
  public List<CropCycleDTO> fetchCropCyclesByParcel(UUID parcelId) {
    Parcel parcel = findScopedParcel(parcelId);
    return cropCycleRepository.findByParcelId(parcel.getId()).stream()
        .map(this::assembleCycleDto)
        .toList();
  }

  @Transactional(readOnly = true)
  public CropCycleDTO getCropCycleById(UUID cycleId) {
    CropCycle cycle = findScopedCycle(cycleId);
    return assembleCycleDto(cycle);
  }

  CropCycle findScopedCycle(UUID cycleId) {
    CropCycle cycle =
        cropCycleRepository
            .loadCropCycle(new CropCycleId(cycleId))
            .orElseThrow(CropCycleNotFoundException::new);
    try {
      findScopedParcel(cycle.getParcelId().toUUID());
    } catch (ParcelNotFoundException exception) {
      throw new CropCycleNotFoundException();
    }
    return cycle;
  }

  private Parcel findScopedParcel(UUID parcelId) {
    if (tenantContext.isAdmin()) {
      return parcelFetcher.getById(parcelId);
    }
    return parcelFetcher.getByIdForFarm(parcelId, tenantContext.requireFarmId());
  }

  private CropCycleDTO assembleCycleDto(CropCycle cycle) {
    String cropName = cropRepository.loadCrop(cycle.getCropId()).map(Crop::getName).orElse(null);
    List<CulturalStageDTO> stageDtos =
        culturalStageRepository.findByCropCycleId(cycle.getId()).stream()
            .map(
                stage ->
                    cropMapper.map(
                        stage,
                        stageInputRepository.findByCulturalStageId(stage.getId()),
                        stagePhotoRepository.findByCulturalStageId(stage.getId())))
            .toList();
    return cropMapper.map(cycle, cropName, stageDtos);
  }

  private BigDecimal resolveSownArea(@Nullable Double requestedArea, BigDecimal parcelArea) {
    if (requestedArea == null) {
      return parcelArea;
    }
    if (!Double.isFinite(requestedArea) || requestedArea <= 0.0) {
      throw new InvalidCropCyclePayloadException("sownAreaHa must be strictly positive");
    }
    BigDecimal sown = BigDecimal.valueOf(requestedArea).setScale(4, RoundingMode.HALF_UP);
    if (sown.compareTo(parcelArea) > 0) {
      throw new InvalidCropCyclePayloadException("sownAreaHa must not exceed the parcel area");
    }
    return sown;
  }

  private @Nullable BigDecimal resolveYieldTarget(
      @Nullable Double requestedTarget, @Nullable BigDecimal theoreticalYield) {
    if (requestedTarget == null) {
      return theoreticalYield;
    }
    if (!Double.isFinite(requestedTarget) || requestedTarget < 0.0) {
      throw new InvalidCropCyclePayloadException("yieldTargetKgPerHa must not be negative");
    }
    return BigDecimal.valueOf(requestedTarget).setScale(2, RoundingMode.HALF_UP);
  }

  private @Nullable BigDecimal resolveExpectedYield(
      @Nullable Double requestedExpectedYield,
      BigDecimal sownAreaHa,
      @Nullable BigDecimal yieldTargetKgPerHa) {
    if (requestedExpectedYield != null) {
      if (!Double.isFinite(requestedExpectedYield) || requestedExpectedYield < 0.0) {
        throw new InvalidCropCyclePayloadException("expectedYieldKg must not be negative");
      }
      return BigDecimal.valueOf(requestedExpectedYield).setScale(3, RoundingMode.HALF_UP);
    }
    if (yieldTargetKgPerHa == null) {
      return null;
    }
    return sownAreaHa.multiply(yieldTargetKgPerHa).setScale(3, RoundingMode.HALF_UP);
  }
}
