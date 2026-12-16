package cm.domeni.agriparcelle.domain.crop;

import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CropCycleRepository {

  CropCycle save(CropCycle value);

  List<CropCycle> findByParcelId(ParcelId parcelId);

  List<CropCycle> findByParcelIds(Collection<ParcelId> parcelIds);

  List<CropCycle> findByIds(Collection<CropCycleId> ids);

  Optional<CropCycle> loadCropCycle(CropCycleId cropCycleId);
}
