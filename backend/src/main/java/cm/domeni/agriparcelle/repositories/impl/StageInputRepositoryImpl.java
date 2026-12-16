package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.StageInput;
import cm.domeni.agriparcelle.domain.crop.StageInputRepository;
import cm.domeni.agriparcelle.repositories.StageInputSpringRepository;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class StageInputRepositoryImpl implements StageInputRepository {
  private final StageInputSpringRepository stageInputSpringRepository;

  @Override
  public StageInput save(StageInput value) {
    return stageInputSpringRepository.save(value);
  }

  @Override
  public List<StageInput> findByCulturalStageId(CulturalStageId culturalStageId) {
    return stageInputSpringRepository.findByCulturalStageId(culturalStageId);
  }

  @Override
  public List<StageInput> findByCulturalStageIds(Collection<CulturalStageId> culturalStageIds) {
    if (culturalStageIds.isEmpty()) {
      return List.of();
    }
    return stageInputSpringRepository.findByCulturalStageIds(culturalStageIds);
  }
}
