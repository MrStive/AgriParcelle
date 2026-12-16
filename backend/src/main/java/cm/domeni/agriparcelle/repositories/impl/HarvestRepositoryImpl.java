package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.harvest.Harvest;
import cm.domeni.agriparcelle.domain.harvest.HarvestId;
import cm.domeni.agriparcelle.domain.harvest.HarvestRepository;
import cm.domeni.agriparcelle.repositories.HarvestSpringRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class HarvestRepositoryImpl implements HarvestRepository {
  private final HarvestSpringRepository harvestSpringRepository;

  @Override
  public Harvest save(Harvest value) {
    return harvestSpringRepository.save(value);
  }

  @Override
  public List<Harvest> findByCropCycleId(CropCycleId cropCycleId) {
    return harvestSpringRepository.findByCropCycleId(cropCycleId);
  }

  @Override
  public List<Harvest> findByCropCycleIds(Collection<CropCycleId> cropCycleIds) {
    if (cropCycleIds.isEmpty()) {
      return List.of();
    }
    return harvestSpringRepository.findByCropCycleIds(cropCycleIds);
  }

  @Override
  public Optional<Harvest> loadHarvest(HarvestId harvestId) {
    return harvestSpringRepository.findById(harvestId);
  }
}
