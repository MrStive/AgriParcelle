package cm.domeni.agriparcelle.service.mapper;

import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmData;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmName;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.generated.agriparcelle.dto.CreateFarmDTO;
import cm.domeni.generated.agriparcelle.dto.FarmDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateFarmDTO;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.mapstruct.BeanMapping;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface FarmMapper {

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "name", source = "name")
  @Mapping(target = "description", source = "description")
  @Mapping(target = "region", source = "region")
  @Mapping(target = "city", source = "city")
  @Mapping(target = "areaHectares", source = "areaHa")
  @Nullable FarmData map(@Nullable CreateFarmDTO farmDTO);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "name", source = "name")
  @Mapping(target = "description", source = "description")
  @Mapping(target = "region", source = "region")
  @Mapping(target = "city", source = "city")
  @Mapping(target = "areaHectares", source = "areaHa")
  @Nullable FarmData map(@Nullable UpdateFarmDTO farmDTO);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "id", source = "id")
  @Mapping(target = "name", source = "name")
  @Mapping(target = "description", source = "description")
  @Mapping(target = "region", source = "region")
  @Mapping(target = "city", source = "city")
  @Mapping(target = "areaHa", source = "areaHectares")
  @Mapping(target = "ownerId", source = "ownerId")
  @Mapping(target = "createdAt", source = "createdAt")
  FarmDTO map(Farm farm);

  default @Nullable UUID map(@Nullable FarmId value) {
    return Optional.ofNullable(value).map(FarmId::toUUID).orElse(null);
  }

  default @Nullable UUID map(@Nullable UserId value) {
    return Optional.ofNullable(value).map(UserId::toUUID).orElse(null);
  }

  default @Nullable String map(@Nullable FarmName value) {
    return Optional.ofNullable(value).map(FarmName::getValue).orElse(null);
  }

  default @Nullable BigDecimal map(@Nullable Double value) {
    return Optional.ofNullable(value).map(BigDecimal::valueOf).orElse(null);
  }

  default @Nullable Double map(@Nullable BigDecimal value) {
    return Optional.ofNullable(value).map(BigDecimal::doubleValue).orElse(null);
  }

  default @Nullable LocalDateTime map(@Nullable Instant value) {
    return Optional.ofNullable(value)
        .map(instant -> LocalDateTime.ofInstant(instant, ZoneOffset.UTC))
        .orElse(null);
  }
}
