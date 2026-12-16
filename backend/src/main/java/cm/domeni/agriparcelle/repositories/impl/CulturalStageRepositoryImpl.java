package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.crop.CropCycleStatus;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.CulturalStageRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStageStatus;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.repositories.CulturalStageSpringRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class CulturalStageRepositoryImpl implements CulturalStageRepository {
  private final CulturalStageSpringRepository culturalStageSpringRepository;

  @Override
  public CulturalStage save(CulturalStage value) {
    return culturalStageSpringRepository.save(value);
  }

  @Override
  public List<CulturalStage> findByCropCycleId(CropCycleId cropCycleId) {
    return culturalStageSpringRepository.findByCropCycleId(cropCycleId);
  }

  @Override
  public List<CulturalStage> findByCropCycleIds(Collection<CropCycleId> cropCycleIds) {
    if (cropCycleIds.isEmpty()) {
      return List.of();
    }
    return culturalStageSpringRepository.findByCropCycleIds(cropCycleIds);
  }

  @Override
  public List<CulturalStage> findDueStagesForFarm(
      FarmId farmId,
      Collection<CropCycleStatus> cycleStatuses,
      Collection<CulturalStageStatus> stageStatuses,
      LocalDate dueBeforeOrOn) {
    return culturalStageSpringRepository.findDueStagesForFarm(
        farmId, cycleStatuses, stageStatuses, dueBeforeOrOn);
  }

  @Override
  public Optional<CulturalStage> loadCulturalStage(CulturalStageId culturalStageId) {
    return culturalStageSpringRepository.findById(culturalStageId);
  }
}
