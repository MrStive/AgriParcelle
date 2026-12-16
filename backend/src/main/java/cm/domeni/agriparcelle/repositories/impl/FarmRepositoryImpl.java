package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.repositories.FarmSpringRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class FarmRepositoryImpl implements FarmRepository {
  private final FarmSpringRepository farmSpringRepository;

  @Override
  public Farm save(Farm value) {
    return farmSpringRepository.saveAndFlush(value);
  }

  @Override
  public List<Farm> findAll() {
    return new ArrayList<>(farmSpringRepository.findAll());
  }

  @Override
  public List<Farm> findByOwnerId(UserId ownerId) {
    return farmSpringRepository.findByOwnerId(ownerId);
  }

  @Override
  public Optional<Farm> loadFarm(FarmId farmId) {
    return farmSpringRepository.findById(farmId);
  }

  @Override
  public Optional<Farm> loadFarmForOwner(FarmId farmId, UserId ownerId) {
    return farmSpringRepository.findByIdAndOwnerId(farmId, ownerId);
  }
}
