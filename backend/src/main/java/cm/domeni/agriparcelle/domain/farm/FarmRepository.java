package cm.domeni.agriparcelle.domain.farm;

import cm.domeni.agriparcelle.domain.user.UserId;
import java.util.List;
import java.util.Optional;

public interface FarmRepository {

  Farm save(Farm value);

  List<Farm> findAll();

  List<Farm> findByOwnerId(UserId ownerId);

  Optional<Farm> loadFarm(FarmId farmId);

  Optional<Farm> loadFarmForOwner(FarmId farmId, UserId ownerId);
}
