package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.crop.Crop;
import cm.domeni.agriparcelle.domain.crop.CropId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CropSpringRepository extends JpaRepository<Crop, CropId> {

  List<Crop> findAllByOrderByNameAsc();
}
