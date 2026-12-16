package cm.domeni.agriparcelle.domain.harvest;

import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface HarvestRepository {

  Harvest save(Harvest value);

  List<Harvest> findByCropCycleId(CropCycleId cropCycleId);

  List<Harvest> findByCropCycleIds(Collection<CropCycleId> cropCycleIds);

  Optional<Harvest> loadHarvest(HarvestId harvestId);
}
