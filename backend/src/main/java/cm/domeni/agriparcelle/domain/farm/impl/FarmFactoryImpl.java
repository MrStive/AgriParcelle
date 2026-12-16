package cm.domeni.agriparcelle.domain.farm.impl;

import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmData;
import cm.domeni.agriparcelle.domain.farm.FarmFactory;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmName;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.user.UserId;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class FarmFactoryImpl implements FarmFactory {
  private final FarmRepository farmRepository;
  private final Clock clock;

  @Override
  public Farm create(FarmData farmData, UserId ownerId) {
    return farmRepository.save(
        Farm.builder()
            .id(new FarmId(UUID.randomUUID()))
            .ownerId(ownerId)
            .name(new FarmName(farmData.name()))
            .description(farmData.description())
            .region(farmData.region())
            .city(farmData.city())
            .areaHectares(farmData.areaHectares())
            .createdAt(Instant.now(clock))
            .build());
  }
}
