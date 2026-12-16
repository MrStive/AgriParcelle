package cm.domeni.agriparcelle.domain.farm.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmData;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmName;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FarmUpdaterImplTest {

  @Mock private FarmRepository farmRepository;

  @Test
  void updateShouldApplyOnlyProvidedFields() {
    FarmUpdaterImpl updater = new FarmUpdaterImpl(farmRepository);
    Farm farm =
        Farm.builder()
            .id(new FarmId())
            .name(new FarmName("Ancien nom"))
            .description("Ancienne description")
            .region("Centre")
            .city("Yaoundé")
            .areaHectares(new BigDecimal("100.0"))
            .build();
    given(farmRepository.save(any(Farm.class))).willAnswer(invocation -> invocation.getArgument(0));

    Farm updated =
        updater.update(
            farm,
            FarmData.builder()
                .name("Nouveau nom")
                .city("Kribi")
                .areaHectares(new BigDecimal("120.0"))
                .build());

    assertThat(updated.getName().getValue()).isEqualTo("Nouveau nom");
    assertThat(updated.getDescription()).isEqualTo("Ancienne description");
    assertThat(updated.getRegion()).isEqualTo("Centre");
    assertThat(updated.getCity()).isEqualTo("Kribi");
    assertThat(updated.getAreaHectares()).isEqualByComparingTo("120.0");
    then(farmRepository).should().save(farm);
  }

  @Test
  void updateShouldKeepNameWhenBlank() {
    FarmUpdaterImpl updater = new FarmUpdaterImpl(farmRepository);
    Farm farm = Farm.builder().id(new FarmId()).name(new FarmName("Nom conservé")).build();
    given(farmRepository.save(any(Farm.class))).willAnswer(invocation -> invocation.getArgument(0));

    Farm updated = updater.update(farm, FarmData.builder().name("   ").build());

    assertThat(updated.getName().getValue()).isEqualTo("Nom conservé");
  }

  @Test
  void deleteShouldSoftDeleteFarm() {
    FarmUpdaterImpl updater = new FarmUpdaterImpl(farmRepository);
    Farm farm = Farm.builder().id(new FarmId()).name(new FarmName("À supprimer")).build();
    given(farmRepository.save(any(Farm.class))).willAnswer(invocation -> invocation.getArgument(0));

    updater.delete(farm);

    assertThat(farm.isDeleted()).isTrue();
    then(farmRepository).should().save(farm);
  }
}
