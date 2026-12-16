package cm.domeni.agriparcelle.domain.farm.impl;

import cm.domeni.agriparcelle.domain.exception.FarmNotFoundException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmFetcher;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.user.UserId;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class FarmFetcherImpl implements FarmFetcher {

  private final FarmRepository farmRepository;

  @Override
  public List<Farm> loadAllFarms() {
    return farmRepository.findAll();
  }

  @Override
  public List<Farm> loadFarmsByOwner(UserId ownerId) {
    return farmRepository.findByOwnerId(ownerId);
  }

  @Override
  public Farm getById(UUID farmId) {
    return farmRepository.loadFarm(new FarmId(farmId)).orElseThrow(FarmNotFoundException::new);
  }

  @Override
  public Farm getByIdForOwner(UUID farmId, UserId ownerId) {
    return farmRepository
        .loadFarmForOwner(new FarmId(farmId), ownerId)
        .orElseThrow(FarmNotFoundException::new);
  }
}
