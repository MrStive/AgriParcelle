package cm.domeni.agriparcelle.service.mapper;

import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.user.User;
import cm.domeni.agriparcelle.domain.user.UserEmail;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.generated.agriparcelle.dto.UserDTO;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.mapstruct.BeanMapping;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface UserMapper {

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "id", source = "id")
  @Mapping(target = "fullName", source = "fullName")
  @Mapping(target = "email", source = "email")
  @Mapping(target = "phone", source = "phone")
  @Mapping(target = "role", source = "role")
  @Mapping(target = "farmId", source = "farmId")
  UserDTO map(User user);

  default @Nullable UUID map(@Nullable UserId value) {
    return Optional.ofNullable(value).map(UserId::toUUID).orElse(null);
  }

  default @Nullable UUID map(@Nullable FarmId value) {
    return Optional.ofNullable(value).map(FarmId::toUUID).orElse(null);
  }

  default @Nullable String map(@Nullable UserEmail value) {
    return Optional.ofNullable(value).map(UserEmail::getValue).orElse(null);
  }
}
