package cm.domeni.agriparcelle.domain.crop;

import cm.domeni.agriparcelle.domain.farm.FarmId;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CulturalStageRepository {

  CulturalStage save(CulturalStage value);

  List<CulturalStage> findByCropCycleId(CropCycleId cropCycleId);

  List<CulturalStage> findByCropCycleIds(Collection<CropCycleId> cropCycleIds);

  List<CulturalStage> findDueStagesForFarm(
      FarmId farmId,
      Collection<CropCycleStatus> cycleStatuses,
      Collection<CulturalStageStatus> stageStatuses,
      LocalDate dueBeforeOrOn);

  Optional<CulturalStage> loadCulturalStage(CulturalStageId culturalStageId);
}
