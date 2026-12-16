package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.CulturalStageRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStageStatus;
import cm.domeni.agriparcelle.domain.crop.StageInput;
import cm.domeni.agriparcelle.domain.crop.StageInputId;
import cm.domeni.agriparcelle.domain.crop.StageInputRepository;
import cm.domeni.agriparcelle.domain.crop.StagePhotoRepository;
import cm.domeni.agriparcelle.domain.exception.CropCycleNotFoundException;
import cm.domeni.agriparcelle.domain.exception.CulturalStageNotFoundException;
import cm.domeni.agriparcelle.domain.exception.InvalidCulturalStagePayloadException;
import cm.domeni.agriparcelle.domain.exception.ParcelNotFoundException;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.agriparcelle.service.mapper.CropMapper;
import cm.domeni.generated.agriparcelle.dto.CreateCulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputRequestDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateCulturalStageDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CulturalStageService {

  private final CulturalStageRepository culturalStageRepository;
  private final CropCycleRepository cropCycleRepository;
  private final StageInputRepository stageInputRepository;
  private final StagePhotoRepository stagePhotoRepository;
  private final ParcelFetcher parcelFetcher;
  private final TenantContext tenantContext;
  private final CropMapper cropMapper;
  private final Clock clock;

  @Transactional
  public CulturalStageDTO createStage(UUID cycleId, @Nullable CreateCulturalStageDTO request) {
    if (request == null) {
      throw new InvalidCulturalStagePayloadException("create cultural stage payload is required");
    }
    String rawName = request.getName();
    if (rawName == null || rawName.isBlank()) {
      throw new InvalidCulturalStagePayloadException("stage name must not be blank");
    }
    validateDates(request.getStartDate(), request.getEndDate());
    BigDecimal labor = toNonNegativeDecimal(request.getLaborPersonDays(), 2, "laborPersonDays");
    BigDecimal cost = toNonNegativeDecimal(request.getCost(), 2, "cost");

    CropCycle cycle = findScopedCycle(cycleId);
    int stageOrder = resolveStageOrder(cycle, request.getStageOrder());
    CulturalStageStatus status =
        request.getStatus() != null
            ? cropMapper.map(request.getStatus())
            : CulturalStageStatus.PENDING;
    String code = normalizeOptionalCode(request.getCode());

    CulturalStage savedStage =
        culturalStageRepository.save(
            CulturalStage.builder()
                .id(new CulturalStageId(UUID.randomUUID()))
                .cropCycleId(cycle.getId())
                .code(code)
                .name(rawName.trim())
                .stageOrder(stageOrder)
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .performedDate(request.getPerformedDate())
                .status(status)
                .notes(request.getDescription())
                .laborPersonDays(labor)
                .cost(cost)
                .build());

    List<StageInput> savedInputs = saveInputs(savedStage.getId(), request.getInputs());
    return cropMapper.map(savedStage, savedInputs, List.of());
  }

  @Transactional(readOnly = true)
  public CulturalStageDTO getStageById(UUID stageId) {
    CulturalStage stage = findScopedStage(stageId);
    return cropMapper.map(
        stage,
        stageInputRepository.findByCulturalStageId(stage.getId()),
        stagePhotoRepository.findByCulturalStageId(stage.getId()));
  }

  @Transactional
  public CulturalStageDTO patchStage(UUID stageId, @Nullable UpdateCulturalStageDTO request) {
    if (request == null) {
      throw new InvalidCulturalStagePayloadException("update cultural stage payload is required");
    }
    CulturalStage stage = findScopedStage(stageId);

    if (request.getName() != null) {
      if (request.getName().isBlank()) {
        throw new InvalidCulturalStagePayloadException("stage name must not be blank");
      }
      stage.setName(request.getName().trim());
    }
    String requestedCode = request.getCode();
    if (requestedCode != null) {
      stage.setCode(normalizeOptionalCode(requestedCode));
    }
    if (request.getStageOrder() != null) {
      if (request.getStageOrder() < 1) {
        throw new InvalidCulturalStagePayloadException("stageOrder must be at least 1");
      }
      stage.setStageOrder(request.getStageOrder());
    }
    if (request.getStatus() != null) {
      stage.setStatus(cropMapper.map(request.getStatus()));
    }
    LocalDate requestedStart = request.getStartDate();
    LocalDate requestedEnd = request.getEndDate();
    LocalDate nextStartDate = requestedStart != null ? requestedStart : stage.getStartDate();
    LocalDate nextEndDate = requestedEnd != null ? requestedEnd : stage.getEndDate();
    validateDates(nextStartDate, nextEndDate);
    if (requestedStart != null) {
      stage.setStartDate(requestedStart);
    }
    if (requestedEnd != null) {
      stage.setEndDate(requestedEnd);
    }

    if (request.getPerformedDate() != null) {
      stage.setPerformedDate(request.getPerformedDate());
    }
    if (request.getDescription() != null) {
      stage.setNotes(request.getDescription());
    }
    Double requestedLabor = request.getLaborPersonDays();
    if (requestedLabor != null) {
      stage.setLaborPersonDays(requireNonNegativeDecimal(requestedLabor, 2, "laborPersonDays"));
    }
    Double requestedCost = request.getCost();
    if (requestedCost != null) {
      stage.setCost(requireNonNegativeDecimal(requestedCost, 2, "cost"));
    }

    CulturalStage updatedStage = culturalStageRepository.save(stage);

    List<StageInput> inputs;
    if (request.getInputs() != null) {
      for (StageInput existing : stageInputRepository.findByCulturalStageId(updatedStage.getId())) {
        existing.markAsDeleted();
        stageInputRepository.save(existing);
      }
      inputs = saveInputs(updatedStage.getId(), request.getInputs());
    } else {
      inputs = stageInputRepository.findByCulturalStageId(updatedStage.getId());
    }

    return cropMapper.map(
        updatedStage, inputs, stagePhotoRepository.findByCulturalStageId(updatedStage.getId()));
  }

  ScopedStage resolveScopedStageWithParcel(UUID stageId) {
    CulturalStage stage =
        culturalStageRepository
            .loadCulturalStage(new CulturalStageId(stageId))
            .orElseThrow(CulturalStageNotFoundException::new);
    CropCycle cycle =
        cropCycleRepository
            .loadCropCycle(stage.getCropCycleId())
            .orElseThrow(CulturalStageNotFoundException::new);
    Parcel parcel;
    try {
      parcel = findScopedParcel(cycle.getParcelId().toUUID());
    } catch (ParcelNotFoundException exception) {
      throw new CulturalStageNotFoundException();
    }
    return new ScopedStage(stage, cycle, parcel);
  }

  private CulturalStage findScopedStage(UUID stageId) {
    return resolveScopedStageWithParcel(stageId).stage();
  }

  private CropCycle findScopedCycle(UUID cycleId) {
    CropCycle cycle =
        cropCycleRepository
            .loadCropCycle(new cm.domeni.agriparcelle.domain.crop.CropCycleId(cycleId))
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

  private int resolveStageOrder(CropCycle cycle, @Nullable Integer requestedOrder) {
    if (requestedOrder != null) {
      if (requestedOrder < 1) {
        throw new InvalidCulturalStagePayloadException("stageOrder must be at least 1");
      }
      return requestedOrder;
    }
    return culturalStageRepository.findByCropCycleId(cycle.getId()).stream()
            .mapToInt(CulturalStage::getStageOrder)
            .max()
            .orElse(0)
        + 1;
  }

  private List<StageInput> saveInputs(
      CulturalStageId stageId, @Nullable List<StageInputRequestDTO> requests) {
    if (requests == null || requests.isEmpty()) {
      return List.of();
    }
    List<StageInput> saved = new ArrayList<>(requests.size());
    for (StageInputRequestDTO item : requests) {
      if (item == null || item.getType() == null) {
        throw new InvalidCulturalStagePayloadException("stage input type is required");
      }
      if (item.getProductName() == null || item.getProductName().isBlank()) {
        throw new InvalidCulturalStagePayloadException("stage input productName is required");
      }
      if (item.getUnit() == null || item.getUnit().isBlank()) {
        throw new InvalidCulturalStagePayloadException("stage input unit is required");
      }
      BigDecimal quantity = toNonNegativeDecimal(item.getQuantity(), 3, "input.quantity");
      if (quantity == null) {
        throw new InvalidCulturalStagePayloadException("stage input quantity is required");
      }
      BigDecimal inputCost = toNonNegativeDecimal(item.getCost(), 2, "input.cost");
      Instant appliedAt =
          item.getAppliedAt() != null ? cropMapper.map(item.getAppliedAt()) : Instant.now(clock);
      saved.add(
          stageInputRepository.save(
              StageInput.builder()
                  .id(new StageInputId(UUID.randomUUID()))
                  .culturalStageId(stageId)
                  .type(cropMapper.map(item.getType()))
                  .productName(item.getProductName().trim())
                  .quantity(quantity)
                  .unit(item.getUnit().trim())
                  .appliedAt(appliedAt)
                  .cost(inputCost)
                  .build()));
    }
    return saved;
  }

  private static void validateDates(@Nullable LocalDate startDate, @Nullable LocalDate endDate) {
    if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
      throw new InvalidCulturalStagePayloadException("endDate must not be before startDate");
    }
  }

  private static @Nullable BigDecimal toNonNegativeDecimal(
      @Nullable Double value, int scale, String fieldName) {
    if (value == null) {
      return null;
    }
    return requireNonNegativeDecimal(value, scale, fieldName);
  }

  private static BigDecimal requireNonNegativeDecimal(double value, int scale, String fieldName) {
    if (!Double.isFinite(value) || value < 0.0) {
      throw new InvalidCulturalStagePayloadException(fieldName + " must not be negative");
    }
    return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP);
  }

  private static @Nullable String normalizeOptionalCode(@Nullable String code) {
    if (code == null || code.isBlank()) {
      return null;
    }
    String trimmed = code.trim();
    if (trimmed.length() > 8) {
      throw new InvalidCulturalStagePayloadException("stage code must not exceed 8 characters");
    }
    return trimmed;
  }

  record ScopedStage(CulturalStage stage, CropCycle cycle, Parcel parcel) {}
}
