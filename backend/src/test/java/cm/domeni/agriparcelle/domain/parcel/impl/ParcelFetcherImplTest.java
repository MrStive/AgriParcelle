package cm.domeni.agriparcelle.domain.parcel.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import cm.domeni.agriparcelle.domain.exception.ParcelNotFoundException;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ParcelFetcherImplTest {

  @Mock private ParcelRepository parcelRepository;

  @InjectMocks private ParcelFetcherImpl parcelFetcher;

  @Test
  void loadAllParcelsShouldReturnRepositoryContent() {
    Parcel parcel = new Parcel();
    given(parcelRepository.findAll()).willReturn(List.of(parcel));

    assertThat(parcelFetcher.loadAllParcels()).containsExactly(parcel);
  }

  @Test
  void getByIdShouldReturnParcelWhenPresent() {
    UUID parcelId = UUID.randomUUID();
    Parcel parcel = new Parcel();
    given(parcelRepository.loadParcel(new ParcelId(parcelId))).willReturn(Optional.of(parcel));

    assertThat(parcelFetcher.getById(parcelId)).isSameAs(parcel);
    then(parcelRepository).should().loadParcel(new ParcelId(parcelId));
  }

  @Test
  void getByIdShouldThrowParcelNotFoundWhenMissing() {
    UUID parcelId = UUID.randomUUID();
    given(parcelRepository.loadParcel(new ParcelId(parcelId))).willReturn(Optional.empty());

    assertThatThrownBy(() -> parcelFetcher.getById(parcelId))
        .isInstanceOf(ParcelNotFoundException.class)
        .hasMessage("parcel not found");
  }

  @Test
  void loadParcelsByFarmShouldDelegateToRepository() {
    cm.domeni.agriparcelle.domain.farm.FarmId farmId =
        new cm.domeni.agriparcelle.domain.farm.FarmId(UUID.randomUUID());
    Parcel parcel = new Parcel();
    given(parcelRepository.findByFarmId(farmId)).willReturn(List.of(parcel));

    assertThat(parcelFetcher.loadParcelsByFarm(farmId)).containsExactly(parcel);
  }

  @Test
  void getByIdForFarmShouldReturnParcelWhenPresent() {
    UUID parcelId = UUID.randomUUID();
    cm.domeni.agriparcelle.domain.farm.FarmId farmId =
        new cm.domeni.agriparcelle.domain.farm.FarmId(UUID.randomUUID());
    Parcel parcel = new Parcel();
    given(parcelRepository.loadParcelForFarm(new ParcelId(parcelId), farmId))
        .willReturn(Optional.of(parcel));

    assertThat(parcelFetcher.getByIdForFarm(parcelId, farmId)).isSameAs(parcel);
  }

  @Test
  void getByIdForFarmShouldThrowParcelNotFoundWhenParcelBelongsToAnotherTenant() {
    UUID parcelId = UUID.randomUUID();
    cm.domeni.agriparcelle.domain.farm.FarmId farmId =
        new cm.domeni.agriparcelle.domain.farm.FarmId(UUID.randomUUID());
    given(parcelRepository.loadParcelForFarm(new ParcelId(parcelId), farmId))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> parcelFetcher.getByIdForFarm(parcelId, farmId))
        .isInstanceOf(ParcelNotFoundException.class);
  }
}
