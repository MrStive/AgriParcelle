package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.harvest.Harvest;
import cm.domeni.agriparcelle.domain.harvest.HarvestId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HarvestSpringRepository extends JpaRepository<Harvest, HarvestId> {

  @Query(
      "select h from Harvest h where h.cropCycleId = :cropCycleId order by h.harvestDate asc,"
          + " h.createdAt asc")
  List<Harvest> findByCropCycleId(@Param("cropCycleId") CropCycleId cropCycleId);

  @Query(
      "select h from Harvest h where h.cropCycleId in :cropCycleIds order by h.harvestDate asc,"
          + " h.createdAt asc")
  List<Harvest> findByCropCycleIds(@Param("cropCycleIds") Collection<CropCycleId> cropCycleIds);
}
