package cm.domeni.agriparcelle.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import cm.domeni.agriparcelle.domain.exception.ForbiddenOperationException;
import cm.domeni.agriparcelle.domain.exception.InvalidParcelPayloadException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmName;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.domain.user.UserRole;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TenantContextTest {

  @Mock private CurrentUserProvider currentUserProvider;

  @InjectMocks private TenantContext tenantContext;

  @Test
  void resolveFarmIdForTenantUserIgnoresMissingFarmAndUsesOwnFarm() {
    UUID farmId = UUID.randomUUID();
    given(currentUserProvider.requireCurrentUser())
        .willReturn(
            new CurrentUser(
                UUID.randomUUID(), "user@agriparcelle.cm", UserRole.EXPLOITANT, farmId));

    assertThat(tenantContext.resolveFarmId(null)).isEqualTo(new FarmId(farmId));
    assertThat(tenantContext.resolveFarmId(farmId)).isEqualTo(new FarmId(farmId));
  }

  @Test
  void resolveFarmIdForTenantUserRejectsAnotherFarm() {
    UUID farmId = UUID.randomUUID();
    given(currentUserProvider.requireCurrentUser())
        .willReturn(
            new CurrentUser(UUID.randomUUID(), "user@agriparcelle.cm", UserRole.AGRONOME, farmId));

    assertThatThrownBy(() -> tenantContext.resolveFarmId(UUID.randomUUID()))
        .isInstanceOf(ForbiddenOperationException.class)
        .hasMessage("a parcel cannot be created for another farm");
  }

  @Test
  void resolveFarmIdForAdminRequiresExplicitFarm() {
    given(currentUserProvider.requireCurrentUser())
        .willReturn(
            new CurrentUser(UUID.randomUUID(), "admin@agriparcelle.cm", UserRole.ADMIN, null));

    assertThatThrownBy(() -> tenantContext.resolveFarmId(null))
        .isInstanceOf(InvalidParcelPayloadException.class)
        .hasMessage("farmId is required for administrators");
  }

  @Test
  void resolveFarmIdForAdminAcceptsAnyFarm() {
    UUID farmId = UUID.randomUUID();
    given(currentUserProvider.requireCurrentUser())
        .willReturn(
            new CurrentUser(UUID.randomUUID(), "admin@agriparcelle.cm", UserRole.ADMIN, null));

    assertThat(tenantContext.resolveFarmId(farmId)).isEqualTo(new FarmId(farmId));
  }

  @Test
  void assertCanReadAllowsOwnerMemberAndAdmin() {
    UUID ownerId = UUID.randomUUID();
    UUID farmId = UUID.randomUUID();
    Farm farm =
        Farm.builder()
            .id(new FarmId(farmId))
            .ownerId(new UserId(ownerId))
            .name(new FarmName("F"))
            .build();

    given(currentUserProvider.requireCurrentUser())
        .willReturn(new CurrentUser(ownerId, "o@a.cm", UserRole.EXPLOITANT, null));
    tenantContext.assertCanRead(farm);

    given(currentUserProvider.requireCurrentUser())
        .willReturn(new CurrentUser(UUID.randomUUID(), "m@a.cm", UserRole.AGRONOME, farmId));
    tenantContext.assertCanRead(farm);

    given(currentUserProvider.requireCurrentUser())
        .willReturn(new CurrentUser(UUID.randomUUID(), "a@a.cm", UserRole.ADMIN, null));
    tenantContext.assertCanRead(farm);
  }

  @Test
  void assertCanReadRejectsOtherTenant() {
    UUID farmId = UUID.randomUUID();
    Farm farm =
        Farm.builder()
            .id(new FarmId(farmId))
            .ownerId(new UserId(UUID.randomUUID()))
            .name(new FarmName("F"))
            .build();
    given(currentUserProvider.requireCurrentUser())
        .willReturn(
            new CurrentUser(UUID.randomUUID(), "x@a.cm", UserRole.EXPLOITANT, UUID.randomUUID()));

    assertThatThrownBy(() -> tenantContext.assertCanRead(farm))
        .isInstanceOf(ForbiddenOperationException.class)
        .hasMessage("farm is outside the current tenant");
  }

  @Test
  void assertCanWriteAllowsOnlyOwnerOrAdmin() {
    UUID ownerId = UUID.randomUUID();
    UUID farmId = UUID.randomUUID();
    Farm farm =
        Farm.builder()
            .id(new FarmId(farmId))
            .ownerId(new UserId(ownerId))
            .name(new FarmName("F"))
            .build();

    given(currentUserProvider.requireCurrentUser())
        .willReturn(new CurrentUser(ownerId, "o@a.cm", UserRole.EXPLOITANT, farmId));
    tenantContext.assertCanWrite(farm);

    given(currentUserProvider.requireCurrentUser())
        .willReturn(new CurrentUser(UUID.randomUUID(), "a@a.cm", UserRole.ADMIN, null));
    tenantContext.assertCanWrite(farm);

    given(currentUserProvider.requireCurrentUser())
        .willReturn(new CurrentUser(UUID.randomUUID(), "m@a.cm", UserRole.AGRONOME, farmId));
    assertThatThrownBy(() -> tenantContext.assertCanWrite(farm))
        .isInstanceOf(ForbiddenOperationException.class)
        .hasMessage("only the farm owner or an administrator can modify it");
  }
}
