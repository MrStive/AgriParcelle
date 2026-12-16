package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.domain.crop.Crop;
import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.crop.CropCycleRepository;
import cm.domeni.agriparcelle.domain.crop.CropId;
import cm.domeni.agriparcelle.domain.crop.CropRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.CulturalStageRepository;
import cm.domeni.agriparcelle.domain.crop.StageInput;
import cm.domeni.agriparcelle.domain.crop.StageInputRepository;
import cm.domeni.agriparcelle.domain.exception.InvalidHarvestPayloadException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmFetcher;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.harvest.Harvest;
import cm.domeni.agriparcelle.domain.harvest.HarvestId;
import cm.domeni.agriparcelle.domain.harvest.HarvestRepository;
import cm.domeni.agriparcelle.domain.harvest.YieldCalculator;
import cm.domeni.agriparcelle.domain.harvest.YieldMetrics;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.generated.agriparcelle.dto.CreateHarvestDTO;
import cm.domeni.generated.agriparcelle.dto.CropYieldComparisonDTO;
import cm.domeni.generated.agriparcelle.dto.CycleYieldDTO;
import cm.domeni.generated.agriparcelle.dto.CycleYieldSummaryDTO;
import cm.domeni.generated.agriparcelle.dto.FarmYieldAnalyticsDTO;
import cm.domeni.generated.agriparcelle.dto.HarvestDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelYieldComparisonDTO;
import cm.domeni.generated.agriparcelle.dto.SeasonYieldComparisonDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HarvestYieldService {

  private final CropCycleService cropCycleService;
  private final HarvestRepository harvestRepository;
  private final CropCycleRepository cropCycleRepository;
  private final CulturalStageRepository culturalStageRepository;
  private final StageInputRepository stageInputRepository;
  private final CropRepository cropRepository;
  private final ParcelFetcher parcelFetcher;
  private final FarmFetcher farmFetcher;
  private final TenantContext tenantContext;
  private final Clock clock;

  @Transactional
  public HarvestDTO createHarvest(UUID cycleId, @Nullable CreateHarvestDTO request) {
    if (request == null) {
      throw new InvalidHarvestPayloadException("create harvest payload is required");
    }
    LocalDate harvestDate = request.getHarvestDate();
    if (harvestDate == null) {
      throw new InvalidHarvestPayloadException("harvestDate is required");
    }
    Double rawGross = request.getGrossWeightKg();
    if (rawGross == null || !Double.isFinite(rawGross) || rawGross <= 0.0) {
      throw new InvalidHarvestPayloadException("grossWeightKg must be strictly positive");
    }
    BigDecimal grossWeightKg = BigDecimal.valueOf(rawGross).setScale(3, RoundingMode.HALF_UP);

    Double rawLoss = request.getSortingLossKg();
    BigDecimal sortingLossKg;
    if (rawLoss == null) {
      sortingLossKg = BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
    } else {
      if (!Double.isFinite(rawLoss) || rawLoss < 0.0) {
        throw new InvalidHarvestPayloadException("sortingLossKg must not be negative");
      }
      sortingLossKg = BigDecimal.valueOf(rawLoss).setScale(3, RoundingMode.HALF_UP);
    }

    BigDecimal netWeightKg = YieldCalculator.computeNetWeightKg(grossWeightKg, sortingLossKg);

    CropCycle cycle = cropCycleService.findScopedCycle(cycleId);

    String qualityGrade =
        request.getQualityGrade() != null && !request.getQualityGrade().isBlank()
            ? request.getQualityGrade().trim()
            : null;
    String notes =
        request.getNotes() != null && !request.getNotes().isBlank()
            ? request.getNotes().trim()
            : null;

    Harvest saved =
        harvestRepository.save(
            Harvest.builder()
                .id(new HarvestId(UUID.randomUUID()))
                .cropCycleId(cycle.getId())
                .harvestDate(harvestDate)
                .quantityKg(grossWeightKg)
                .sortingLossKg(sortingLossKg)
                .netWeightKg(netWeightKg)
                .qualityGrade(qualityGrade)
                .notes(notes)
                .createdAt(Instant.now(clock))
                .build());
    return mapHarvest(saved);
  }

  @Transactional(readOnly = true)
  public CycleYieldDTO getCycleYield(UUID cycleId) {
    CropCycle cycle = cropCycleService.findScopedCycle(cycleId);
    Parcel parcel = parcelFetcher.getById(cycle.getParcelId().toUUID());
    Crop crop = cropRepository.loadCrop(cycle.getCropId()).orElse(null);

    List<CulturalStage> stages = culturalStageRepository.findByCropCycleId(cycle.getId());
    List<CulturalStageId> stageIds = stages.stream().map(CulturalStage::getId).toList();
    List<StageInput> inputs = stageInputRepository.findByCulturalStageIds(stageIds);
    List<Harvest> harvests = harvestRepository.findByCropCycleId(cycle.getId());

    BigDecimal sownAreaHa = resolveSownArea(cycle, parcel);
    BigDecimal targetYieldKgPerHa = resolveTargetYield(cycle, crop);
    List<BigDecimal> stageCosts = extractStageCosts(stages);
    List<BigDecimal> inputCosts = extractInputCosts(inputs);

    YieldMetrics metrics =
        YieldCalculator.calculate(sownAreaHa, targetYieldKgPerHa, harvests, stageCosts, inputCosts);

    String parcelName = parcel.getName() != null ? parcel.getName().getValue() : "";
    return new CycleYieldDTO()
        .cycleId(cycle.getId().toUUID())
        .parcelId(parcel.getId().toUUID())
        .parcelName(parcelName)
        .cropId(cycle.getCropId().toUUID())
        .cropCode(crop != null ? crop.getCode() : null)
        .cropName(crop != null ? crop.getName() : null)
        .variety(cycle.getVariety())
        .season(cycle.getSeason())
        .sownAreaHa(metrics.sownAreaHa().doubleValue())
        .harvestCount(metrics.harvestCount())
        .totalGrossWeightKg(metrics.totalGrossWeightKg().doubleValue())
        .totalSortingLossKg(metrics.totalSortingLossKg().doubleValue())
        .totalNetWeightKg(metrics.totalNetWeightKg().doubleValue())
        .grossYieldKgPerHa(metrics.grossYieldKgPerHa().doubleValue())
        .netYieldKgPerHa(metrics.netYieldKgPerHa().doubleValue())
        .netYieldTonsPerHa(metrics.netYieldTonsPerHa().doubleValue())
        .targetYieldKgPerHa(toDouble(metrics.targetYieldKgPerHa()))
        .varianceVsTargetPercent(toDouble(metrics.varianceVsTargetPercent()))
        .totalStageCost(metrics.totalStageCost().doubleValue())
        .totalInputCost(metrics.totalInputCost().doubleValue())
        .totalProductionCost(metrics.totalProductionCost().doubleValue())
        .unitCostPerKg(toDouble(metrics.unitCostPerKg()))
        .harvests(harvests.stream().map(HarvestYieldService::mapHarvest).toList());
  }

  @Transactional(readOnly = true)
  public FarmYieldAnalyticsDTO getFarmYieldAnalytics(
      UUID farmId,
      @Nullable UUID filterCropId,
      @Nullable String filterSeason,
      @Nullable UUID filterParcelId) {
    Farm farm = farmFetcher.getById(farmId);
    tenantContext.assertCanRead(farm);
    String farmName = farm.getName() != null ? farm.getName().getValue() : "";

    List<Parcel> parcels = parcelFetcher.loadParcelsByFarm(new FarmId(farmId));
    if (parcels.isEmpty()) {
      return emptyFarmAnalytics(farmId, farmName);
    }

    Map<ParcelId, Parcel> parcelsById =
        parcels.stream().collect(Collectors.toMap(Parcel::getId, Function.identity()));
    List<CropCycle> allCycles = cropCycleRepository.findByParcelIds(parcelsById.keySet());
    String normalizedSeason =
        filterSeason != null && !filterSeason.isBlank() ? filterSeason.trim() : null;

    List<CropCycle> filteredCycles =
        allCycles.stream()
            .filter(
                cycle ->
                    filterParcelId == null || cycle.getParcelId().toUUID().equals(filterParcelId))
            .filter(
                cycle -> filterCropId == null || cycle.getCropId().toUUID().equals(filterCropId))
            .filter(
                cycle ->
                    normalizedSeason == null
                        || (cycle.getSeason() != null
                            && cycle.getSeason().trim().equalsIgnoreCase(normalizedSeason)))
            .toList();

    if (filteredCycles.isEmpty()) {
      return emptyFarmAnalytics(farmId, farmName);
    }

    List<CropCycleId> cycleIds = filteredCycles.stream().map(CropCycle::getId).toList();
    List<CulturalStage> allStages = culturalStageRepository.findByCropCycleIds(cycleIds);
    Map<CropCycleId, List<CulturalStage>> stagesByCycle =
        allStages.stream().collect(Collectors.groupingBy(CulturalStage::getCropCycleId));

    List<CulturalStageId> stageIds = allStages.stream().map(CulturalStage::getId).toList();
    Map<CulturalStageId, List<StageInput>> inputsByStage =
        stageInputRepository.findByCulturalStageIds(stageIds).stream()
            .collect(Collectors.groupingBy(StageInput::getCulturalStageId));

    Map<CropCycleId, List<Harvest>> harvestsByCycle =
        harvestRepository.findByCropCycleIds(cycleIds).stream()
            .collect(Collectors.groupingBy(Harvest::getCropCycleId));

    Map<CropId, Crop> cropsById =
        cropRepository.findAll().stream()
            .collect(Collectors.toMap(Crop::getId, Function.identity()));

    List<CycleComputation> computedCycles = new ArrayList<>(filteredCycles.size());
    for (CropCycle cycle : filteredCycles) {
      Parcel parcel = parcelsById.get(cycle.getParcelId());
      if (parcel == null) {
        continue;
      }
      Crop crop = cropsById.get(cycle.getCropId());
      List<CulturalStage> cycleStages = stagesByCycle.getOrDefault(cycle.getId(), List.of());
      List<StageInput> cycleInputs = new ArrayList<>();
      for (CulturalStage stage : cycleStages) {
        cycleInputs.addAll(inputsByStage.getOrDefault(stage.getId(), List.of()));
      }
      List<Harvest> cycleHarvests = harvestsByCycle.getOrDefault(cycle.getId(), List.of());

      BigDecimal sownAreaHa = resolveSownArea(cycle, parcel);
      BigDecimal targetYieldKgPerHa = resolveTargetYield(cycle, crop);
      List<BigDecimal> stageCosts = extractStageCosts(cycleStages);
      List<BigDecimal> inputCosts = extractInputCosts(cycleInputs);
      YieldMetrics metrics =
          YieldCalculator.calculate(
              sownAreaHa, targetYieldKgPerHa, cycleHarvests, stageCosts, inputCosts);

      computedCycles.add(
          new CycleComputation(
              cycle, parcel, crop, cycleHarvests, stageCosts, inputCosts, metrics));
    }

    if (computedCycles.isEmpty()) {
      return emptyFarmAnalytics(farmId, farmName);
    }

    YieldMetrics farmTotals = aggregateMetrics(computedCycles, null);

    List<CycleYieldSummaryDTO> cycleSummaries =
        computedCycles.stream().map(HarvestYieldService::toCycleSummary).toList();

    Map<ParcelId, List<CycleComputation>> byParcelGroup = new LinkedHashMap<>();
    for (CycleComputation item : computedCycles) {
      byParcelGroup.computeIfAbsent(item.parcel().getId(), ignored -> new ArrayList<>()).add(item);
    }
    List<ParcelYieldComparisonDTO> byParcel =
        byParcelGroup.values().stream()
            .map(
                group -> {
                  Parcel parcel = group.get(0).parcel();
                  String parcelName = parcel.getName() != null ? parcel.getName().getValue() : "";
                  YieldMetrics agg = aggregateMetrics(group, null);
                  return new ParcelYieldComparisonDTO()
                      .parcelId(parcel.getId().toUUID())
                      .parcelName(parcelName)
                      .cycleCount(group.size())
                      .totalSownAreaHa(agg.sownAreaHa().doubleValue())
                      .totalGrossWeightKg(agg.totalGrossWeightKg().doubleValue())
                      .totalSortingLossKg(agg.totalSortingLossKg().doubleValue())
                      .totalNetWeightKg(agg.totalNetWeightKg().doubleValue())
                      .grossYieldKgPerHa(agg.grossYieldKgPerHa().doubleValue())
                      .netYieldKgPerHa(agg.netYieldKgPerHa().doubleValue())
                      .netYieldTonsPerHa(agg.netYieldTonsPerHa().doubleValue())
                      .totalProductionCost(agg.totalProductionCost().doubleValue())
                      .unitCostPerKg(toDouble(agg.unitCostPerKg()));
                })
            .sorted(Comparator.comparing(ParcelYieldComparisonDTO::getParcelName))
            .toList();

    Map<CropId, List<CycleComputation>> byCropGroup = new LinkedHashMap<>();
    for (CycleComputation item : computedCycles) {
      byCropGroup.computeIfAbsent(item.cycle().getCropId(), ignored -> new ArrayList<>()).add(item);
    }
    List<CropYieldComparisonDTO> byCrop =
        byCropGroup.entrySet().stream()
            .map(
                entry -> {
                  List<CycleComputation> group = entry.getValue();
                  Crop crop = group.get(0).crop();
                  BigDecimal cropTarget = crop != null ? crop.getTheoreticalYieldKgPerHa() : null;
                  YieldMetrics agg = aggregateMetrics(group, cropTarget);
                  String cropName = crop != null ? crop.getName() : entry.getKey().getValue();
                  return new CropYieldComparisonDTO()
                      .cropId(entry.getKey().toUUID())
                      .cropCode(crop != null ? crop.getCode() : null)
                      .cropName(cropName)
                      .cycleCount(group.size())
                      .totalSownAreaHa(agg.sownAreaHa().doubleValue())
                      .totalGrossWeightKg(agg.totalGrossWeightKg().doubleValue())
                      .totalSortingLossKg(agg.totalSortingLossKg().doubleValue())
                      .totalNetWeightKg(agg.totalNetWeightKg().doubleValue())
                      .grossYieldKgPerHa(agg.grossYieldKgPerHa().doubleValue())
                      .netYieldKgPerHa(agg.netYieldKgPerHa().doubleValue())
                      .netYieldTonsPerHa(agg.netYieldTonsPerHa().doubleValue())
                      .targetYieldKgPerHa(toDouble(agg.targetYieldKgPerHa()))
                      .varianceVsTargetPercent(toDouble(agg.varianceVsTargetPercent()))
                      .totalProductionCost(agg.totalProductionCost().doubleValue())
                      .unitCostPerKg(toDouble(agg.unitCostPerKg()));
                })
            .sorted(Comparator.comparing(CropYieldComparisonDTO::getCropName))
            .toList();

    Map<String, List<CycleComputation>> bySeasonGroup = new LinkedHashMap<>();
    for (CycleComputation item : computedCycles) {
      String seasonKey =
          item.cycle().getSeason() != null && !item.cycle().getSeason().isBlank()
              ? item.cycle().getSeason().trim()
              : "UNSPECIFIED";
      bySeasonGroup.computeIfAbsent(seasonKey, ignored -> new ArrayList<>()).add(item);
    }
    List<SeasonYieldComparisonDTO> bySeason =
        bySeasonGroup.entrySet().stream()
            .map(
                entry -> {
                  List<CycleComputation> group = entry.getValue();
                  YieldMetrics agg = aggregateMetrics(group, null);
                  return new SeasonYieldComparisonDTO()
                      .season(entry.getKey())
                      .cycleCount(group.size())
                      .totalSownAreaHa(agg.sownAreaHa().doubleValue())
                      .totalGrossWeightKg(agg.totalGrossWeightKg().doubleValue())
                      .totalSortingLossKg(agg.totalSortingLossKg().doubleValue())
                      .totalNetWeightKg(agg.totalNetWeightKg().doubleValue())
                      .grossYieldKgPerHa(agg.grossYieldKgPerHa().doubleValue())
                      .netYieldKgPerHa(agg.netYieldKgPerHa().doubleValue())
                      .netYieldTonsPerHa(agg.netYieldTonsPerHa().doubleValue())
                      .totalProductionCost(agg.totalProductionCost().doubleValue())
                      .unitCostPerKg(toDouble(agg.unitCostPerKg()));
                })
            .sorted(Comparator.comparing(SeasonYieldComparisonDTO::getSeason))
            .toList();

    return new FarmYieldAnalyticsDTO()
        .farmId(farmId)
        .farmName(farmName)
        .totalSownAreaHa(farmTotals.sownAreaHa().doubleValue())
        .totalGrossWeightKg(farmTotals.totalGrossWeightKg().doubleValue())
        .totalSortingLossKg(farmTotals.totalSortingLossKg().doubleValue())
        .totalNetWeightKg(farmTotals.totalNetWeightKg().doubleValue())
        .averageGrossYieldKgPerHa(farmTotals.grossYieldKgPerHa().doubleValue())
        .averageNetYieldKgPerHa(farmTotals.netYieldKgPerHa().doubleValue())
        .averageNetYieldTonsPerHa(farmTotals.netYieldTonsPerHa().doubleValue())
        .totalProductionCost(farmTotals.totalProductionCost().doubleValue())
        .averageUnitCostPerKg(toDouble(farmTotals.unitCostPerKg()))
        .cycles(cycleSummaries)
        .byParcel(byParcel)
        .byCrop(byCrop)
        .bySeason(bySeason);
  }

  private static YieldMetrics aggregateMetrics(
      List<CycleComputation> group, @Nullable BigDecimal targetYieldKgPerHa) {
    BigDecimal totalSownArea = BigDecimal.ZERO;
    List<Harvest> harvests = new ArrayList<>();
    List<BigDecimal> stageCosts = new ArrayList<>();
    List<BigDecimal> inputCosts = new ArrayList<>();
    for (CycleComputation item : group) {
      totalSownArea = totalSownArea.add(item.metrics().sownAreaHa());
      harvests.addAll(item.harvests());
      stageCosts.addAll(item.stageCosts());
      inputCosts.addAll(item.inputCosts());
    }
    return YieldCalculator.calculate(
        totalSownArea, targetYieldKgPerHa, harvests, stageCosts, inputCosts);
  }

  private static CycleYieldSummaryDTO toCycleSummary(CycleComputation item) {
    CropCycle cycle = item.cycle();
    Parcel parcel = item.parcel();
    Crop crop = item.crop();
    YieldMetrics metrics = item.metrics();
    String parcelName = parcel.getName() != null ? parcel.getName().getValue() : "";
    return new CycleYieldSummaryDTO()
        .cycleId(cycle.getId().toUUID())
        .parcelId(parcel.getId().toUUID())
        .parcelName(parcelName)
        .cropId(cycle.getCropId().toUUID())
        .cropCode(crop != null ? crop.getCode() : null)
        .cropName(crop != null ? crop.getName() : null)
        .variety(cycle.getVariety())
        .season(cycle.getSeason())
        .sownAreaHa(metrics.sownAreaHa().doubleValue())
        .harvestCount(metrics.harvestCount())
        .totalGrossWeightKg(metrics.totalGrossWeightKg().doubleValue())
        .totalSortingLossKg(metrics.totalSortingLossKg().doubleValue())
        .totalNetWeightKg(metrics.totalNetWeightKg().doubleValue())
        .grossYieldKgPerHa(metrics.grossYieldKgPerHa().doubleValue())
        .netYieldKgPerHa(metrics.netYieldKgPerHa().doubleValue())
        .netYieldTonsPerHa(metrics.netYieldTonsPerHa().doubleValue())
        .targetYieldKgPerHa(toDouble(metrics.targetYieldKgPerHa()))
        .varianceVsTargetPercent(toDouble(metrics.varianceVsTargetPercent()))
        .totalStageCost(metrics.totalStageCost().doubleValue())
        .totalInputCost(metrics.totalInputCost().doubleValue())
        .totalProductionCost(metrics.totalProductionCost().doubleValue())
        .unitCostPerKg(toDouble(metrics.unitCostPerKg()));
  }

  private static FarmYieldAnalyticsDTO emptyFarmAnalytics(UUID farmId, String farmName) {
    return new FarmYieldAnalyticsDTO()
        .farmId(farmId)
        .farmName(farmName)
        .totalSownAreaHa(0.0)
        .totalGrossWeightKg(0.0)
        .totalSortingLossKg(0.0)
        .totalNetWeightKg(0.0)
        .averageGrossYieldKgPerHa(0.0)
        .averageNetYieldKgPerHa(0.0)
        .averageNetYieldTonsPerHa(0.0)
        .totalProductionCost(0.0)
        .averageUnitCostPerKg(null)
        .cycles(List.of())
        .byParcel(List.of())
        .byCrop(List.of())
        .bySeason(List.of());
  }

  private static HarvestDTO mapHarvest(Harvest harvest) {
    return new HarvestDTO()
        .id(harvest.getId().toUUID())
        .cycleId(harvest.getCropCycleId().toUUID())
        .harvestDate(harvest.getHarvestDate())
        .grossWeightKg(harvest.getGrossWeightKg().doubleValue())
        .sortingLossKg(harvest.getSortingLossKg().doubleValue())
        .netWeightKg(harvest.getNetWeightKg().doubleValue())
        .qualityGrade(harvest.getQualityGrade())
        .notes(harvest.getNotes())
        .createdAt(LocalDateTime.ofInstant(harvest.getCreatedAt(), ZoneOffset.UTC));
  }

  private static BigDecimal resolveSownArea(CropCycle cycle, Parcel parcel) {
    if (cycle.getSownAreaHa() != null && cycle.getSownAreaHa().compareTo(BigDecimal.ZERO) > 0) {
      return cycle.getSownAreaHa();
    }
    return parcel.getAreaHectares();
  }

  private static @Nullable BigDecimal resolveTargetYield(CropCycle cycle, @Nullable Crop crop) {
    if (cycle.getYieldTargetKgPerHa() != null) {
      return cycle.getYieldTargetKgPerHa();
    }
    return crop != null ? crop.getTheoreticalYieldKgPerHa() : null;
  }

  private static List<BigDecimal> extractStageCosts(List<CulturalStage> stages) {
    return stages.stream().map(CulturalStage::getCost).filter(Objects::nonNull).toList();
  }

  private static List<BigDecimal> extractInputCosts(List<StageInput> inputs) {
    return inputs.stream().map(StageInput::getCost).filter(Objects::nonNull).toList();
  }

  private static @Nullable Double toDouble(@Nullable BigDecimal value) {
    return value != null ? value.doubleValue() : null;
  }

  private record CycleComputation(
      CropCycle cycle,
      Parcel parcel,
      @Nullable Crop crop,
      List<Harvest> harvests,
      List<BigDecimal> stageCosts,
      List<BigDecimal> inputCosts,
      YieldMetrics metrics) {}
}
