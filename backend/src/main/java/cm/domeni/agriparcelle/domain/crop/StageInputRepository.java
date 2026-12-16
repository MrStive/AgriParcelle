package cm.domeni.agriparcelle.domain.crop;

import java.util.Collection;
import java.util.List;

public interface StageInputRepository {

  StageInput save(StageInput value);

  List<StageInput> findByCulturalStageId(CulturalStageId culturalStageId);

  List<StageInput> findByCulturalStageIds(Collection<CulturalStageId> culturalStageIds);
}
