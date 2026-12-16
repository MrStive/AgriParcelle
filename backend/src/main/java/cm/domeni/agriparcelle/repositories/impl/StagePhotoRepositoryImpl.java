package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.StagePhoto;
import cm.domeni.agriparcelle.domain.crop.StagePhotoRepository;
import cm.domeni.agriparcelle.repositories.StagePhotoSpringRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class StagePhotoRepositoryImpl implements StagePhotoRepository {
  private final StagePhotoSpringRepository stagePhotoSpringRepository;

  @Override
  public StagePhoto save(StagePhoto value) {
    return stagePhotoSpringRepository.save(value);
  }

  @Override
  public List<StagePhoto> findByCulturalStageId(CulturalStageId culturalStageId) {
    return stagePhotoSpringRepository.findByCulturalStageId(culturalStageId);
  }

  @Override
  public long countByCulturalStageId(CulturalStageId culturalStageId) {
    return stagePhotoSpringRepository.countByCulturalStageId(culturalStageId);
  }
}
