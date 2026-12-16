package cm.domeni.agriparcelle.domain.farm.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmData;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.user.UserId;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FarmFactoryImplTest {

  private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

  @Mock private FarmRepository farmRepository;

  @Test
  void createShouldBuildAndPersistFarmFromFarmData() {
    // Given
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    FarmFactoryImpl farmFactory = new FarmFactoryImpl(farmRepository, clock);
    UserId ownerId = new UserId(UUID.randomUUID());
    FarmData input =
        FarmData.builder()
            .name("Exploitation Manguier")
            .description("Exploitation de démonstration")
            .region("Centre")
            .city("Yaoundé")
            .areaHectares(new BigDecimal("456.75"))
            .build();
    Farm persistedFarm = new Farm();
    given(farmRepository.save(any(Farm.class))).willReturn(persistedFarm);

    // When
    Farm result = farmFactory.create(input, ownerId);

    // Then
    assertThat(result).isSameAs(persistedFarm);

    ArgumentCaptor<Farm> farmCaptor = ArgumentCaptor.forClass(Farm.class);
    then(farmRepository).should().save(farmCaptor.capture());

    Farm farmToSave = farmCaptor.getValue();
    assertThat(farmToSave.getId()).isNotNull();
    assertThat(farmToSave.getId().getValue()).isNotBlank();
    assertThat(farmToSave.getOwnerId()).isEqualTo(ownerId);
    assertThat(farmToSave.getName().getValue()).isEqualTo("Exploitation Manguier");
    assertThat(farmToSave.getDescription()).isEqualTo("Exploitation de démonstration");
    assertThat(farmToSave.getRegion()).isEqualTo("Centre");
    assertThat(farmToSave.getCity()).isEqualTo("Yaoundé");
    assertThat(farmToSave.getAreaHectares()).isEqualByComparingTo("456.75");
    assertThat(farmToSave.getCreatedAt()).isEqualTo(NOW);
  }
}
