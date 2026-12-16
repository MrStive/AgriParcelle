package cm.domeni.agriparcelle.domain.farm.impl;

import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmData;
import cm.domeni.agriparcelle.domain.farm.FarmName;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.farm.FarmUpdater;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class FarmUpdaterImpl implements FarmUpdater {

  private final FarmRepository farmRepository;

  @Override
  public Farm update(Farm farm, FarmData farmData) {
    if (farmData.name() != null && !farmData.name().isBlank()) {
      farm.setName(new FarmName(farmData.name()));
    }
    if (farmData.description() != null) {
      farm.setDescription(farmData.description());
    }
    if (farmData.region() != null) {
      farm.setRegion(farmData.region());
    }
    if (farmData.city() != null) {
      farm.setCity(farmData.city());
    }
    if (farmData.areaHectares() != null) {
      farm.setAreaHectares(farmData.areaHectares());
    }
    return farmRepository.save(farm);
  }

  @Override
  public void delete(Farm farm) {
    farm.markAsDeleted();
    farmRepository.save(farm);
  }
}
