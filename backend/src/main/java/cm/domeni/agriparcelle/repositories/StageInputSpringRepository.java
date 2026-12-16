package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.StageInput;
import cm.domeni.agriparcelle.domain.crop.StageInputId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StageInputSpringRepository extends JpaRepository<StageInput, StageInputId> {

  @Query("select i from StageInput i where i.culturalStageId = :culturalStageId")
  List<StageInput> findByCulturalStageId(@Param("culturalStageId") CulturalStageId culturalStageId);

  @Query("select i from StageInput i where i.culturalStageId in :culturalStageIds")
  List<StageInput> findByCulturalStageIds(
      @Param("culturalStageIds") Collection<CulturalStageId> culturalStageIds);
}
