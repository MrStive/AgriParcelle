package cm.domeni.agriparcelle.service.mapper;

import cm.domeni.agriparcelle.domain.crop.Crop;
import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.crop.CropCycleStatus;
import cm.domeni.agriparcelle.domain.crop.CropId;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.CulturalStageStatus;
import cm.domeni.agriparcelle.domain.crop.StageInput;
import cm.domeni.agriparcelle.domain.crop.StageInputId;
import cm.domeni.agriparcelle.domain.crop.StageInputType;
import cm.domeni.agriparcelle.domain.crop.StagePhoto;
import cm.domeni.agriparcelle.domain.crop.StagePhotoId;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.generated.agriparcelle.dto.CropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CropCycleStatusDTO;
import cm.domeni.generated.agriparcelle.dto.CropDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageStatusDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputDTO;
import cm.domeni.generated.agriparcelle.dto.StageInputTypeDTO;
import cm.domeni.generated.agriparcelle.dto.StagePhotoDTO;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.mapstruct.BeanMapping;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface CropMapper {

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "id", source = "id")
  @Mapping(target = "code", source = "code")
  @Mapping(target = "name", source = "name")
  @Mapping(target = "variety", source = "variety")
  @Mapping(target = "family", source = "family")
  @Mapping(target = "averageCycleDays", source = "cycleDays")
  @Mapping(target = "theoreticalYieldKgPerHa", source = "theoreticalYieldKgPerHa")
  @Mapping(target = "description", source = "description")
  CropDTO map(Crop crop);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "id", source = "id")
  @Mapping(target = "type", source = "type")
  @Mapping(target = "productName", source = "productName")
  @Mapping(target = "quantity", source = "quantity")
  @Mapping(target = "unit", source = "unit")
  @Mapping(target = "appliedAt", source = "appliedAt")
  @Mapping(target = "cost", source = "cost")
  StageInputDTO map(StageInput input);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "id", source = "id")
  @Mapping(target = "stageId", source = "culturalStageId")
  @Mapping(target = "storageKey", source = "storageKey")
  @Mapping(target = "contentType", source = "contentType")
  @Mapping(target = "sizeBytes", source = "sizeBytes")
  @Mapping(target = "originalFilename", source = "originalFilename")
  @Mapping(target = "latitude", source = "latitude")
  @Mapping(target = "longitude", source = "longitude")
  @Mapping(target = "takenAt", source = "takenAt")
  @Mapping(target = "uploadedAt", source = "uploadedAt")
  @Mapping(target = "caption", source = "caption")
  StagePhotoDTO map(StagePhoto photo);

  default CulturalStageDTO map(
      CulturalStage stage, List<StageInput> inputs, List<StagePhoto> photos) {
    return new CulturalStageDTO()
        .id(map(stage.getId()))
        .cycleId(map(stage.getCropCycleId()))
        .code(stage.getCode())
        .name(stage.getName())
        .stageOrder(stage.getStageOrder())
        .status(map(stage.getStatus()))
        .startDate(stage.getStartDate())
        .endDate(stage.getEndDate())
        .performedDate(stage.getPerformedDate())
        .description(stage.getNotes())
        .laborPersonDays(map(stage.getLaborPersonDays()))
        .cost(map(stage.getCost()))
        .inputs(inputs.stream().map(this::map).toList())
        .photos(photos.stream().map(this::map).toList());
  }

  default CropCycleDTO map(
      CropCycle cycle, @Nullable String cropName, List<CulturalStageDTO> stages) {
    return new CropCycleDTO()
        .id(map(cycle.getId()))
        .parcelId(map(cycle.getParcelId()))
        .cropId(map(cycle.getCropId()))
        .cropName(cropName)
        .label(cycle.getLabel())
        .variety(cycle.getVariety())
        .season(cycle.getSeason())
        .startDate(cycle.getStartDate())
        .endDate(cycle.getEndDate())
        .status(map(cycle.getStatus()))
        .sownAreaHa(map(cycle.getSownAreaHa()))
        .yieldTargetKgPerHa(map(cycle.getYieldTargetKgPerHa()))
        .expectedYieldKg(map(cycle.getExpectedYieldKg()))
        .createdAt(map(cycle.getCreatedAt()))
        .stages(stages);
  }

  CropCycleStatusDTO map(CropCycleStatus status);

  CulturalStageStatusDTO map(CulturalStageStatus status);

  CulturalStageStatus map(CulturalStageStatusDTO status);

  StageInputTypeDTO map(StageInputType type);

  StageInputType map(StageInputTypeDTO type);

  default @Nullable UUID map(@Nullable CropId value) {
    return Optional.ofNullable(value).map(CropId::toUUID).orElse(null);
  }

  default @Nullable UUID map(@Nullable CropCycleId value) {
    return Optional.ofNullable(value).map(CropCycleId::toUUID).orElse(null);
  }

  default @Nullable UUID map(@Nullable CulturalStageId value) {
    return Optional.ofNullable(value).map(CulturalStageId::toUUID).orElse(null);
  }

  default @Nullable UUID map(@Nullable StageInputId value) {
    return Optional.ofNullable(value).map(StageInputId::toUUID).orElse(null);
  }

  default @Nullable UUID map(@Nullable StagePhotoId value) {
    return Optional.ofNullable(value).map(StagePhotoId::toUUID).orElse(null);
  }

  default @Nullable UUID map(@Nullable ParcelId value) {
    return Optional.ofNullable(value).map(ParcelId::toUUID).orElse(null);
  }

  default @Nullable Double map(@Nullable BigDecimal value) {
    return Optional.ofNullable(value).map(BigDecimal::doubleValue).orElse(null);
  }

  default @Nullable LocalDateTime map(@Nullable Instant value) {
    return Optional.ofNullable(value)
        .map(instant -> LocalDateTime.ofInstant(instant, ZoneOffset.UTC))
        .orElse(null);
  }

  default @Nullable Instant map(@Nullable LocalDateTime value) {
    return Optional.ofNullable(value).map(dt -> dt.toInstant(ZoneOffset.UTC)).orElse(null);
  }
}
