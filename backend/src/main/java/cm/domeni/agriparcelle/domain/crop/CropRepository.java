package cm.domeni.agriparcelle.domain.crop;

import java.util.List;
import java.util.Optional;

public interface CropRepository {

  Crop save(Crop value);

  List<Crop> findAll();

  Optional<Crop> loadCrop(CropId cropId);
}
