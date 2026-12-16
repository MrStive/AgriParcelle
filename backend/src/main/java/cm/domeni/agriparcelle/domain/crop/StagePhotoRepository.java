package cm.domeni.agriparcelle.domain.crop;

import java.util.List;

public interface StagePhotoRepository {

  StagePhoto save(StagePhoto value);

  List<StagePhoto> findByCulturalStageId(CulturalStageId culturalStageId);

  long countByCulturalStageId(CulturalStageId culturalStageId);
}
