package cm.domeni.agriparcelle.domain.parcel;

import cm.domeni.agriparcelle.domain.farm.FarmId;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.locationtech.jts.geom.Polygon;

public interface ParcelRepository {

  Parcel save(Parcel value);

  List<Parcel> findAll();

  List<Parcel> findByFarmId(FarmId farmId);

  Optional<Parcel> loadParcel(ParcelId parcelId);

  Optional<Parcel> loadParcelForFarm(ParcelId parcelId, FarmId farmId);

  ParcelMetrics calculateMetrics(Polygon boundary);

  Optional<ParcelId> findOverlappingParcelId(
      FarmId farmId, Polygon boundary, @Nullable ParcelId excludedParcelId);
}
