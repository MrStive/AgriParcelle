package cm.domeni.agriparcelle.security;

import cm.domeni.agriparcelle.domain.exception.ForbiddenOperationException;
import cm.domeni.agriparcelle.domain.exception.InvalidParcelPayloadException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TenantContext {

  private final CurrentUserProvider currentUserProvider;

  public CurrentUser currentUser() {
    return currentUserProvider.requireCurrentUser();
  }

  public boolean isAdmin() {
    return currentUser().isAdmin();
  }

  public FarmId requireFarmId() {
    UUID farmId = currentUser().farmId();
    if (farmId == null) {
      throw new ForbiddenOperationException("the current user is not attached to a farm");
    }
    return new FarmId(farmId);
  }

  /**
   * Resolves the tenant that must receive a newly created parcel. Non-admin users are always scoped
   * to their own farm and cannot target another tenant, even by sending a farmId.
   */
  public FarmId resolveFarmId(@Nullable UUID requestedFarmId) {
    CurrentUser user = currentUser();
    if (user.isAdmin()) {
      if (requestedFarmId == null) {
        throw new InvalidParcelPayloadException("farmId is required for administrators");
      }
      return new FarmId(requestedFarmId);
    }

    FarmId userFarmId = requireFarmId();
    if (requestedFarmId != null && !requestedFarmId.equals(userFarmId.toUUID())) {
      throw new ForbiddenOperationException("a parcel cannot be created for another farm");
    }
    return userFarmId;
  }

  public void assertCanRead(Farm farm) {
    CurrentUser user = currentUser();
    if (user.isAdmin() || isOwner(user, farm) || isMember(user, farm)) {
      return;
    }
    throw new ForbiddenOperationException("farm is outside the current tenant");
  }

  public void assertCanWrite(Farm farm) {
    CurrentUser user = currentUser();
    if (user.isAdmin() || isOwner(user, farm)) {
      return;
    }
    throw new ForbiddenOperationException("only the farm owner or an administrator can modify it");
  }

  private boolean isOwner(CurrentUser user, Farm farm) {
    return farm.getOwnerId() != null && user.userId().equals(farm.getOwnerId().toUUID());
  }

  private boolean isMember(CurrentUser user, Farm farm) {
    return user.farmId() != null
        && farm.getId() != null
        && user.farmId().equals(farm.getId().toUUID());
  }
}
