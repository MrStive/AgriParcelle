package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CropCycleSpringRepository extends JpaRepository<CropCycle, CropCycleId> {

  @Query(
      "select c from CropCycle c where c.parcelId = :parcelId order by c.startDate desc,"
          + " c.createdAt desc")
  List<CropCycle> findByParcelId(@Param("parcelId") ParcelId parcelId);

  @Query(
      "select c from CropCycle c where c.parcelId in :parcelIds order by c.startDate desc,"
          + " c.createdAt desc")
  List<CropCycle> findByParcelIds(@Param("parcelIds") Collection<ParcelId> parcelIds);
}
