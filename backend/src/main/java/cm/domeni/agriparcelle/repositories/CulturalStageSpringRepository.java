package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.crop.CropCycleStatus;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.CulturalStageStatus;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CulturalStageSpringRepository
    extends JpaRepository<CulturalStage, CulturalStageId> {

  @Query("select s from CulturalStage s where s.cropCycleId = :cropCycleId order by s.stageOrder")
  List<CulturalStage> findByCropCycleId(@Param("cropCycleId") CropCycleId cropCycleId);

  @Query("select s from CulturalStage s where s.cropCycleId in :cropCycleIds order by s.stageOrder")
  List<CulturalStage> findByCropCycleIds(
      @Param("cropCycleIds") Collection<CropCycleId> cropCycleIds);

  @Query(
      """
      select s
      from CulturalStage s, CropCycle c, Parcel p
      where s.cropCycleId = c.id
        and c.parcelId = p.id
        and p.farmId = :farmId
        and c.status in :cycleStatuses
        and s.status in :stageStatuses
        and coalesce(s.endDate, s.startDate) is not null
        and coalesce(s.endDate, s.startDate) <= :dueBeforeOrOn
      order by coalesce(s.endDate, s.startDate) asc, s.stageOrder asc
      """)
  List<CulturalStage> findDueStagesForFarm(
      @Param("farmId") FarmId farmId,
      @Param("cycleStatuses") Collection<CropCycleStatus> cycleStatuses,
      @Param("stageStatuses") Collection<CulturalStageStatus> stageStatuses,
      @Param("dueBeforeOrOn") LocalDate dueBeforeOrOn);
}
