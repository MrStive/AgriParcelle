package cm.domeni.agriparcelle.domain.farm;

import cm.domeni.agriparcelle.domain.user.UserId;
import java.util.List;
import java.util.UUID;

public interface FarmFetcher {

  List<Farm> loadAllFarms();

  List<Farm> loadFarmsByOwner(UserId ownerId);

  Farm getById(UUID farmId);

  Farm getByIdForOwner(UUID farmId, UserId ownerId);
}
