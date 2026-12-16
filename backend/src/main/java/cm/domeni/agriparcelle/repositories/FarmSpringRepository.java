package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.user.UserId;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FarmSpringRepository extends JpaRepository<Farm, FarmId> {

  @Query("select f from Farm f where f.ownerId = :ownerId")
  List<Farm> findByOwnerId(@Param("ownerId") UserId ownerId);

  @Query("select f from Farm f where f.id = :farmId and f.ownerId = :ownerId")
  Optional<Farm> findByIdAndOwnerId(
      @Param("farmId") FarmId farmId, @Param("ownerId") UserId ownerId);
}
