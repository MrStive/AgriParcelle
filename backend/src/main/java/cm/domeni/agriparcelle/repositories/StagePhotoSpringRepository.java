package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.StagePhoto;
import cm.domeni.agriparcelle.domain.crop.StagePhotoId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StagePhotoSpringRepository extends JpaRepository<StagePhoto, StagePhotoId> {

  @Query(
      "select p from StagePhoto p where p.culturalStageId = :culturalStageId order by p.uploadedAt"
          + " asc, p.takenAt asc")
  List<StagePhoto> findByCulturalStageId(@Param("culturalStageId") CulturalStageId culturalStageId);

  @Query("select count(p) from StagePhoto p where p.culturalStageId = :culturalStageId")
  long countByCulturalStageId(@Param("culturalStageId") CulturalStageId culturalStageId);
}
