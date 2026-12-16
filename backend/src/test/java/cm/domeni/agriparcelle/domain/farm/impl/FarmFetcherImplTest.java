package cm.domeni.agriparcelle.domain.farm.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import cm.domeni.agriparcelle.domain.exception.FarmNotFoundException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.user.UserId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FarmFetcherImplTest {

  @Mock private FarmRepository farmRepository;

  @InjectMocks private FarmFetcherImpl farmFetcher;

  @Test
  void loadAllFarmsShouldReturnRepositoryContent() {
    Farm farm = new Farm();
    given(farmRepository.findAll()).willReturn(List.of(farm));

    assertThat(farmFetcher.loadAllFarms()).containsExactly(farm);
  }

  @Test
  void loadFarmsByOwnerShouldDelegateToRepository() {
    UserId ownerId = new UserId(UUID.randomUUID());
    Farm farm = new Farm();
    given(farmRepository.findByOwnerId(ownerId)).willReturn(List.of(farm));

    assertThat(farmFetcher.loadFarmsByOwner(ownerId)).containsExactly(farm);
    then(farmRepository).should().findByOwnerId(ownerId);
  }

  @Test
  void getByIdShouldReturnFarmWhenPresent() {
    UUID farmId = UUID.randomUUID();
    Farm farm = new Farm();
    given(farmRepository.loadFarm(new FarmId(farmId))).willReturn(Optional.of(farm));

    assertThat(farmFetcher.getById(farmId)).isSameAs(farm);
  }

  @Test
  void getByIdShouldThrowFarmNotFoundWhenMissing() {
    UUID farmId = UUID.randomUUID();
    given(farmRepository.loadFarm(new FarmId(farmId))).willReturn(Optional.empty());

    assertThatThrownBy(() -> farmFetcher.getById(farmId))
        .isInstanceOf(FarmNotFoundException.class)
        .hasMessage("farm not found");
  }

  @Test
  void getByIdForOwnerShouldThrowFarmNotFoundWhenNotOwned() {
    UUID farmId = UUID.randomUUID();
    UserId ownerId = new UserId(UUID.randomUUID());
    given(farmRepository.loadFarmForOwner(new FarmId(farmId), ownerId))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> farmFetcher.getByIdForOwner(farmId, ownerId))
        .isInstanceOf(FarmNotFoundException.class);
  }
}
