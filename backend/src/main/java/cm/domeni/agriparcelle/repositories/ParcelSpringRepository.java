package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ParcelSpringRepository extends JpaRepository<Parcel, ParcelId> {

  @Query("select p from Parcel p where p.farmId = :farmId")
  List<Parcel> findByFarmId(@Param("farmId") FarmId farmId);

  @Query("select p from Parcel p where p.id = :parcelId and p.farmId = :farmId")
  Optional<Parcel> findByIdAndFarmId(
      @Param("parcelId") ParcelId parcelId, @Param("farmId") FarmId farmId);

  @Query(
      value =
          """
          SELECT ROUND((ST_Area(ST_GeomFromText(:boundaryWkt, 4326)::geography) / 10000.0)::numeric, 4)
                   AS area_hectares,
                 ROUND((ST_Perimeter(ST_GeomFromText(:boundaryWkt, 4326)::geography))::numeric, 2)
                   AS perimeter_m
          """,
      nativeQuery = true)
  List<Object[]> calculateMetrics(@Param("boundaryWkt") String boundaryWkt);

  @Query(
      value =
          """
          SELECT p.c_id
          FROM t_parcel p
          WHERE p.c_farm_id = :farmId
            AND p.c_deleted = false
            AND ST_Intersects(p.c_boundary, ST_GeomFromText(:boundaryWkt, 4326))
            AND NOT ST_Touches(p.c_boundary, ST_GeomFromText(:boundaryWkt, 4326))
          ORDER BY p.c_created_at ASC
          LIMIT 1
          """,
      nativeQuery = true)
  List<String> findOverlappingParcelIds(
      @Param("farmId") String farmId, @Param("boundaryWkt") String boundaryWkt);

  @Query(
      value =
          """
          SELECT p.c_id
          FROM t_parcel p
          WHERE p.c_farm_id = :farmId
            AND p.c_deleted = false
            AND p.c_id <> :excludedParcelId
            AND ST_Intersects(p.c_boundary, ST_GeomFromText(:boundaryWkt, 4326))
            AND NOT ST_Touches(p.c_boundary, ST_GeomFromText(:boundaryWkt, 4326))
          ORDER BY p.c_created_at ASC
          LIMIT 1
          """,
      nativeQuery = true)
  List<String> findOverlappingParcelIdsExcluding(
      @Param("farmId") String farmId,
      @Param("boundaryWkt") String boundaryWkt,
      @Param("excludedParcelId") String excludedParcelId);
}
